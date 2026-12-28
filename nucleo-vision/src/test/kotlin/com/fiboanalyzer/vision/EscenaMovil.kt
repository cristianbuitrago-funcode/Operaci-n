package com.fiboanalyzer.vision

import com.fiboanalyzer.analisis.Vela
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Gráfico de IQ Option en el móvil del usuario (2392×1080, horizontal), con las medidas y colores de sus capturas:
 * bordes suavizados, línea de precio de 2 px con halo, punto brillante, línea vertical de cierre de compra y cuenta atrás.
 * `segundo` es el momento dentro de la vela en curso: el gráfico se desplaza sin parar.
 */
class EscenaMovil(val velas: List<Vela>, val paso: Double, val segundo: Int, private val digital: Boolean = false, private val horaVela: Int = 18 * 3600 + 11 * 60) {
    val cuerpo = paso * 0.69
    private val max = velas.maxOf { it.maximo } + 0.05; private val min = velas.minOf { it.minimo } - 0.05
    val porPixel = maxOf((max - min) / 700, 1.0 / 456)
    fun y(p: Double) = 200 + (max - p) / porPixel
    /** La vela en curso nace en x=1668 y se aleja un paso por minuto. */
    fun x(i: Int) = 1668.0 - paso * (segundo / 60.0) - (velas.lastIndex - i) * paso
    private val px = IntArray(ANCHO * ALTO) { i -> val y = i / ANCHO; val x = i % ANCHO; if (x in 128..2058 && y in 128..1012) Escena.rgb(22, 28, 44) else Escena.rgb(27, 32, 47) }

    private fun mezcla(x: Int, y: Int, c: Int, a: Double) {
        if (x !in 0 until ANCHO || y !in 0 until ALTO || a <= 0) return
        val p = px[y * ANCHO + x]; val k = a.coerceAtMost(1.0)
        fun m(u: Int, v: Int) = (u + (v - u) * k).roundToInt()
        px[y * ANCHO + x] = Escena.rgb(m(rojo(p), rojo(c)), m(verde(p), verde(c)), m(azul(p), azul(c)))
    }
    /** Rectángulo con bordes fraccionarios, como los dibuja la tarjeta gráfica. */
    private fun rect(xa: Double, ya: Double, xb: Double, yb: Double, c: Int, opaco: Double = 1.0) {
        for (y in floor(ya).toInt()..floor(yb).toInt()) for (x in floor(xa).toInt()..floor(xb).toInt())
            mezcla(x, y, c, opaco * (minOf(xb, x + 1.0) - maxOf(xa, x.toDouble())).coerceIn(0.0, 1.0) * (minOf(yb, y + 1.0) - maxOf(ya, y.toDouble())).coerceIn(0.0, 1.0))
    }

    private val salto = listOf(0.1, 0.2, 0.5, 1.0, 2.0).first { it / porPixel > 120 }
    private val rejilla = generateSequence(floor(min / salto) * salto) { it + salto }.takeWhile { y(it) > 150 }.filter { y(it) < 960 }.toList()
    private val cadaVelas = listOf(5, 10, 15, 30, 60, 120).first { it * paso > 300 }
    private val marcas = velas.indices.filter { ((horaVela / 60) - (velas.lastIndex - it)) % cadaVelas == 0 && x(it) in 140.0..2000.0 }
    private val precio = velas.last().cierre

    init {
        rect(226.0, 0.0, 483.0, 128.0, Escena.rgb(43, 50, 66))
        for (p in rejilla) for (x in 130 until 2058 step 18) rect(x.toDouble(), y(p), x + 10.0, y(p) + 2, GRIS)
        for (i in marcas) for (y in 128 until 965 step 18) rect(x(i) - 1, y.toDouble(), x(i) + 1, y + 10.0, GRIS)
        for (y in 128 until 1012 step 14) rect(1643.0, y.toDouble(), 1645.0, y + 8.0, Escena.rgb(86, 91, 110))
        if (digital) { // Línea roja de cierre y su icono, vistos en opciones digitales.
            for (y in 128 until 920 step 15) rect(1664.0, y.toDouble(), 1666.0, y + 9.0, ROJO2)
            for (y in -26..26) for (x in -26..26) if (hypot(x.toDouble(), y.toDouble()) < 26) { mezcla(1667 + x, 943 + y, ROJO2, 1.0) }
            for (y in -26..26) for (x in -26..26) if (hypot(x.toDouble(), y.toDouble()) < 26) { mezcla(1654 + x, 943 + y, Escena.rgb(225, 232, 250), 1.0) }
        }
        velas.forEachIndexed { i, v ->
            val c = if (v.cierre == v.apertura) GRIS_VELA else if (v.cierre >= v.apertura) (if (digital) VERDE2 else VERDE) else if (digital) ROJO2 else ROJO; val cx = x(i)
            if (cx + cuerpo > 128) {
                rect(maxOf(128.0, cx - 1.2), y(v.maximo), cx + 1.2, y(v.minimo), c)
                val a = y(maxOf(v.apertura, v.cierre)); rect(maxOf(128.0, cx - cuerpo / 2), a, cx + cuerpo / 2, maxOf(a + 2, y(minOf(v.apertura, v.cierre))), c)
            }
        }
        if (!digital) rect(1668.0, 128.0, 1672.0, 1012.0, Escena.rgb(120, 125, 146))
        val yp = floor(y(precio)); val cx = x(velas.lastIndex)
        if (digital) { // Anillo sobre la vela y línea continua solo hacia la derecha.
            val gris = Escena.rgb(138, 148, 178)
            rect(cx + 6, yp - 2, 1880.0, yp + 2, Escena.rgb(107, 118, 150))
            for (y in -8..8) for (x in -8..8) { val d = hypot(x.toDouble(), y.toDouble()); if (d <= 7) mezcla((cx + x).toInt(), (yp + y).toInt(), if (d < 3) Escena.rgb(23, 31, 52) else gris, 1.0) }
            rect(cx + 31, yp - 19, cx + 107, yp + 19, Escena.rgb(0, 0, 0))
        } else {
        rect(130.0, yp - 3, 1660.0, yp + 3, Escena.rgb(25, 26, 32), 0.35)
        for (x in 130 until cx.toInt() step 15) rect(x.toDouble(), yp - 1, x + 9.0, yp + 1, BLANCO)
        rect(cx, yp - 1, cx + 38, yp + 1, BLANCO, 0.6)
        for (y in -26..26) for (x in -26..26) { val d = hypot(x.toDouble(), y.toDouble()); mezcla((cx + x).toInt(), (yp + y).toInt(), Escena.rgb(230, 238, 255), if (d < 5) 1.0 else if (d < 26) (26 - d) * 0.0025 else 0.0) }
        rect(cx + 48, yp - 19, cx + 122, yp + 19, Escena.rgb(4, 5, 8)); rect(1752.0, yp - 1, 1904.0, yp + 1, BLANCO); rect(1904.0, yp - 20, 2058.0, yp + 20, Escena.rgb(225, 232, 250))
        }
        rect(142.0, 230.0, 162.0, 800.0, ROJO); rect(142.0, 806.0, 162.0, 950.0, VERDE)
        rect(2079.0, 536.0, 2371.0, 742.0, VERDE); rect(2079.0, 763.0, 2371.0, 969.0, ROJO)
    }

    val imagen get() = Imagen(ANCHO, ALTO, px)
    fun px() = px.copyOf()

    /** `por`: multiplica los precios escritos, para probar ejes con números enteros. */
    fun textos(vence: String = "1 min", por: Int = 1): List<Texto> = buildList {
        fun t(v: String, cx: Double, cy: Double, an: Int, al: Int = 24) = add(Texto(v, Rect((cx - an / 2).toInt(), (cy - al / 2).toInt(), (cx + an / 2).toInt(), (cy + al / 2).toInt())))
        t("OpenAI (...", 396.0, 49.0, 137, 31); t("Blitz", 350.0, 84.0, 46); t("OTC", 275.0, 84.0, 40); t("CUENTA DE PRÁCTICA", 1834.0, 88.0, 228)
        t("VENCIM.", 2150.0, 185.0, 100); t(vence, 2302.0, 185.0, 92, 29); t("BENEFICIO", 2158.0, 442.0, 116); t("85%", 2299.0, 460.0, 101, 48)
        for (p in rejilla) t((if (por == 1) "%.1f" else "%.0f").format(java.util.Locale.US, p * por), 2022.0, y(p) - 14, 57)
        t("%.6f".format(java.util.Locale.US, precio * por), 1981.0, floor(y(precio)), 144, 28); t("00:%02d".format(60 - segundo.coerceIn(1, 59)), x(velas.lastIndex) + 85, floor(y(precio)), 57)
        for (i in marcas) { val m = horaVela / 60 - (velas.lastIndex - i); t("%02d:%02d".format(m / 60, m % 60), x(i), 991.0, 57) }
        t("1m", 604.0, 1048.0, 36); listOf("1M", "1D", "3H", "1H", "38m", "15m", "5m").forEachIndexed { i, r -> t(r, 737.0 + i * 203, 1048.0, 38) }
        if (digital) t("%.6f".format(java.util.Locale.US, precio + 0.0023).let { it.dropLast(3) + " " + it.takeLast(3) }, 2281.0, 329.0, 137, 29) // Precio de ejercicio "STR".
        t("CALL", 2243.0, 640.0, 120, 40); t("PUT", 2243.0, 866.0, 92, 40)
    }

    companion object {
        const val ANCHO = 2392; const val ALTO = 1080
        private val GRIS = Escena.rgb(45, 51, 68); private val BLANCO = Escena.rgb(252, 255, 255)
        private val VERDE = Escena.rgb(3, 182, 56); private val ROJO = Escena.rgb(215, 74, 56)
        private val GRIS_VELA = Escena.rgb(94, 103, 134); private val VERDE2 = Escena.rgb(49, 164, 109); private val ROJO2 = Escena.rgb(229, 73, 77)

        /** Velas cerradas y, para la última, su recorrido segundo a segundo. */
        fun sesion(n: Int, semilla: Int): Pair<List<Vela>, List<Vela>> {
            val r = java.util.Random(semilla.toLong()); var p = 147.3
            fun vela(): List<Vela> { val a = p; var alto = a; var bajo = a
                return List(60) { p += r.nextGaussian() * 0.012; alto = maxOf(alto, p); bajo = minOf(bajo, p); Vela(a, alto, bajo, p) } }
            // Una de cada quince cierra justo donde abrió: IQ Option la pinta de gris y sin cuerpo.
            return List(n) { i -> vela().last().let { if (i % 15 == 7) { p = it.apertura; it.copy(cierre = it.apertura) } else it } } to vela()
        }
    }
}
