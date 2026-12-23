package com.fiboanalyzer.captura

enum class TipoEvento { ACTIVA, INACTIVA, PANTALLA_APAGADA }

/** Solo se guarda si el evento es de la app observada; el nombre de las demás se descarta al leerlo. */
data class EventoUso(val ms: Long, val observada: Boolean, val pantalla: String, val tipo: TipoEvento)

/**
 * Decide si la app observada está delante. Sin Android, para poder probarlo.
 * Cambiar de pantalla DENTRO de la app genera un hueco breve: por eso hay un margen antes de darla por cerrada.
 */
class PrimerPlano(private val margenMs: Long = 600, private val esperaInicialMs: Long = 45_000) {
    enum class Estado { ESPERANDO, DELANTE, FUERA }

    private val activas = mutableSetOf<String>()
    private var otraDelante = false
    private var vista = false
    private var fueraDesde: Long? = null

    fun evento(e: EventoUso) {
        when (e.tipo) {
            TipoEvento.ACTIVA -> if (e.observada) { activas += e.pantalla; otraDelante = false } else otraDelante = true
            TipoEvento.INACTIVA -> if (e.observada) activas -= e.pantalla
            TipoEvento.PANTALLA_APAGADA -> activas.clear()
        }
        if (activas.isNotEmpty() && !otraDelante) { vista = true; fueraDesde = null }
        else if (vista && fueraDesde == null) fueraDesde = e.ms
    }

    /** Momento en que se perdió el primer plano; sirve para medir cuánto se tarda en detener. */
    val perdidoEn get() = fueraDesde

    fun estado(ahoraMs: Long, inicioMs: Long): Estado {
        val f = fueraDesde
        return when {
            !vista -> if (ahoraMs - inicioMs > esperaInicialMs) Estado.FUERA else Estado.ESPERANDO
            f != null && ahoraMs - f >= margenMs -> Estado.FUERA
            f != null -> Estado.ESPERANDO
            else -> Estado.DELANTE
        }
    }
}
