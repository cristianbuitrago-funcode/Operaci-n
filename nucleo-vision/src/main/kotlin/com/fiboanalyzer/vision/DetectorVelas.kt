package com.fiboanalyzer.vision

import kotlin.math.abs
import kotlin.math.roundToInt

/** Vela en píxeles. `y` crece hacia abajo. `sube` es null en una vela sin cuerpo (gris). */
data class VelaPx(val x: Double, val sube: Boolean?, val mechaSup: Int, val cuerpoSup: Int, val cuerpoInf: Int, val mechaInf: Int)

/** `velas`: tramo continuo más reciente, la última es la vela en curso.
 * `enCursoSinCuerpo`: la vela en curso está ahí, pero la línea de precio tapa su cuerpo; de ella solo se conoce la mecha.
 */
data class LecturaVelas(val velas: List<VelaPx>, val paso: Double, val anchoCuerpo: Int, val huecoDescartado: Boolean, val enCursoSinCuerpo: Boolean = false)

/**
 * Localiza velas por forma y repetición: cuerpos rectangulares, de igual ancho y a distancia constante.
 * Los botones, indicadores y textos no cumplen las tres condiciones.
 */
object DetectorVelas {
    private const val ANCHO_MIN = 4
    private const val MECHA_MAX = 6 // Columnas de mecha que pueden dividir un cuerpo.
    private const val CORTE = 4 // Grosor máximo de una línea (indicador, precio actual) que cruza una vela.

    private const val LLENO = 60 // % de la fila coloreado para ser cuerpo; admite un indicador cruzándolo en diagonal.

    private class Semilla(val x0: Int, val x1: Int, val y0: Int, val y1: Int, val c: Byte) {
        val ancho get() = x1 - x0 + 1
        val centro get() = (x0 + x1) / 2.0
    }

    fun detectar(img: Imagen, zona: Rect = Rect(0, 0, img.ancho, img.alto)): LecturaVelas? {
        val completa = Mascara(img, zona)
        val barra = finBarraLateral(completa)
        val semillas = semillas(completa).filter { it.x0 > barra + 1 }
        if (semillas.size < 5) return null
        val ancho = anchoDominante(semillas) ?: return null
        val tol = maxOf(1, ancho / 8)
        val cuerpos = semillas.filter { abs(it.ancho - ancho) <= tol }.sortedBy { it.centro }
        val (paso, fase) = rejilla(cuerpos, ancho) ?: return null
        val alineadas = grupoPrincipal(
            cuerpos.filter { val k = (it.centro - fase) / paso; abs(k - k.roundToInt()) * paso <= tol + 1.0 }, paso)
        val enRejilla = mismaFranja(alineadas, zona.alto)
        if (enRejilla.size < 5) return null
        // Franja de las velas con margen para mechas y saltos: fuera quedan botones y pestañas.
        val margen = (enRejilla.maxOf { it.y1 } - enRejilla.minOf { it.y0 }) / 4 + 2 * ancho
        val m = completa.recortar(enRejilla.minOf { it.y0 } - margen, enRejilla.maxOf { it.y1 } + margen)
        // Afina paso y fase por mínimos cuadrados: con muchas velas, un error pequeño se acumula.
        val ks = enRejilla.map { ((it.centro - fase) / paso).roundToInt().toDouble() }
        val recta = Recta.ajustar(ks, enRejilla.map { it.centro }) ?: return null
        val kMin = ks.min().toInt(); val kMax = ks.max().toInt()

        // El punto del precio está siempre sobre la vela en curso: si se ve, él decide cuál es y nada a su derecha es una vela.
        val puntero = (kMax + 8 downTo maxOf(kMin, kMax - 4)).firstNotNullOfOrNull { k ->
            val x = recta.y(k.toDouble()); punteroPrecio(m, x.roundToInt())?.let { y -> k to VelaPx(x, null, y, y, y, y) }
        }
        val viva = puntero?.second
        val salida = mutableListOf<VelaPx?>()
        // Las velas de los bordes pueden no dar semilla (brillo o línea de precio): se busca mientras haya continuidad.
        fun aislada(k: Int): Boolean {
            val c = recta.y(k.toDouble()); val fuera = recta.pendiente / 2
            if (medirGris(m, c, ancho, recta.pendiente, null, viva) != null) return true
            return listOf(SUBE, BAJA).any { cl ->
                val v = medir(m, c, ancho, cl)
                v != null && listOf(c - fuera, c + fuera).none { x ->
                    (v.cuerpoSup..v.cuerpoInf).count { m[x.roundToInt(), it] == cl } * 2 > v.cuerpoInf - v.cuerpoSup + 1
                }
            }
        }
        var desde = kMin; while (recta.y(desde - 1.0) - ancho / 2.0 > barra + 1 && aislada(desde - 1)) desde--
        // Por la derecha se mira más lejos: perder en silencio las últimas velas sería lo más peligroso.
        // Si aparece una tras un tramo ilegible, ese tramo cuenta como hueco.
        var hasta = puntero?.let { it.first - 1 } ?: kMax
        if (viva == null) while (true) hasta = (1..3).map { hasta + it }.firstOrNull { aislada(it) } ?: break
        for (k in desde..hasta) {
            val c = recta.y(k.toDouble())
            val propia = enRejilla.filter { abs(it.centro - c) <= tol + 1.0 }.maxByOrNull { it.y1 - it.y0 }
            salida += propia?.let { medir(m, c, ancho, it.c, (it.y0 + it.y1) / 2) }
                ?: listOf(SUBE, BAJA).mapNotNull { medir(m, c, ancho, it) }.maxByOrNull { it.cuerpoInf - it.cuerpoSup }
                ?: medirGris(m, c, ancho, recta.pendiente, salida.lastOrNull(), viva)
                ?: viva?.let { bajoLaLinea(m, c, ancho, it.cuerpoSup) }
        }
        // Un hueco interior rompe la continuidad: solo se conserva lo posterior.
        val corte = salida.indexOfLast { it == null }
        val velas = salida.drop(corte + 1).filterNotNull()
        if (velas.isEmpty()) return null
        if (viva != null) return LecturaVelas(velas + viva, recta.pendiente, ancho, corte >= 0, true)
        return when (val r = restosALaDerecha(m, velas, recta.pendiente, ancho)) {
            Resto.Ilegible -> null
            is Resto.EnCurso -> LecturaVelas(velas + r.vela, recta.pendiente, ancho, corte >= 0, true)
            Resto.Nada -> LecturaVelas(velas, recta.pendiente, ancho, corte >= 0)
        }
    }

    private class Mascara private constructor(val img: Imagen, val z: Rect, private val origen: Rect, private val datos: ByteArray) {
        constructor(img: Imagen, z: Rect) : this(img, z, z, ByteArray(z.ancho * z.alto).also { d ->
            var i = 0
            for (y in z.y0 until z.y1) for (x in z.x0 until z.x1) d[i++] = clase(img[x, y])
        })
        fun recortar(y0: Int, y1: Int) = Mascara(img, Rect(z.x0, maxOf(z.y0, y0), z.x1, minOf(z.y1, y1 + 1)), origen, datos)
        operator fun get(x: Int, y: Int): Byte =
            if (x < z.x0 || x >= z.x1 || y < z.y0 || y >= z.y1) NADA else datos[(y - origen.y0) * origen.ancho + x - origen.x0]
    }

    /** Última columna de la barra vertical PUT/CALL del borde izquierdo, que puede medir como una vela. -1 si no hay. */
    private fun finBarraLateral(m: Mascara): Int =
        (m.z.x0 until m.z.x0 + m.z.ancho / 10).lastOrNull { x -> (m.z.y0 until m.z.y1).count { m[x, it] != NADA } * 100 > m.z.alto * 18 } ?: -1

    /** Descarta cuerpos aparentes separados en vertical del resto, como letras dentro de un botón. */
    private fun mismaFranja(c: List<Semilla>, alto: Int): List<Semilla> {
        val grupos = mutableListOf<MutableList<Semilla>>()
        var fin = 0
        for (s in c.sortedBy { it.y0 }) {
            if (grupos.isEmpty() || s.y0 - fin > alto * 0.12) { grupos += mutableListOf(s); fin = s.y1 }
            else { grupos.last() += s; fin = maxOf(fin, s.y1) }
        }
        return grupos.maxByOrNull { it.size } ?: emptyList()
    }

    /** Agrupa columnas vecinas cuyo tramo de color tiene casi los mismos extremos. */
    private fun semillas(m: Mascara): List<Semilla> {
        val abiertas = mutableListOf<IntArray>() // x0, y0, y1, clase, última columna del cuerpo, última columna válida
        val fin = mutableListOf<Semilla>()
        fun cerrar(a: IntArray) { if (a[4] - a[0] + 1 >= ANCHO_MIN) fin += Semilla(a[0], a[4], a[1], a[2], a[3].toByte()) }
        for (x in m.z.x0 until m.z.x1) {
            var y = m.z.y0
            while (y < m.z.y1) {
                val c = m[x, y]
                if (c == NADA) { y++; continue }
                val ini = y
                var finTramo = y
                while (y < m.z.y1 && y - finTramo <= CORTE) { if (m[x, y] == c) finTramo = y; y++ }
                y = finTramo + 1
                if (y - ini < 2) continue
                val vivas = abiertas.filter { it[5] == x - 1 && it[3] == c.toInt() }
                val igual = vivas.filter { abs(it[1] - ini) <= 1 && abs(it[2] - (y - 1)) <= 1 }.minByOrNull { it[0] }
                // La columna de la mecha contiene al cuerpo y lo sobrepasa: el cuerpo sigue detrás de ella.
                vivas.filter { it !== igual && ini <= it[1] + 1 && y - 1 >= it[2] - 1 && x - it[4] <= MECHA_MAX }.forEach { it[5] = x }
                if (igual != null) { igual[4] = x; igual[5] = x }
                else abiertas += intArrayOf(x, ini, y - 1, c.toInt(), x, x)
            }
            abiertas.removeAll { a -> (a[5] < x).also { if (it) cerrar(a) } }
        }
        abiertas.forEach(::cerrar)
        return fin
    }

    private fun anchoDominante(s: List<Semilla>): Int? {
        val porAncho = s.groupingBy { it.ancho }.eachCount()
        fun veces(a: Int) = (-1..1).sumOf { porAncho[a + it] ?: 0 }
        // Debe repetirse (un botón no lo hace) y se pondera por el ancho (los restos de letras son muchos, pero estrechos).
        return porAncho.keys.filter { veces(it) >= 4 }.maxByOrNull { (veces(it) * 100 + porAncho.getValue(it)) * it }
    }

    private fun rejilla(c: List<Semilla>, ancho: Int): Pair<Double, Double>? {
        val saltos = c.zipWithNext { a, b -> b.centro - a.centro }.filter { it > ancho * 0.9 && it < ancho * 4.0 }
        if (saltos.size < 3) return null
        // El paso real es el salto corto más repetido; los largos son velas grises o tapadas.
        val paso = saltos.maxByOrNull { p -> saltos.count { abs(it - p) <= 1.0 } * 100 - p }!!
        val fino = saltos.filter { abs(it - paso) <= 1.0 }.average()
        val centro = c[c.size / 2].centro
        val fase = c.map { it.centro }.maxByOrNull { f -> c.count { val k = (it.centro - f) / fino; abs(k - k.roundToInt()) < 0.12 } } ?: centro
        return fino to fase
    }

    /** Un botón alineado por casualidad queda lejos de las velas: se conserva el grupo más numeroso. */
    private fun grupoPrincipal(c: List<Semilla>, paso: Double): List<Semilla> {
        val grupos = mutableListOf<MutableList<Semilla>>()
        for (s in c) {
            val g = grupos.lastOrNull()
            if (g != null && s.centro - g.last().centro < 4.5 * paso) g += s else grupos += mutableListOf(s)
        }
        return grupos.maxByOrNull { it.size } ?: emptyList()
    }

    private fun medir(m: Mascara, c: Double, ancho: Int, clase: Byte, contiene: Int? = null): VelaPx? {
        val x0 = (c - ancho / 2.0 + 1).roundToInt(); val x1 = (c + ancho / 2.0 - 1).roundToInt()
        val n = (x1 - x0 + 1).coerceAtLeast(1)
        fun cobertura(y: Int) = (x0..x1).count { m[it, y] == clase } * 100 / n
        // Cuerpo: mayor grupo de filas llenas, tolerando la línea fina que lo cruce.
        var mejor: IntRange? = null
        var ini = -1; var ult = -1
        fun cerrar() { val b = mejor; if (ini >= 0 && (contiene == null || contiene in ini - 1..ult + 1) && (b == null || ult - ini > b.last - b.first)) mejor = ini..ult }
        for (y in m.z.y0 until m.z.y1) if (cobertura(y) >= LLENO) {
            if (ini >= 0 && y - ult > CORTE + 1) { cerrar(); ini = -1 }
            if (ini < 0) ini = y
            ult = y
        }
        cerrar()
        val cuerpo = mejor ?: return null
        if (cuerpo.first <= m.z.y0 || cuerpo.last >= m.z.y1 - 1) return null // Cortada por el borde.
        // Filas más anchas que una mecha pero incompletas: algo tapa la vela. Mejor sin lectura que un cuerpo falso.
        val mechaMax = maxOf(4, ancho / 3)
        val dudosas = (maxOf(m.z.y0, cuerpo.first - 60 - ancho) until minOf(m.z.y1, cuerpo.last + 60 + ancho)).count { y ->
            y !in cuerpo.first - 1..cuerpo.last + 1 && (x0..x1).count { m[it, y] == clase } > mechaMax && pegada(m, c, y, cuerpo, clase)
        }
        if (dudosas > 2) return null
        // Una etiqueta de otro color sobre la vela ("$100" al operar) también la tapa.
        val otra = if (clase == SUBE) BAJA else SUBE
        val ajenas = (maxOf(m.z.y0, cuerpo.first - 8) until minOf(m.z.y1, cuerpo.last + 9)).count { y -> (x0..x1).count { m[it, y] == otra } > mechaMax }
        if (ajenas > CORTE) return null
        // Un cuerpo muy fino que continúa a ambos lados es una línea horizontal, no una vela.
        if (cuerpo.last - cuerpo.first < CORTE) {
            val lado = maxOf(3, ancho / 2)
            fun sigue(xs: IntRange) = xs.count { x -> cuerpo.any { m[x, it] == clase } } * 10 >= lado * 4
            if (sigue(x0 - 2 - lado until x0 - 2) && sigue(x1 + 3..x1 + 2 + lado)) return null
        }
        val cx = c.roundToInt()
        // Una mecha de 1 o 2 píxeles repartida entre columnas pierde viveza: basta con que domine el color de su vela.
        fun tenue(p: Int) = if (clase == SUBE) verde(p) - maxOf(rojo(p), azul(p)) > 40 else rojo(p) - maxOf(verde(p), azul(p)) > 40
        fun hayMecha(y: Int) = (cx - 1..cx + 1).any { m[it, y] == clase || tenue(m.img[it, y]) }
        // Mecha: continua desde el cuerpo. Un salto fino solo vale si la mecha sigue después.
        fun recorrer(desde: Int, dir: Int): Int {
            var y = desde; var fin = desde
            while (y + dir in m.z.y0 until m.z.y1 && abs(y + dir - fin) <= CORTE) { y += dir; if (hayMecha(y)) fin = y }
            return fin
        }
        val sup = recorrer(cuerpo.first, -1); val inf = recorrer(cuerpo.last, 1)
        if (sup <= m.z.y0 || inf >= m.z.y1 - 1) return null
        return VelaPx(c, clase == SUBE, sup, cuerpo.first, cuerpo.last, inf)
    }

    private sealed interface Resto {
        data object Nada : Resto
        data object Ilegible : Resto
        class EnCurso(val vela: VelaPx) : Resto
    }

    /** Color de vela justo después de la última leída: hay velas que no se pudieron leer. Una línea vertical fina no cuenta. */
    private fun restosALaDerecha(m: Mascara, velas: List<VelaPx>, paso: Double, ancho: Int): Resto {
        val u = velas.takeLast(5)
        val y0 = maxOf(m.z.y0, u.minOf { it.mechaSup } - 2 * ancho); val y1 = minOf(m.z.y1, u.maxOf { it.mechaInf } + 2 * ancho)
        val ini = (velas.last().x + ancho / 2.0 + 3).roundToInt(); val fin = minOf(m.z.x1, (velas.last().x + 3.5 * paso).roundToInt())
        val columnas = (ini until fin).count { x ->
            var y = y0; var racha = 0
            while (y < y1 && racha <= CORTE) { racha = if (m[x, y] != NADA) racha + 1 else 0; y++ }
            racha > CORTE
        }
        if (columnas >= maxOf(5, ancho / 3)) return Resto.Ilegible
        // Vela gris confundida con la línea de precio: se delata por su mecha, un trazo vertical corto en su sitio.
        for (k in 1..2) {
            val cx = (velas.last().x + k * paso).roundToInt()
            if (cx + 4 >= m.z.x1) break
            fun luz(x: Int, y: Int) = m.img[x, y].let { rojo(it) + verde(it) + azul(it) }
            var racha = 0; var cortas = 0
            fun trazo(y: Int) = (cx - 1..cx + 1).maxOf { luz(it, y) } - maxOf(luz(cx - 4, y), luz(cx + 4, y)) > 60
            for (y in y0..y1) {
                // Fondo casi negro: es el recuadro de la cuenta atrás ("00:05"), no el gráfico.
                val recuadro = y < y1 && minOf(luz(cx - 4, y), luz(cx + 4, y)) < 30
                if (y < y1 && !recuadro && trazo(y)) racha++ else { if (racha in CORTE..(y1 - y0) * 8 / 10) cortas++; racha = 0 }
            }
            if (cortas !in 1..2) continue // Muchos trazos iguales son una línea vertical discontinua (cierre de compra).
            // La línea vertical de cierre de compra (gris o roja) sigue mucho más allá de las velas; una mecha, no.
            val fuera = (maxOf(0, y0 - 300) until y0) + (y1 until minOf(m.img.alto, y1 + 300))
            if (fuera.size >= 60 && fuera.count(::trazo) * 100 >= fuera.size * 30) {
                if ((y0 until y1).none { y -> (cx - ancho / 2..cx + ancho / 2).count { m[it, y] != NADA } > 4 }) continue
                return Resto.Ilegible
            }
            // Mecha de color en el sitio siguiente y nada más allá: es la vela en curso, con el cuerpo bajo la línea de precio.
            val color = (y0 until y1).filter { y -> (cx - 1..cx + 1).any { m[it, y] != NADA } }
            if (k == 1 && color.size >= CORTE) {
                return Resto.EnCurso(VelaPx(cx.toDouble(), null, color.first(), color.first(), color.last(), color.last()))
            }
            return Resto.Ilegible
        }
        return Resto.Nada
    }

    /** Fila del punto del precio: de él sale hacia la derecha la línea que une la vela en curso con su precio. */
    private fun punteroPrecio(m: Mascara, cx: Int): Int? {
        if (cx - 9 < m.z.x0 || cx + 24 >= m.z.x1) return null
        fun luz(x: Int, y: Int) = m.img[x, y].let { rojo(it) + verde(it) + azul(it) }
        fun trazo(x: Int, y: Int) = luz(x, y) - maxOf(luz(x, y - 5), luz(x, y + 5)) > 60
        // Las líneas verticales de cierre pueden interrumpirla unos píxeles.
        val filas = (m.z.y0 + 5 until m.z.y1 - 5).filter { y -> (cx + 9..cx + 24).count { trazo(it, y) } >= 5 }
        // La cuadrícula también es continua y las velas la cortan: hace falta ver además el punto o anillo del precio, más claro que la línea vertical de cierre.
        fun claro(x: Int, y: Int): Boolean { val p = m.img[x, y]; return luz(x, y) > 440 && maxOf(rojo(p), verde(p), azul(p)) - minOf(rojo(p), verde(p), azul(p)) < 60 }
        return filas.filter { y -> (-4..4).sumOf { dy -> (-4..4).count { claro(cx + it, y + dy) } } >= 37 &&
            // Es pequeño: la etiqueta del precio y el icono del reloj forman manchas mucho mayores.
            (maxOf(0, y - 14)..minOf(m.img.alto - 1, y + 14)).sumOf { yy -> (maxOf(0, cx - 14)..minOf(m.img.ancho - 1, cx + 14)).count { claro(it, yy) } } <= 260 }
            .let { f -> if (f.isEmpty() || f.last() - f.first() > 6) null else f[f.size / 2] }
    }

    /** ¿La fila `y` está unida al cuerpo, o solo separada por algo que tapa (hasta un ancho de vela)? */
    private fun pegada(m: Mascara, c: Double, y: Int, cuerpo: IntRange, clase: Byte): Boolean {
        val d = if (y < cuerpo.first) cuerpo.first - y else y - cuerpo.last
        val cx = c.roundToInt()
        // Una línea de indicador es fina: exige que haya color también en filas cercanas del mismo lado.
        return d <= 60 && (y - 3..y + 3).count { yy -> (cx - 8..cx + 8).any { m[it, yy] == clase } } >= 6
    }

    /** Vela casi sin cuerpo tapada por la línea de precio `y`: se sabe por la mecha que asoma por encima o por debajo. */
    private fun bajoLaLinea(m: Mascara, c: Double, ancho: Int, y: Int): VelaPx? {
        val cx = c.roundToInt(); val lado = (ancho / 4).coerceAtLeast(2)
        if (cx - ancho < m.z.x0 || cx + ancho >= m.z.x1) return null
        fun luz(x: Int, yy: Int) = m.img[x, yy].let { rojo(it) + verde(it) + azul(it) }
        fun mecha(yy: Int) = (cx - 1..cx + 1).maxOf { luz(it, yy) } - maxOf(luz(cx - lado - 1, yy), luz(cx + lado + 1, yy)) > 60
        fun recorrer(dir: Int): Int {
            var fin = y; var yy = y
            while (yy + dir in m.z.y0 until m.z.y1 && abs(yy + dir - fin) <= (if (fin == y) CORTE + 1 else 1)) { yy += dir; if (abs(yy - y) >= 2 && mecha(yy)) fin = yy }
            return fin
        }
        val sup = recorrer(-1); val inf = recorrer(1)
        if (y - sup < 2 * CORTE && inf - y < 2 * CORTE || sup <= m.z.y0 || inf >= m.z.y1 - 1) return null
        return VelaPx(c, null, sup, y, y, inf)
    }

    /** Vela sin cuerpo: trazo gris del ancho de una vela que no continúa hacia los lados, como sí hace la rejilla. */
    private fun medirGris(m: Mascara, c: Double, ancho: Int, paso: Double, anterior: VelaPx?, viva: VelaPx?): VelaPx? {
        val img = m.img
        val x0 = (c - ancho / 2.0 + 1).roundToInt(); val x1 = (c + ancho / 2.0 - 1).roundToInt()
        val fuera = ((paso - ancho) / 2).roundToInt().coerceAtLeast(2)
        if (x0 - fuera < m.z.x0 || x1 + fuera >= m.z.x1) return null
        fun luz(x: Int, y: Int) = rojo(img[x, y]) + verde(img[x, y]) + azul(img[x, y])
        // La línea de precio es casi blanca; una vela gris, no.
        fun gris(x: Int, y: Int): Boolean { if (luz(x, y) > 560) return false; val p = img[x, y]; val a = maxOf(rojo(p), verde(p), azul(p)); return a - minOf(rojo(p), verde(p), azul(p)) < 55 && a > 85 } // En el móvil es azulado: 94,103,134.
        val filas = (m.z.y0 + 2 until m.z.y1 - 2).filter { y ->
            val lleno = (x0..x1).count { gris(it, y) } * 100 >= (x1 - x0 + 1) * 90
            val dentro = (x0..x1).sumOf { luz(it, y) } / (x1 - x0 + 1)
            lleno && dentro - luz(x0 - fuera, y) > 60 && dentro - luz(x1 + fuera, y) > 60
        }
        if (filas.isEmpty() || filas.last() - filas.first() > 4) return null // Nada, o más de un candidato.
        val y = filas[filas.size / 2]
        // Un guion de la línea de precio mide como una vela estrecha: lo delata que la fila se repite a los lados.
        val lejos = (6 * paso).roundToInt()
        // A la derecha de la vela en curso solo queda la línea gris que la une con su precio.
        val tope = viva?.let { (it.x - paso / 2).toInt() } ?: m.z.x1
        val vecinos = (maxOf(m.z.x0, x0 - lejos) until minOf(m.z.x1, x1 + lejos, tope)).count { x -> (x < x0 - 1 || x > x1 + 1) && gris(x, y) }
        if (vecinos > 2 * ancho) return null
        // Debe estar donde cerró la vela anterior, con margen amplio para saltos.
        if (anterior != null && abs(y - (anterior.cuerpoSup + anterior.cuerpoInf) / 2) > m.z.alto / 4) return null
        val cx = c.roundToInt()
        val lado = (ancho / 4).coerceAtLeast(2)
        fun contraste(xs: IntRange, yy: Int) = xs.maxOf { luz(it, yy) } - maxOf(luz(cx - lado - 1, yy), luz(cx + lado + 1, yy))
        // La mecha tiene el mismo gris que el cuerpo; la rejilla vertical es más tenue.
        val propio = (x0..x1).sumOf { luz(it, y) } / (x1 - x0 + 1) - maxOf(luz(x0 - fuera, y), luz(x1 + fuera, y))
        fun mecha(yy: Int) = yy in m.z.y0 until m.z.y1 && contraste(cx - 1..cx + 1, yy) > maxOf(45, propio * 6 / 10)
        // La línea de precio (2 px y su halo) puede cortar la mecha: se salta si continúa al otro lado.
        fun recorrer(dir: Int): Int {
            var fin = y; var yy = y
            while (true) {
                yy += dir
                if (mecha(yy)) fin = yy
                else if (abs(yy - fin) > if (viva != null && abs(yy - viva.cuerpoSup) <= CORTE) 2 * CORTE else 1) return fin
            }
        }
        val sup = recorrer(-1); val inf = recorrer(1)
        if (sup <= m.z.y0 || inf >= m.z.y1 - 1) return null
        return VelaPx(c, null, sup, y, y, inf)
    }
}

/** Recta por mínimos cuadrados. */
data class Recta(val pendiente: Double, val origen: Double) {
    fun y(x: Double) = pendiente * x + origen

    companion object {
        fun ajustar(xs: List<Double>, ys: List<Double>): Recta? {
            val mx = xs.average(); val my = ys.average()
            val sxx = xs.sumOf { (it - mx) * (it - mx) }
            if (xs.size < 2 || sxx == 0.0) return null
            val p = xs.indices.sumOf { (xs[it] - mx) * (ys[it] - my) } / sxx
            return Recta(p, my - p * mx)
        }
    }
}
