package com.fiboanalyzer.app

import com.fiboanalyzer.analisis.AnalisisFibonacci
import com.fiboanalyzer.vision.DatosUsuario
import com.fiboanalyzer.vision.LecturaGrafico
import kotlinx.coroutines.flow.MutableStateFlow

enum class Fase(val texto: String) { DETENIDO("Detenido"), VERIFICANDO("Esperando a IQ Option"), LEYENDO("Leyendo el gráfico"), VIGILANDO("Gráfico confirmado") }

/** Datos técnicos de la prueba de compatibilidad (P0). No incluye textos ni imágenes. */
data class Diagnostico(
    val imagenes: Int = 0, val negras: Int = 0, val validas: Int = 0, val tamano: String = "—",
    val msTexto: Long = 0, val msVision: Long = 0, val pantallaCompleta: Boolean = false, val msDetencion: Long? = null,
)

data class EstadoApp(
    val fase: Fase = Fase.DETENIDO,
    val motivo: String = "Pulsa Iniciar y elige «Una sola app» → IQ Option",
    val lectura: LecturaGrafico? = null,
    val analisis: AnalisisFibonacci? = null,
    val velasAcumuladas: Int = 0,
    val diagnostico: Diagnostico = Diagnostico(),
)

object Tablero {
    val estado = MutableStateFlow(EstadoApp())
    val usuario = MutableStateFlow(DatosUsuario())
}

/** Texto principal. En esta versión SUBIR y BAJAR no existen: faltan las fases 6 y 7. */
object Dictamen {
    const val TITULO = "NO OPERAR"

    fun motivo(e: EstadoApp): String {
        val l = e.lectura
        val a = e.analisis
        return when {
            e.fase == Fase.DETENIDO || e.fase == Fase.VERIFICANDO -> e.motivo
            l != null && l.rechazos.isNotEmpty() -> l.rechazos.first().texto
            l?.vencimiento?.admitido == false -> "Vencimiento de ${l.vencimiento!!.etiqueta}: no está entre los seis acordados"
            a == null -> e.motivo
            a.bloqueos.isNotEmpty() -> a.bloqueos.first().texto + if (a.velasUsadas < 50) " (${a.velasUsadas} de 50)" else ""
            a.zonaUtilizable -> "${a.zona!!.texto}. Confirmaciones aún no disponibles"
            else -> a.zona?.texto ?: e.motivo
        }
    }
}
