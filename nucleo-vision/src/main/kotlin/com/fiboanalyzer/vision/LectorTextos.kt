package com.fiboanalyzer.vision

import java.text.Normalizer
import kotlin.math.abs

/** Interpreta los textos de la pantalla. Ante dos lecturas posibles devuelve null: nunca elige al azar. */
object LectorTextos {
    private fun plano(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").uppercase().trim()

    // --- Cuenta -------------------------------------------------------------------------------

    private val PRACTICA = Regex("""\bPRACTICE\b|CUENTA (DE )?PRACTICA|\bDEMO (ACCOUNT|BALANCE)\b|CUENTA (DE )?DEMO|SALDO DE PRACTICA""")
    private val REAL = Regex("""\bREAL (ACCOUNT|BALANCE)\b|CUENTA REAL|SALDO REAL""")

    /** Solo por su rótulo. El color o el importe del saldo no bastan para afirmarlo. */
    fun cuenta(textos: List<Texto>): Cuenta {
        val t = textos.map { plano(it.valor) }
        val p = t.any { PRACTICA.containsMatchIn(it) }
        val r = t.any { REAL.containsMatchIn(it) }
        return if (p == r) Cuenta.DESCONOCIDA else if (p) Cuenta.PRACTICE else Cuenta.REAL
    }

    // --- Activo -------------------------------------------------------------------------------

    private val DIVISAS = setOf("EUR", "USD", "GBP", "JPY", "AUD", "CAD", "CHF", "NZD", "SGD", "NOK", "SEK", "DKK", "PLN", "HUF",
        "CZK", "TRY", "ZAR", "MXN", "BRL", "COP", "CLP", "PEN", "INR", "IDR", "THB", "PHP", "HKD", "CNH", "BTC", "ETH", "LTC", "XRP",
        "XAU", "XAG", "SOL", "BNB", "ADA", "DOGE", "TRX", "BCH", "EOS", "DASH")
    private val PAR = Regex("""\b([A-Z]{3,4})\s?/\s?([A-Z]{3,4})\b(.*)""")
    private val OTROS = listOf("CRUDE OIL BRENT", "CRUDE OIL WTI", "GOLD", "SILVER", "NATURAL GAS", "PLATINUM", "APPLE", "AMAZON",
        "GOOGLE", "MICROSOFT", "TESLA", "META", "NETFLIX", "NVIDIA", "ALIBABA GROUP", "INTEL", "COCA-COLA", "MCDONALD'S", "NIKE",
        "OPENAI", "BITCOIN", "ETHEREUM", "TRUMP COIN", "MELANIA COIN", "US 100", "US 500", "US 30", "GERMANY 40", "UK 100", "JAPAN 225", "USOUSD", "UKOUSD")

    /**
     * Con varias pestañas abiertas se necesita uno que destaque: el que aparece más veces (pestaña y gráfico).
     * Un nombre cortado ("Crude Oi…") solo vale si corresponde a un único activo conocido.
     */
    fun activo(textos: List<Texto>): Activo? {
        val vistos = textos.mapNotNull { unActivo(plano(it.valor)) }.ifEmpty { dePestana(textos) }
        val porVeces = vistos.groupingBy { it.nombre }.eachCount()
        val max = porVeces.values.maxOrNull() ?: return null
        val nombre = porVeces.filterValues { it == max }.keys.singleOrNull() ?: return null
        val iguales = vistos.filter { it.nombre == nombre }
        // La mención cortada ("EUR/USD (O…") o completa de OTC pesa más que otra que lo omite.
        return Activo(nombre, iguales.any { it.otc })
    }

    private val TIPOS = setOf("BINARY", "BINARIA", "BINARIAS", "DIGITAL", "DIGITALES", "BLITZ", "TURBO")

    /**
     * Con la barra de pestañas a la vista (móvil en horizontal) solo vale la resaltada: las demás son otros gráficos.
     * Si no se ve ninguna resaltada, por ejemplo porque el semáforo la tapa, no se elige otra.
     */
    fun activoDePestana(textos: List<Texto>, resaltada: (Rect) -> Boolean): Activo? {
        val nombre = textos.filter { plano(it.valor) in TIPOS }.mapNotNull { encima(textos, it) }.filter { resaltada(it.caja) }.singleOrNull() ?: return null
        val t = plano(nombre.valor)
        val insignia = textos.any { plano(it.valor) == "OTC" && nombre.caja.x0 - it.caja.x1 in -5..3 * nombre.caja.alto && abs(it.caja.cy - nombre.caja.cy) < 2.5 * nombre.caja.alto }
        val base = t.substringBefore("(").trim()
        val a = unActivo(t) ?: Activo(base, OTC.containsMatchIn(t)).takeIf { base.length >= 3 && base.first().isLetter() && base.none { it == '$' || it == '%' || it == ':' } }
        return a?.copy(otc = a.otc || insignia)
    }

    fun hayPestanas(textos: List<Texto>) = textos.any { plano(it.valor) in TIPOS && encima(textos, it) != null }

    /** Texto situado justo encima de `tipo` y alineado con él por la izquierda. */
    private fun encima(textos: List<Texto>, tipo: Texto) = textos.filter {
        abs(it.caja.x0 - tipo.caja.x0) <= tipo.caja.alto && tipo.caja.cy - it.caja.cy in 0.5 * tipo.caja.alto..3.0 * tipo.caja.alto
    }.singleOrNull()

    /** Activo que no está en la lista: el nombre va justo encima del tipo de opción. Un nombre cortado sin paréntesis no se adivina. */
    private fun dePestana(textos: List<Texto>): List<Activo> = textos.filter { plano(it.valor) in TIPOS }.mapNotNull { tipo ->
        val t = encima(textos, tipo)?.let { plano(it.valor) } ?: return@mapNotNull null
        val base = t.substringBefore("(").trim()
        if ('(' !in t && ('…' in t || ".." in t)) return@mapNotNull null
        if (base.length < 3 || !base.first().isLetter() || base.any { !it.isLetterOrDigit() && it !in " .&'-/" }) return@mapNotNull null
        Activo(base, OTC.containsMatchIn(t))
    }

    // IQ Option solo usa el paréntesis del nombre para "(OTC)": cortado, "(…" significa lo mismo.
    private val OTC = Regex("""\(\s?([O0](TC|T|\.|…|$)|\.|…|$)|\bOTC\b""")
    /** El lector confunde I, L y 1, y también O y 0. */
    private fun clave(s: String) = s.replace(Regex("[L1|]"), "I").replace('0', 'O')

    private fun unActivo(t: String): Activo? {
        val otc = OTC.containsMatchIn(t)
        PAR.find(t)?.let { m ->
            val (a, b) = m.destructured
            if (a in DIVISAS && b in DIVISAS && a != b) return Activo("$a/$b", otc)
        }
        val cortado = '(' !in t && (t.contains("…") || t.contains(".."))
        val base = t.substringBefore("(").substringBefore("…").substringBefore("..").trim()
        if (base.length < 4) return null
        val c = if (cortado) OTROS.filter { clave(it).startsWith(clave(base)) } else OTROS.filter { clave(it) == clave(base) }
        return c.singleOrNull()?.let { Activo(it, otc) }
    }

    fun tipo(textos: List<Texto>): TipoOpcion {
        val t = textos.map { plano(it.valor) }
        val vistos = buildSet {
            for (x in t) when (x) {
                "BINARY", "BINARIA", "BINARIAS" -> add(TipoOpcion.BINARIA)
                "DIGITAL", "DIGITALES" -> add(TipoOpcion.DIGITAL)
                "BLITZ" -> add(TipoOpcion.BLITZ)
                "TURBO" -> add(TipoOpcion.TURBO)
            }
        }
        return vistos.singleOrNull() ?: TipoOpcion.DESCONOCIDO
    }

    /** "+85%", o un porcentaje a la derecha de "BENEFICIO". Los demás (sentimiento "78%") no son el pago. */
    fun pago(textos: List<Texto>): Int? {
        val rotulo = textos.singleOrNull { Regex("^(BENEFICIO|PROFIT)$").matches(plano(it.valor)) }?.caja
        return textos.mapNotNull { t ->
            val m = Regex("""^(\+?)\s?(\d{2,3})\s?%$""").find(t.valor.trim()) ?: return@mapNotNull null
            val junto = rotulo != null && t.caja.x0 >= rotulo.x1 - rotulo.alto && abs(t.caja.cy - rotulo.cy) < 3 * rotulo.alto
            m.groupValues[2].toInt().takeIf { m.groupValues[1] == "+" || junto }
        }.filter { it in 10..100 }.distinct().singleOrNull()
    }

    // --- Escala de precio ---------------------------------------------------------------------

    private val ENTERO = Regex("""\d{1,6}""")
    private val PRECIO = Regex("""\d{1,6}[.,]\d{1,8}""")

    class Escala(private val recta: Recta, val puntos: Int, val precioActual: Double?, val yActual: Double?) {
        fun precio(y: Double) = recta.y(y)
        fun pixel(precio: Double) = (precio - recta.origen) / recta.pendiente
        val porPixel get() = abs(recta.pendiente)
    }

    /**
     * Une tres clases de referencia: etiquetas del eje, "High/Low" (marcan el extremo de las velas) y precio actual.
     * Exige tres puntos alineados; así un número ajeno no puede fijar una escala falsa.
     */
    fun escala(textos: List<Texto>, velas: LecturaVelas, lineaBajo: (Rect) -> Double? = { null }): Escala? {
        val derecha = velas.velas.last().x + velas.paso / 2
        val arriba = velas.velas.minOf { it.mechaSup }.toDouble()
        val abajo = velas.velas.maxOf { it.mechaInf } + 1.0
        class P(val y: Double, val v: Double, val eje: Boolean)
        val puntos = mutableListOf<P>()
        val delEje = mutableListOf<Pair<Texto, Double>>()
        for (t in textos) {
            val p = plano(t.valor)
            if ('%' in p || '$' in p || ':' in p) continue
            // Un número entero ("345") solo puede ser del eje si está a la derecha del gráfico; la alineación decide después.
            val entero = ENTERO.matches(p) && t.caja.x0 > derecha
            val v = (if (entero) p else PRECIO.findAll(p.replace(" ", "")).singleOrNull()?.value)?.replace(',', '.')?.toDoubleOrNull() ?: continue
            when {
                Regex("""^(HIGH|MAX|ALTO|MAXIMO)\b""").containsMatchIn(p) -> puntos += P(arriba, v, false)
                Regex("""^(LOW|MIN|BAJO|MINIMO)\b""").containsMatchIn(p) -> puntos += P(abajo, v, false)
                t.caja.x0 > derecha -> delEje += t to v
            }
        }
        // El panel de la derecha también tiene precios ("STR 85.881 095"): fuera lo que quede más allá de la columna del eje.
        val columna = delEje.map { it.first.caja.x1 }
            .let { bordes -> bordes.firstOrNull { b -> bordes.count { abs(it - b) <= 6 } >= 3 } }
        if (columna != null) delEje.removeAll { it.first.caja.x0 > columna }
        fun decimalesDe(v: Double) = v.toBigDecimal().stripTrailingZeros().scale()
        // La etiqueta del precio actual, con más decimales, va centrada en su propia línea; las del eje, encima de la suya.
        // Si todas tienen los mismos decimales, el precio actual no se ha leído y todas son del eje.
        val masDecimales = delEje.maxOfOrNull { decimalesDe(it.second) }
        val soloEje = delEje.all { decimalesDe(it.second) == masDecimales }
        val lineas = delEje.filter { soloEje || decimalesDe(it.second) < masDecimales!! }.associate { it.first to lineaBajo(it.first.caja) }
        // Solo cuenta si todos los números están a la misma distancia de su línea: una coincidencia suelta desplazaría la escala.
        val distancias = lineas.map { (t, y) -> y?.minus(t.caja.cy) }.filterNotNull()
        val fiables = distancias.size >= 2 && distancias.max() - distancias.min() <= 3
        for ((t, v) in delEje) puntos += P((if (fiables && t in lineas) lineas[t] ?: (t.caja.cy + distancias.average()) else null) ?: t.caja.cy, v, true)
        val tol = maxOf(3.0, (textos.map { it.caja.alto }.filter { it > 0 }.minOrNull() ?: 12) * 0.25)
        var mejor: List<P> = emptyList()
        for (a in puntos) for (b in puntos) {
            if (b.y - a.y < 20 || a.v <= b.v) continue // Más abajo en pantalla = precio menor.
            val r = Recta.ajustar(listOf(a.y, b.y), listOf(a.v, b.v))!!
            val dentro = puntos.filter { abs((it.v - r.origen) / r.pendiente - it.y) <= tol }
            if (dentro.map { it.v }.distinct().size > mejor.map { it.v }.distinct().size) mejor = dentro
        }
        // Tres valores distintos y separados: dos etiquetas casi juntas no sirven como comprobación.
        if (mejor.map { it.v }.distinct().size < 3 || mejor.maxOf { it.y } - mejor.minOf { it.y } < 40) return null
        // Los rótulos de máximo y mínimo solo comprueban: su vela puede estar tapada o desvanecida en el borde. La escala sale del eje.
        val delEjeBuenos = mejor.filter { it.eje }
        val bastaElEje = delEjeBuenos.map { it.v }.distinct().size >= 2 && delEjeBuenos.maxOf { it.y } - delEjeBuenos.minOf { it.y } >= 40
        val base = if (bastaElEje) delEjeBuenos else mejor
        val recta = Recta.ajustar(base.map { it.y }, base.map { it.v }) ?: return null
        // Sin números del eje, los rótulos tienen que coincidir casi exactamente con el precio actual.
        if (!bastaElEje && base.any { abs((it.v - recta.origen) / recta.pendiente - it.y) > 1.5 }) return null
        sobreLaLinea(textos, puntos.filter { it.eje }.map { it.y to it.v }, recta)?.let { return it }
        // El precio actual lleva más decimales que el eje.
        val decimales = { x: P -> x.v.toBigDecimal().stripTrailingZeros().scale() }
        val actual = mejor.filter { it.eje }.let { e ->
            val m = e.maxOfOrNull(decimales) ?: 0
            e.filter { decimales(it) == m }.singleOrNull()?.takeIf { x -> e.count { decimales(it) < m } >= 1 || e.size == 1 }
        }
        return Escala(recta, mejor.size, actual?.v, actual?.y)
    }

    /**
     * En el móvil, cada número del eje va ENCIMA de su línea, pero la etiqueta del precio actual va centrada en la suya.
     * Si las etiquetas del eje concuerdan entre sí y el precio actual cae algo más abajo, manda este último.
     */
    private fun sobreLaLinea(textos: List<Texto>, eje: List<Pair<Double, Double>>, recta: Recta): Escala? {
        fun decimales(v: Double) = v.toBigDecimal().stripTrailingZeros().scale()
        val fino = eje.maxByOrNull { decimales(it.second) } ?: return null
        val resto = eje.filter { it !== fino && decimales(it.second) < decimales(fino.second) }
        val alto = textos.filter { abs(it.caja.cy - fino.first) < 1 }.maxOfOrNull { it.caja.alto } ?: return null
        val alineadas = resto.filter { abs((it.second - recta.origen) / recta.pendiente - it.first) <= 3 }
        val salto = fino.first - (fino.second - recta.origen) / recta.pendiente
        if (alineadas.size < 3 || salto < 0.25 * alto || salto > 1.3 * alto) return null
        return Escala(Recta(recta.pendiente, recta.origen - recta.pendiente * salto), alineadas.size + 1, fino.second, fino.first)
    }

    // --- Temporalidad -------------------------------------------------------------------------

    private val DURACIONES = listOf(5, 10, 15, 30, 60, 120, 300, 600, 900, 1800, 3600, 7200, 14400, 28800, 43200, 86400)
    private val HORA = Regex("""(?:^|\s)(\d{1,2}):(\d{2})(?::(\d{2}))?$""")

    /** Segundos por vela deducidos del eje de tiempo, o null si no hay al menos dos horas legibles. */
    fun segundosPorVelaSegunEje(textos: List<Texto>, paso: Double): Int? {
        val horas = textos.mapNotNull { t ->
            val m = HORA.find(t.valor.trim()) ?: return@mapNotNull null
            val (h, mi, s) = m.destructured
            if (h.toInt() > 23 || mi.toInt() > 59) null
            else Triple(t.caja.cx, t.caja.cy, h.toInt() * 3600 + mi.toInt() * 60 + (s.toIntOrNull() ?: 0))
        }
        // El eje es la fila inferior con más horas alineadas.
        val fila = horas.map { a -> horas.filter { abs(it.second - a.second) < 8 } }
            .maxWithOrNull(compareBy({ it.size }, { it.first().second }))?.sortedBy { it.first } ?: return null
        val pasos = fila.zipWithNext { a, b -> ((b.third - a.third + 86400) % 86400) / (b.first - a.first) * paso }
        if (pasos.isEmpty()) return null
        val candidatos = pasos.map { p -> DURACIONES.minByOrNull { abs(it - p) / it }!!.takeIf { abs(it - p) / it < 0.08 } }
        return candidatos.distinct().singleOrNull()
    }

    /** Todos los rótulos tipo "5s", "1m": puede haber dos (temporalidad y rango visible), por eso es un conjunto. */
    fun rotulosDuracion(textos: List<Texto>): Set<Int> = textos.filterNot { Regex("""^\d{1,2}\s?M$""").matches(it.valor.trim()) } // "1M" = un mes.
        .mapNotNull { t ->
        Regex("""^(\d{1,2})\s?(S|SEC|SEG|M|MIN|H|D)$""").find(plano(t.valor))?.let { m ->
            m.groupValues[1].toInt() * when (m.groupValues[2][0]) { 'S' -> 1; 'M' -> 60; 'H' -> 3600; else -> 86400 }
        }
    }.toSet()

    // --- Vencimiento --------------------------------------------------------------------------

    /** `ahoraSeg`: segundos desde medianoche en el teléfono. */
    private val VENCE = Regex("""^(EXPIRATION|EXPIRACION|VENCIMIENTO|VENCIM|EXPIRA|CADUCIDAD)( TIME)?\b""")

    /** Si el rótulo se ve, lo indicado a mano no vale: podría contradecir a la pantalla. */
    fun hayRotuloVencimiento(textos: List<Texto>) = textos.any { VENCE.containsMatchIn(plano(it.valor)) }

    fun vencimiento(textos: List<Texto>, ahoraSeg: Int): Vencimiento? {
        val rotulo = textos.filter { VENCE.containsMatchIn(plano(it.valor)) }.singleOrNull() ?: return null
        // El valor puede venir en la misma línea o justo debajo o al lado.
        val propios = listOf(rotulo.copy(valor = plano(rotulo.valor).replace(Regex("""^[A-Z ]+"""), "")))
        val cerca = textos.filter {
            it !== rotulo && it.caja.cy - rotulo.caja.cy in -0.6 * rotulo.caja.alto..3.5 * rotulo.caja.alto &&
                it.caja.x0 < rotulo.caja.x1 + 2 * rotulo.caja.ancho && it.caja.x1 > rotulo.caja.x0 - rotulo.caja.ancho / 2
        }
        val valores = (propios + cerca).mapNotNull { interpretarVencimiento(it.valor, ahoraSeg) }.distinct()
        return valores.singleOrNull()
    }

    private val DURACIONES_VENCIMIENTO = setOf(30, 60, 90, 120, 180, 240, 300, 600, 900)

    internal fun interpretarVencimiento(valor: String, ahoraSeg: Int): Vencimiento? {
        val t = plano(valor)
        Regex("""(?:^|\s)(\d{1,3})\s?(S|SEC|SEG|M|MIN|H)$""").find(t)?.let { m ->
            val s = m.groupValues[1].toInt() * when (m.groupValues[2][0]) { 'S' -> 1; 'M' -> 60; else -> 3600 }
            return Vencimiento(texto(s), s, Origen.PANTALLA)
        }
        val m = Regex("""(?:^|\D)(\d{1,2}):(\d{2})$""").find(t) ?: return null
        val a = m.groupValues[1].toInt(); val b = m.groupValues[2].toInt()
        if (b > 59) return null
        // "11:28" es una hora; "1:30" es una duración. Solo se acepta si una de las dos lecturas tiene sentido.
        val comoHora = if (a > 23) null else ((a * 3600 + b * 60 - ahoraSeg + 86400) % 86400).takeIf { it in 1..3600 }
        val comoDuracion = (a * 60 + b).takeIf { it in DURACIONES_VENCIMIENTO }
        return when {
            comoHora != null && comoDuracion == null -> Vencimiento("%02d:%02d".format(a, b), comoHora, Origen.PANTALLA)
            comoHora == null && comoDuracion != null -> Vencimiento(texto(comoDuracion), comoDuracion, Origen.PANTALLA)
            else -> null
        }
    }

    fun texto(seg: Int) = "%d:%02d".format(seg / 60, seg % 60)
}
