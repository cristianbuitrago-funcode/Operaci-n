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
import com.fiboanalyzer.analisis.AnalisisFibonacci
import com.fiboanalyzer.analisis.MotorFibonacci
import com.fiboanalyzer.captura.LectorMlKit
import com.fiboanalyzer.captura.PrimerPlano
import com.fiboanalyzer.captura.SesionCaptura
import com.fiboanalyzer.captura.VigilanteUso
import com.fiboanalyzer.vision.LectorGrafico
import com.fiboanalyzer.vision.Rechazo
import com.fiboanalyzer.vision.Seguimiento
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

        val motor = MotorFibonacci()
        val seguimiento = Seguimiento()
        var analisis: AnalisisFibonacci? = null
        LectorMlKit().use { texto ->
            while (ambito.isActive) {
                delay(ESPERA_MS)
                if (!delante || !visible) continue
                val f = sesion?.tomar() ?: continue
                val t0 = System.nanoTime()
                val leidos = try { texto.leer(f.bitmap) } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    Log.w(TAG, "Fallo del lector de texto: ${e.javaClass.simpleName}"); continue
                }
                val t1 = System.nanoTime()
                // Con pantalla completa el propio semáforo sale en la imagen: se ignora su zona.
                val propio = leidos.any { it.valor.contains(SemaforoFlotante.MARCA, ignoreCase = true) }
                val zona = if (propio) semaforo?.zona() else null
                val textos = if (zona == null) leidos else leidos.filterNot { zona.contains(it.caja.cx.toInt(), it.caja.cy.toInt()) }
                val lectura = LectorGrafico.leer(f.imagen, textos, LocalTime.now().toSecondOfDay(), Tablero.usuario.value)
                val s = seguimiento.procesar(lectura)
                val t2 = System.nanoTime()
                if (s.contextoCambio || s.serie.isEmpty()) analisis = null
                // Una vez por vela cerrada, no por imagen.
                if (s.lectura.valida && (s.velaNueva || analisis == null)) analisis = motor.analizar(s.serie)
                if (!delante || !visible) continue // Se perdió mientras se analizaba: no se publica.
                Tablero.estado.update {
                    val d = it.diagnostico
                    it.copy(fase = if (s.lectura.valida) Fase.VIGILANDO else Fase.LEYENDO, motivo = "Leyendo el gráfico", lectura = s.lectura,
                        analisis = analisis, velasAcumuladas = s.serie.size,
                        diagnostico = d.copy(imagenes = d.imagenes + 1, negras = d.negras + if (Rechazo.IMAGEN_NEGRA in lectura.rechazos) 1 else 0,
                            validas = d.validas + if (lectura.valida) 1 else 0, tamano = "${f.imagen.ancho}×${f.imagen.alto}",
                            msTexto = (t1 - t0) / 1_000_000, msVision = (t2 - t1) / 1_000_000, pantallaCompleta = propio))
                }
                // Solo códigos técnicos: nunca textos de la pantalla ni saldo.
                if (BuildConfig.REGISTRO_TECNICO) Log.i(TAG, "lectura=${lectura.rechazos} cuenta=${lectura.cuenta} activo=${lectura.activo} temp=${lectura.temporalidad?.etiqueta} " +
                    "vence=${lectura.vencimiento?.etiqueta} cerradas=${lectura.cerradas.size} serie=${s.serie.size} zona=${analisis?.zona} bloqueos=${analisis?.bloqueos} " +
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
