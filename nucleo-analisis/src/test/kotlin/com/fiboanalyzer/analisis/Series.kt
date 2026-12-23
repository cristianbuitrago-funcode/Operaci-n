package com.fiboanalyzer.analisis

import kotlin.random.Random

/** Construye velas sin huecos que recorren los puntos dados: (número de velas, precio final). */
fun camino(inicio: Double, vararg tramos: Pair<Int, Double>, mecha: Double = 0.2): List<Vela> {
    val velas = mutableListOf<Vela>()
    var precio = inicio
    for ((n, destino) in tramos) {
        val paso = (destino - precio) / n
        repeat(n) {
            val c = precio + paso
            velas += Vela(precio, maxOf(precio, c) + mecha, minOf(precio, c) - mecha, c)
            precio = c
        }
    }
    return velas
}

fun aleatoria(n: Int, semilla: Int): List<Vela> {
    val r = Random(semilla)
    var precio = 100.0
    var deriva = 0.0
    return List(n) {
        if (it % 12 == 0) deriva = r.nextDouble(-0.6, 0.6)
        val c = precio + deriva + r.nextDouble(-0.7, 0.7)
        Vela(precio, maxOf(precio, c) + r.nextDouble(0.0, 0.4), minOf(precio, c) - r.nextDouble(0.0, 0.4), c).also { precio = c }
    }
}

fun reflejar(v: List<Vela>, eje: Double = 200.0) = v.map { Vela(eje - it.apertura, eje - it.minimo, eje - it.maximo, eje - it.cierre) }
