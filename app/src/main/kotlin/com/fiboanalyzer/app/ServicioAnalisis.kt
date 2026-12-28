package com.fiboanalyzer.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.util.Log
import android.widget.Toast
import com.fiboanalyzer.analisis.Decision
import com.fiboanalyzer.analisis.Entorno
import com.fiboanalyzer.analisis.GestorSenal
import com.fiboanalyzer.analisis.MotorDecision
import com.fiboanalyzer.captura.LectorMlKit
import com.fiboanalyzer.captura.PrimerPlano
import com.fiboanalyzer.captura.SesionCaptura
import com.fiboanalyzer.captura.VigilanteUso
import com.fiboanalyzer.vision.LectorGrafico
import com.fiboanalyzer.vision.Rechazo
import com.fiboanalyzer.vision.Seguimiento
import com.fiboanalyzer.vision.TextosPropios
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalTime

/** Observa, lee y analiza. Se detiene solo en cuanto IQ Option deja de estar delante. */
class ServicioAnalisis : Service() {
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var sesion: SesionCaptura? = null
    private var semaforo: SemaforoFlotante? = null
    private var trabajo: Job? = null
    @Volatile private var visible = true

    override fun onBind(i: Intent?) = null

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        if (i?.action != INICIAR) { detener("Detenido por ti"); return START_NOT_STICKY }
        if (sesion != null) return START_NOT_STICKY
        startForeground(1, notificacion(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        @Suppress("DEPRECATION")
        val permiso = if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(PERMISO, Intent::class.java) else i.getParcelableExtra(PERMISO)
        val proyeccion = permiso?.let { getSystemService(MediaProjectionManager::class.java).getMediaProjection(android.app.Activity.RESULT_OK, it) }
        if (proyeccion == null) { detener("Captura no autorizada"); return START_NOT_STICKY }

        Tablero.estado.value = EstadoApp(Fase.VERIFICANDO, "Abre IQ Option con el gráfico de velas")
        val inicio = System.currentTimeMillis()
        sesion = SesionCaptura(this, proyeccion, { detener("Android terminó la captura") }, { visible = it; if (!it) alOcultarse() })
        semaforo = SemaforoFlotante(this) { detener("Detenido por ti") }.also { it.mostrar() }
        trabajo = ambito.launch { observar(inicio) }
        return START_NOT_STICKY
    }

    private var vistaAlgunaVez = false
    private fun alOcultarse() { if (vistaAlgunaVez) detener("IQ Option dejó de verse") }

    private suspend fun observar(inicio: Long) {
        val vigilante = VigilanteUso(this, BuildConfig.APPS_OBSERVADAS.split(",").toSet(), inicio)
        // Vigilar va aparte de analizar: una lectura lenta no puede retrasar la detención.
        ambito.launch {
            while (isActive) {
                when (vigilante.comprobar()) {
                    PrimerPlano.Estado.FUERA -> {
                        val ms = vigilante.perdidoEn?.let { System.currentTimeMillis() - it }
                        Tablero.estado.update { it.copy(diagnostico = it.diagnostico.copy(msDetencion = ms)) }
                        withContext(Dispatchers.Main) { detener(if (ms == null) "No se abrió IQ Option" else "IQ Option dejó de estar en primer plano") }
                        return@launch
                    }
                    PrimerPlano.Estado.DELANTE -> { delante = true; vistaAlgunaVez = true }
                    PrimerPlano.Estado.ESPERANDO -> delante = false
                }
                delay(200)
            }
        }

        val motor = MotorDecision()
        val gestor = GestorSenal()
        val seguimiento = Seguimiento()
        var decision: Decision? = null
        LectorMlKit().use { texto ->
            while (ambito.isActive) {
                delay(ESPERA_MS)
                if (!delante || !visible) continue
                val f = sesion?.tomar() ?: continue
                val zona = semaforo?.zona() // Donde estaba al capturar, no al terminar de leer.
                val t0 = System.nanoTime()
                val leidos = try { texto.leer(f.bitmap) } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    Log.w(TAG, "Fallo del lector de texto: ${e.javaClass.simpleName}"); continue
                }
                val t1 = System.nanoTime()
                val propio = TextosPropios.hay(leidos)
                val textos = TextosPropios.quitar(leidos) { x, y -> zona?.contains(x, y) == true }
                val lectura = LectorGrafico.leer(f.imagen, textos, LocalTime.now().toSecondOfDay(), Tablero.usuario.value,
                    // Con captura de una sola app el semáforo no sale en la imagen y no tapa nada.
                    zona?.takeIf { propio }?.let { com.fiboanalyzer.vision.Rect(it.left, it.top, it.right, it.bottom) })
                val s = seguimiento.procesar(lectura)
                val t2 = System.nanoTime()
                val ahora = System.currentTimeMillis()
                gestor.revisar(s.lectura.contexto?.toString(), s.lectura.precioActual, ahora)
                if (s.contextoCambio || s.serie.isEmpty()) decision = null
                // Una vez por vela cerrada, no por imagen.
                val c = s.lectura.contexto; val vence = s.lectura.vencimiento
                if (s.lectura.valida && !s.dudosa && c != null && vence != null && (s.velaNueva || decision == null)) {
                    val e = Entorno(c.temporalidadSeg, vence.segundos, vence.horaFija, s.lectura.precisionPrecio, Tablero.enNoticia(ahora))
                    decision = gestor.nuevaVela(motor.decidir(s.serie, e), "${c.activo} ${c.temporalidadSeg}", c.toString(), e, ahora, s.serie.last().cierre)
                    gestor.revisar(c.toString(), s.lectura.precioActual, ahora) // El precio pudo alejarse antes de poder leerlo.
                }
                if (!delante || !visible) continue // Se perdió mientras se analizaba: no se publica.
                Tablero.estado.update {
                    val d = it.diagnostico
                    it.copy(fase = if (s.dudosa) Fase.DUDA else if (s.lectura.valida) Fase.VIGILANDO else Fase.LEYENDO, motivo = "Leyendo el gráfico", lectura = s.lectura,
                        decision = decision, senal = gestor.vigente, ultimoFin = gestor.ultimoFin, velasAcumuladas = s.serie.size,
                        diagnostico = d.copy(imagenes = d.imagenes + 1, negras = d.negras + if (Rechazo.IMAGEN_NEGRA in lectura.rechazos) 1 else 0,
                            validas = d.validas + if (lectura.valida) 1 else 0, tamano = "${f.imagen.ancho}×${f.imagen.alto}",
                            msTexto = (t1 - t0) / 1_000_000, msVision = (t2 - t1) / 1_000_000, pantallaCompleta = propio))
                }
                // Solo códigos técnicos: nunca textos de la pantalla ni saldo.
                if (BuildConfig.REGISTRO_TECNICO) Log.i(TAG, "lectura=${lectura.rechazos} cuenta=${lectura.cuenta} activo=${lectura.activo} temp=${lectura.temporalidad?.etiqueta} " +
                    "imagen=${f.imagen.ancho}x${f.imagen.alto} duda=${s.dudosa} vence=${lectura.vencimiento?.etiqueta} cerradas=${lectura.cerradas.size} serie=${s.serie.size} zona=${decision?.zona} bloqueos=${decision?.bloqueos} accion=${decision?.accion} estrategia=${decision?.estrategia} revisadas=${decision?.revisadas?.keys} puntos=${decision?.puntuacion?.total} vigente=${gestor.vigente?.accion} " +
                    "completa=$propio texto=${(t1 - t0) / 1_000_000}ms vision=${(t2 - t1) / 1_000_000}ms")
            }
        }
    }

    @Volatile private var delante = false

    private fun detener(motivo: String) {
        if (sesion != null) Toast.makeText(this, "Fibo Analyzer detenido: $motivo", Toast.LENGTH_LONG).show()
        ambito.coroutineContext[Job]?.children?.forEach { it.cancel() }
        sesion?.cerrar(); sesion = null
        semaforo?.quitar(); semaforo = null
        val d = Tablero.estado.value.diagnostico
        Tablero.estado.value = EstadoApp(Fase.DETENIDO, motivo, diagnostico = d)
        Log.i(TAG, "detenido: $motivo; msDetencion=${d.msDetencion}")
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() { if (sesion != null) detener("Servicio cerrado"); ambito.cancel(); super.onDestroy() }

    private fun notificacion(): Notification {
        val g = getSystemService(NotificationManager::class.java)
        g.createNotificationChannel(NotificationChannel("captura", "Análisis en curso", NotificationManager.IMPORTANCE_LOW))
        val parar = PendingIntent.getService(this, 0, Intent(this, ServicioAnalisis::class.java).setAction(DETENER), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, "captura").setSmallIcon(R.drawable.ic_aviso).setContentTitle("Fibo Analyzer observa IQ Option")
            .setContentText("Solo lectura. No realiza operaciones.").setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Detener", parar).build()).build()
    }

    companion object {
        private const val TAG = "FiboAnalyzer"
        private const val ESPERA_MS = 500L
        private const val INICIAR = "iniciar"
        private const val DETENER = "detener"
        private const val PERMISO = "permiso"
        fun iniciar(c: Context, permiso: Intent) { c.startForegroundService(Intent(c, ServicioAnalisis::class.java).setAction(INICIAR).putExtra(PERMISO, permiso)) }
        fun detener(c: Context) { c.startService(Intent(c, ServicioAnalisis::class.java).setAction(DETENER)) }
    }
}
