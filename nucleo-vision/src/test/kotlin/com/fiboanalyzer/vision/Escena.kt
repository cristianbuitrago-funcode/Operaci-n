package com.fiboanalyzer.vision

import com.fiboanalyzer.analisis.Vela
import kotlin.math.abs
import kotlin.math.roundToInt

/** Dibuja un gráfico con datos conocidos, imitando colores y detalles vistos en IQ Option. */
class Escena(
    val velas: List<Vela>, val ancho: Int = 1080, val alto: Int = 2200, val paso: Int = 17, val cuerpo: Int = 11,
    val x0: Int = 20, val yArriba: Int = 500, val yAbajo: Int = 1400, val segPorVela: Int = 60, val horaFinal: Int = 10 * 3600,
) {
    val max = velas.maxOf { it.maximo }; val min = velas.minOf { it.minimo }
    val porPixel = (max - min) / (yAbajo - yArriba)
    fun y(p: Double) = (yArriba + (max - p) / porPixel).roundToInt()
    fun x(i: Int) = x0 + i * paso + cuerpo / 2
    val px = IntArray(ancho * alto) { i -> val y = i / ancho; rgb(28 + y / 200, 34 + y / 180, 50 + y / 120) }

    fun rect(xa: Int, ya: Int, xb: Int, yb: Int, c: Int) { for (y in ya..yb) for (x in xa..xb) if (x in 0 until ancho && y in 0 until alto) px[y * ancho + x] = c }

    fun dibujar(cuadricula: Boolean = true, lineaPrecio: Boolean = true, botones: Boolean = true): Escena {
        if (cuadricula) { for (y in 300 until 1500 step 140) rect(0, y, ancho - 1, y, GRIS_REJILLA); for (x in 100 until ancho step 190) rect(x, 300, x, 1500, GRIS_REJILLA) }
        velas.forEachIndexed { i, v ->
            val c = if (v.cierre > v.apertura) VERDE else if (v.cierre < v.apertura) ROJO else GRIS
            rect(x(i), y(v.maximo), x(i), y(v.minimo) - 1, c)
            val a = y(maxOf(v.apertura, v.cierre)); val b = maxOf(a, y(minOf(v.apertura, v.cierre)) - 1)
            rect(x(i) - cuerpo / 2, a, x(i) + cuerpo / 2, b, c)
        }
        if (lineaPrecio) for (x in 0 until ancho step 8) rect(x, y(velas.last().cierre), x + 4, y(velas.last().cierre), rgb(170, 175, 185))
        if (botones) { rect(30, 1900, 520, 2050, VERDE); rect(560, 1900, 1050, 2050, ROJO) }
        return this
    }

    val imagen get() = Imagen(ancho, alto, px)
    fun texto(s: String, cx: Int, cy: Int, h: Int = 28) = Texto(s, Rect(cx - s.length * h / 4, cy - h / 2, cx + s.length * h / 4, cy + h / 2))

    fun textos(cuenta: String? = "Practice account", activo: String = "EUR/USD (OTC)", rotulos: List<String> = listOf("1m", "2h"),
               vence: List<String> = listOf("Expiration", "5 min"), eje: Boolean = true): List<Texto> = buildList {
        cuenta?.let { add(texto(it, 150, 60)) }
        add(texto(activo, 300, 160)); add(texto("Binary", 300, 200)); add(texto("+85%", 800, 1700))
        for (k in 1..4) { val s = "%.4f".format(java.util.Locale.US, min + (max - min) * k / 5); add(texto(s, 1030, y(s.toDouble()))) }
        add(texto("%.6f".format(java.util.Locale.US, velas.last().cierre), 1030, y(velas.last().cierre)))
        if (eje) for (i in listOf(10, 25, 40)) if (i < velas.size) {
            val s = horaFinal - (velas.lastIndex - i) * segPorVela
            add(texto("%02d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60), x(i), 1540))
        }
        rotulos.forEachIndexed { i, r -> add(texto(r, 60, 1300 + i * 60)) }
        if (vence.isNotEmpty()) { add(texto(vence[0], 300, 1700)); vence.drop(1).forEach { add(texto(it, 300, 1740)) } }
    }

    companion object {
        fun rgb(r: Int, g: Int, b: Int) = (255 shl 24) or (r shl 16) or (g shl 8) or b
        val VERDE = rgb(44, 172, 64); val ROJO = rgb(219, 74, 49); val GRIS = rgb(130, 135, 145)
        val GRIS_REJILLA = rgb(66, 74, 92); val AZUL = rgb(0, 176, 232)

        fun serie(n: Int, semilla: Int, precio: Double = 1.1): List<Vela> {
            val r = kotlin.random.Random(semilla); var p = precio; var d = 0.0
            return List(n) {
                if (it % 11 == 0) d = r.nextDouble(-0.0004, 0.0004)
                val c = if (r.nextInt(12) == 0) p else p + d + r.nextDouble(-0.0005, 0.0005)
                Vela(p, maxOf(p, c) + r.nextDouble(0.0, 0.0003), minOf(p, c) - r.nextDouble(0.0, 0.0003), c).also { p = c }
            }
        }
        fun igual(a: Vela, b: Vela, t: Double) = abs(a.apertura - b.apertura) <= t && abs(a.cierre - b.cierre) <= t && abs(a.maximo - b.maximo) <= t && abs(a.minimo - b.minimo) <= t
    }
}
