package com.fiboanalyzer.analisis

import kotlin.math.abs
import kotlin.math.max

/** Vela cerrada. Los precios pueden venir de la pantalla o de un archivo histórico. */
data class Vela(val apertura: Double, val maximo: Double, val minimo: Double, val cierre: Double) {
    init {
        require(listOf(apertura, maximo, minimo, cierre).all { it.isFinite() }) { "Precio no válido" }
        require(maximo >= max(apertura, cierre) && minimo <= minOf(apertura, cierre)) { "Vela incoherente" }
    }

    val rango get() = maximo - minimo
    val alcista get() = cierre > apertura
    val bajista get() = cierre < apertura

    /** Vela reflejada en el eje de precios: permite usar una sola lógica para ambas direcciones. */
    internal fun reflejada() = Vela(-apertura, -minimo, -maximo, -cierre)
}

enum class Direccion { ALCISTA, BAJISTA }

/**
 * ATR de Wilder. El valor en `i` solo usa velas hasta `i`. Antes de completar el periodo es null.
 */
fun atr(velas: List<Vela>, periodo: Int = 14): List<Double?> {
    require(periodo > 0)
    val salida = MutableList<Double?>(velas.size) { null }
    var suma = 0.0
    var previo = 0.0
    for (i in velas.indices) {
        val v = velas[i]
        val rv = if (i == 0) v.rango else {
            val c = velas[i - 1].cierre
            maxOf(v.rango, abs(v.maximo - c), abs(v.minimo - c))
        }
        if (i < periodo) {
            suma += rv
            if (i == periodo - 1) { previo = suma / periodo; salida[i] = previo }
        } else {
            previo = (previo * (periodo - 1) + rv) / periodo
            salida[i] = previo
        }
    }
    return salida
}
