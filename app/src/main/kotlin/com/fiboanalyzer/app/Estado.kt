package com.fiboanalyzer.app

import com.fiboanalyzer.analisis.Accion
import com.fiboanalyzer.analisis.Bloqueo
import com.fiboanalyzer.analisis.Decision
import com.fiboanalyzer.analisis.Fin
import com.fiboanalyzer.analisis.Senal
import com.fiboanalyzer.vision.DatosUsuario
import com.fiboanalyzer.vision.LecturaGrafico
import kotlinx.coroutines.flow.MutableStateFlow

enum class Fase(val texto: String) { DETENIDO("Detenido"), VERIFICANDO("Esperando a IQ Option"), LEYENDO("Leyendo el gráfico"), VIGILANDO("Gráfico confirmado"), DUDA("Volviendo a mirar el gráfico") }

/** Datos técnicos de la prueba de compatibilidad (P0). No incluye textos ni imágenes. */
data class Diagnostico(
    val imagenes: Int = 0, val negras: Int = 0, val validas: Int = 0, val tamano: String = "—",
    val msTexto: Long = 0, val msVision: Long = 0, val pantallaCompleta: Boolean = false, val msDetencion: Long? = null,
)

data class EstadoApp(
    val fase: Fase = Fase.DETENIDO,
    val motivo: String = "Pulsa Iniciar y elige «Una sola app» → IQ Option",
    val lectura: LecturaGrafico? = null,
    val decision: Decision? = null,
    /** Solo la señal vigente. Null es siempre NO OPERAR. */
    val senal: Senal? = null,
    val ultimoFin: Fin? = null,
    val velasAcumuladas: Int = 0,
    val diagnostico: Diagnostico = Diagnostico(),
)

object Tablero {
    val estado = MutableStateFlow(EstadoApp())
    val usuario = MutableStateFlow(DatosUsuario())
    /** Hora de la noticia marcada por el usuario. La app no deduce noticias. */
    val noticiaMs = MutableStateFlow<Long?>(null)
    private const val MARGEN_MS = 30 * 60_000L
    fun enNoticia(ahora: Long = System.currentTimeMillis()) = noticiaMs.value?.let { ahora in it - MARGEN_MS..it + MARGEN_MS } == true
}

/** Texto principal. Sin señal vigente y lectura válida, el resultado es NO OPERAR. */
object Dictamen {
    const val AVISO = "Calidad técnica, no probabilidad de ganar"

    fun senal(e: EstadoApp): Senal? = e.senal?.takeIf {
        e.fase == Fase.VIGILANDO && e.lectura?.valida == true && !Tablero.enNoticia() && System.currentTimeMillis() < it.caducaMs
    }

    fun titulo(e: EstadoApp) = when (senal(e)?.accion) {
        Accion.SUBIR -> "SUBIR (CALL)"
        Accion.BAJAR -> "BAJAR (PUT)"
        else -> Accion.NO_OPERAR.texto
    }

    fun motivo(e: EstadoApp): String {
        val l = e.lectura
        val d = e.decision
        senal(e)?.let { s ->
            val vence = l?.vencimiento?.etiqueta ?: "—"
            return "${s.decision.estrategia.texto}\n${s.decision.puntuacion!!.total}/100 · SIN VALIDAR\n$AVISO\nVence en $vence · válida hasta ${hora(s.caducaMs)}"
        }
        return when {
            e.fase == Fase.DETENIDO || e.fase == Fase.VERIFICANDO -> e.motivo
            l != null && l.rechazos.isNotEmpty() -> l.rechazos.first().texto
            l?.vencimiento?.admitido == false -> "Vencimiento de ${l.vencimiento!!.etiqueta}: fuera de los acordados"
            Tablero.enNoticia() -> Bloqueo.NOTICIA.texto
            d == null -> e.motivo
            e.fase == Fase.DUDA && e.senal != null -> e.fase.texto
            d.accion != Accion.NO_OPERAR -> (e.ultimoFin ?: Fin.TIEMPO).texto
            else -> d.bloqueos.first().let { b ->
                b.texto + when (b) {
                    Bloqueo.POCAS_VELAS -> " (${d.fibonacci.velasUsadas} de 50)"
                    Bloqueo.PUNTUACION -> " (${d.puntuacion?.total}/100)"
                    else -> ""
                }
            }
        }
    }

    fun hora(ms: Long): String = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).toLocalTime().withNano(0)
        .format(java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss"))
}
