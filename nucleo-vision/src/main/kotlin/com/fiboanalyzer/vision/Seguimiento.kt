package com.fiboanalyzer.vision

import com.fiboanalyzer.analisis.Vela
import kotlin.math.abs

/** Estado confirmado del gráfico tras varias imágenes. `serie` solo contiene velas cerradas. */
data class EstadoGrafico(val lectura: LecturaGrafico, val serie: List<Vela>, val velaNueva: Boolean, val contextoCambio: Boolean)

/**
 * Exige varias imágenes iguales y une las velas que van saliendo de la pantalla.
 * Cualquier incoherencia borra lo acumulado: es preferible esperar a mezclar dos gráficos.
 */
class Seguimiento(private val consenso: Int = 3, private val maximo: Int = 300) {
    private var contexto: Contexto? = null
    private var candidato: Contexto? = null
    /** Contexto al que pertenece `serie`; sobrevive a los cambios que no afectan a las velas. */
    private var dueno: Contexto? = null
    private var repeticiones = 0
    private var serie: List<Vela> = emptyList()
    private var pendiente: List<Vela>? = null
    private var vecesPendiente = 0

    fun reiniciar() { contexto = null; dueno = null; candidato = null; repeticiones = 0; serie = emptyList(); pendiente = null; vecesPendiente = 0 }

    fun procesar(l: LecturaGrafico): EstadoGrafico {
        val c = l.contexto
        // Un contexto distinto y legible anula la señal en la primera imagen, sin esperar al consenso.
        val cambio = c != null && contexto != null && c != contexto
        if (c != null && dueno?.mismasVelas(c) == false) reiniciar()
        else if (cambio) { contexto = null; candidato = null; repeticiones = 0 }
        if (!l.valida || c == null) { repeticiones = 0; candidato = null; return EstadoGrafico(l, serie, false, cambio) }

        if (c == candidato) repeticiones++ else { candidato = c; repeticiones = 1 }
        if (repeticiones < consenso) return EstadoGrafico(l.copy(rechazos = listOf(Rechazo.SIN_CONSENSO)), serie, false, cambio)
        contexto = c
        dueno = c

        val antes = serie
        val tol = l.precisionPrecio
        // Una vela nueva también se confirma en dos imágenes: evita leer a medias el instante del cierre.
        val p = pendiente
        if (p != null && p.size == l.cerradas.size && iguales(p, l.cerradas, tol)) vecesPendiente++ else { pendiente = l.cerradas; vecesPendiente = 1 }
        if (vecesPendiente < 2) return EstadoGrafico(l.copy(rechazos = listOf(Rechazo.SIN_CONSENSO)), serie, false, cambio)

        serie = unir(serie, l.cerradas, tol)?.takeLast(maximo) ?: l.cerradas
        val nueva = serie.isNotEmpty() && (antes.isEmpty() || !igual(antes.last(), serie.last(), tol) || serie.size > antes.size)
        return EstadoGrafico(l, serie, nueva, cambio)
    }

    companion object {
        private fun igual(a: Vela, b: Vela, t: Double) = abs(a.apertura - b.apertura) <= 2 * t && abs(a.maximo - b.maximo) <= 2 * t &&
            abs(a.minimo - b.minimo) <= 2 * t && abs(a.cierre - b.cierre) <= 2 * t
        private fun iguales(a: List<Vela>, b: List<Vela>, t: Double) = a.indices.all { igual(a[it], b[it], t) }

        /** Une por solape. Null si no hay un único encaje claro de al menos 8 velas. */
        internal fun unir(vieja: List<Vela>, nueva: List<Vela>, tol: Double): List<Vela>? {
            if (vieja.isEmpty()) return nueva
            // Mientras la vela en curso no tiene cuerpo puede no verse, y la lectura llega una vela atrasada.
            val m = minOf(nueva.size, vieja.size - 1)
            if (m >= 8 && iguales(vieja.dropLast(1).takeLast(m), nueva.takeLast(m), tol) && !iguales(vieja.takeLast(m), nueva.takeLast(m), tol)) return vieja
            // `d`: velas nuevas que se añaden al final de la serie.
            val encajes = (0..minOf(5, nueva.size)).filter { d ->
                val n = minOf(nueva.size - d, vieja.size)
                n >= 8 && iguales(vieja.takeLast(n), nueva.dropLast(d).takeLast(n), tol)
            }
            val d = encajes.singleOrNull() ?: return null
            return vieja + nueva.takeLast(d)
        }
    }
}
