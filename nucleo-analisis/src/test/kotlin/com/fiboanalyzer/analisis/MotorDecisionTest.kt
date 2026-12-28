package com.fiboanalyzer.analisis

import org.junit.Assert.*
import org.junit.Test
import java.util.stream.IntStream
import kotlin.math.sqrt
import kotlin.random.Random

class MotorDecisionTest {
    private val motor = MotorDecision()
    private val minuto = Entorno(60, 60)

    /** Dos subidas escalonadas, impulso 105→125 y retroceso de 14 velas hasta `fin`. A = 104,8; B = 125,2. */
    private fun retroceso(fin: Double, n: Int = 14) = camino(106.0, 12 to 96.0, 10 to 104.0, 5 to 100.0, 10 to 110.0, 5 to 105.0, 20 to 125.0, n to fin)
    /** Envolvente con mecha amplia: mínimo 112,9 = 60,3 %. */
    private val vuelta = Vela(114.4, 115.8, 112.9, 115.7)
    private val buena = retroceso(114.4) + vuelta

    @Test fun `SUBIR con puntos comprobados a mano`() {
        val d = motor.decidir(buena, minuto)
        assertEquals("${d.bloqueos} ${d.puntuacion}", Accion.SUBIR, d.accion)
        assertEquals(ZonaFib.PRINCIPAL, d.zona) // (125,2 − 112,9) / 20,4 = 60,3 %
        val p = d.puntuacion!!
        assertEquals(25, p.fibonacci)    // 20,4 > 5 ATR, 100 % a favor y zona principal
        assertEquals(20, p.priceAction)  // Envolvente y rechazo
        assertEquals(15, p.tendencia); assertEquals(15, p.estructura); assertEquals(5, p.volatilidad); assertEquals(5, p.reconocimiento)
        assertEquals(p.fibonacci + p.priceAction + p.tendencia + p.estructura + p.soporte + p.indicadores + p.volatilidad + p.reconocimiento + p.penalizaciones.sumOf { it.second }, p.total)
        assertTrue("Envolvente alcista" in d.confirmaciones && "Rechazo de la zona" in d.confirmaciones)
    }

    @Test fun `BAJAR es el espejo exacto`() {
        val d = motor.decidir(reflejar(buena), minuto); val s = motor.decidir(buena, minuto)
        assertEquals(Accion.BAJAR, d.accion); assertEquals(s.puntuacion, d.puntuacion); assertTrue("Envolvente bajista" in d.confirmaciones)
    }

    @Test fun `V11 tocar la zona no es una entrada`() {
        val d = motor.decidir(retroceso(114.4), minuto)
        assertEquals(Accion.NO_OPERAR, d.accion); assertEquals(listOf(Bloqueo.SIN_CONFIRMACION), d.bloqueos)
    }

    @Test fun `V14 con vela contraria`() {
        // Martillo rojo que a la vez envuelve a una vela verde anterior.
        val v = retroceso(114.0) + Vela(114.0, 114.9, 113.9, 114.7) + Vela(114.8, 114.9, 112.0, 113.9)
        assertEquals(listOf(Bloqueo.CONTRADICCION), motor.decidir(v, minuto).bloqueos)
    }

    @Test fun `V04 y V15 anulan cualquier puntuacion`() {
        for ((e, b) in listOf(minuto.copy(vencimientoSeg = 30) to Bloqueo.VENCIMIENTO, minuto.copy(enNoticia = true) to Bloqueo.NOTICIA)) {
            val d = motor.decidir(buena, e)
            assertEquals(Accion.NO_OPERAR, d.accion); assertEquals(listOf(b), d.bloqueos); assertTrue(d.puntuacion!!.total >= 75)
        }
        for (s in listOf(60, 90, 180, 300, 600, 900)) assertEquals(Accion.SUBIR, motor.decidir(buena, minuto.copy(vencimientoSeg = s)).accion)
        // Con hora fija cuenta el tiempo real que falta.
        assertEquals(Accion.SUBIR, motor.decidir(buena, Entorno(60, 217, true)).accion)
        assertEquals(Accion.NO_OPERAR, motor.decidir(buena, Entorno(60, 40, true)).accion)
    }

    @Test fun `la zona profunda y el 38 exigen mas`() {
        // 71 %: con envolvente, pero sin rechazo.
        val sinRechazo = retroceso(110.9) + Vela(110.9, 112.9, 110.7, 112.7)
        assertEquals(listOf(Bloqueo.EXIGENCIA_PROFUNDA), motor.decidir(sinRechazo, minuto).bloqueos)
        val conRechazo = retroceso(110.9) + Vela(110.9, 112.4, 109.6, 112.3)
        assertFalse(Bloqueo.EXIGENCIA_PROFUNDA in motor.decidir(conRechazo, minuto).bloqueos)
        // 38 % con una sola secuencia de tendencia.
        val v = camino(110.0, 20 to 100.0, 10 to 110.0, 5 to 105.0, 20 to 125.0, 8 to 118.0) + Vela(118.0, 118.4, 117.3, 118.35)
        val d = motor.decidir(v, minuto)
        assertEquals("$d", ZonaFib.NIVEL_38, d.zona); assertEquals(listOf(Bloqueo.EXIGENCIA_38), d.bloqueos)
    }

    @Test fun `una puntuacion baja no da senal`() {
        val d = MotorDecision(ParametrosDecision(umbral = 101)).decidir(buena, minuto)
        assertEquals(Accion.NO_OPERAR, d.accion); assertEquals(listOf(Bloqueo.PUNTUACION), d.bloqueos)
        val r = motor.decidir(buena, minuto.copy(errorPrecio = 0.3)).puntuacion!!
        assertEquals(0, r.reconocimiento); assertTrue(r.penalizaciones.any { it.first == "Lectura poco precisa" })
    }

    @Test fun `penaliza el retroceso brusco y bloquea el CHoCH`() {
        val brusco = motor.decidir(retroceso(114.4, 2) + vuelta, minuto)
        val nombres = { d: Decision -> d.puntuacion?.penalizaciones?.map { it.first }.orEmpty() }
        assertTrue("$brusco", "Retroceso brusco o muy corto" in nombres(brusco))
        // Tras B, un máximo menor y la pérdida del mínimo intermedio: ya no hay tendencia que seguir.
        val v = retroceso(117.0, 8) + camino(117.0, 4 to 119.8, 6 to 114.4) + vuelta
        assertEquals(listOf(Bloqueo.LATERAL), motor.decidir(v, minuto).bloqueos)
    }

    private fun restas(v: List<Vela>) = motor.decidir(v, minuto).let { checkNotNull(it.puntuacion) { "${it.bloqueos}" } }.penalizaciones.map { it.first }

    @Test fun `cada resta aparece solo cuando toca`() {
        assertTrue("Retroceso brusco o muy corto" in restas(retroceso(115.0, 5) + Vela(115.0, 116.1, 113.9, 116.0))) // 6 velas, pero más rápido que el impulso.
        assertFalse("Retroceso brusco o muy corto" in restas(buena))
        // Un retroceso profundo de manual también la recibe: regla aprobada, por revisar con datos en la fase 11.
        assertEquals(listOf("Media y RSI en contra"), restas(buena))
        // Retroceso largo y profundo: media 21 bajando, cierre por debajo y RSI menor de 50.
        assertTrue("Media y RSI en contra" in restas(retroceso(111.0, 24) + Vela(111.0, 111.9, 110.1, 111.85)))
        // Impulso pequeño (5,4 con ATR 1,4): el extremo anterior queda a menos de 1 ATR.
        val corto = camino(100.0, 20 to 80.0, 10 to 90.0, 4 to 86.0, 5 to 91.0, 4 to 87.0, 5 to 92.0, 1 to 90.8)
        val d = motor.decidir(corto + Vela(90.8, 91.1, 90.0, 91.05), minuto)
        assertTrue("$d", d.puntuacion!!.penalizaciones.any { "Poco espacio" in it.first })
    }

    @Test fun `soporte exige dos reacciones en la zona`() {
        assertEquals(0, motor.decidir(buena, minuto).puntuacion!!.soporte)
        val v = camino(106.0, 12 to 98.0, 10 to 112.5, 5 to 101.0, 10 to 113.0, 5 to 105.0, 20 to 125.0, 14 to 114.4) + vuelta
        val d = motor.decidir(v, minuto)
        assertEquals("$d", 10, d.puntuacion!!.soporte); assertTrue("Soporte coincidente" in d.confirmaciones)
    }

    @Test fun `volatilidad fuera de lo normal no puntua`() {
        assertEquals(0, motor.decidir(camino(104.0, 90 to 106.0, mecha = 0.05) + buena, minuto).puntuacion!!.volatilidad)
    }

    @Test fun `con hora fija la senal no dura mas que la compra`() {
        val e = Entorno(300, 100, true)
        val g = GestorSenal(); g.nuevaVela(motor.decidir(buena, e), "x", "x", e, 0, buena.last().cierre)
        assertNotNull(g.revisar("x", null, 69_999)); assertNull(g.revisar("x", null, 70_000))
    }

    // --- Patrones, uno a uno ---

    private fun pat(vararg v: Vela) = patronesAlcistas(v.toList(), 1.0, 0.0)

    @Test fun `cada patron y su caso negativo`() {
        val x = Vela(12.0, 12.1, 10.9, 11.0) // bajista, cuerpo 1
        assertTrue(Patron.ENVOLVENTE in pat(x, Vela(11.0, 11.1, 9.9, 10.0), Vela(10.0, 11.3, 9.9, 11.2)))
        assertFalse(Patron.ENVOLVENTE in pat(x, Vela(11.0, 11.1, 9.9, 10.0), Vela(10.0, 11.0, 9.9, 10.9)))
        assertFalse("mismo color", Patron.ENVOLVENTE in pat(x, Vela(10.0, 11.1, 9.9, 11.0), Vela(9.9, 11.3, 9.9, 11.2)))
        assertTrue(Patron.PIN_BAR in pat(x, x, Vela(10.8, 11.05, 10.0, 11.0)))
        assertFalse("doji", Patron.PIN_BAR in pat(x, x, Vela(11.0, 11.05, 10.0, 11.02)))
        assertFalse("mecha corta", Patron.PIN_BAR in pat(x, x, Vela(10.6, 11.05, 10.0, 11.0)))
        assertTrue(Patron.ESTRELLA in pat(x, Vela(10.9, 11.1, 10.6, 11.0), Vela(11.0, 11.7, 10.9, 11.6)))
        assertFalse("no recupera la mitad", Patron.ESTRELLA in pat(x, Vela(10.9, 11.1, 10.6, 11.0), Vela(11.0, 11.5, 10.9, 11.4)))
        assertTrue(Patron.PENETRACION in pat(x, Vela(11.0, 11.1, 9.9, 10.0), Vela(9.9, 10.8, 9.8, 10.7)))
        assertFalse(Patron.PENETRACION in pat(x, Vela(11.0, 11.1, 9.9, 10.0), Vela(9.9, 10.5, 9.8, 10.45)))
        assertTrue(Patron.HARAMI in pat(x, Vela(11.0, 11.1, 9.9, 10.0), Vela(10.2, 10.7, 10.1, 10.6)))
        assertFalse("sale de la anterior", Patron.HARAMI in pat(x, Vela(11.0, 11.1, 9.9, 10.0), Vela(10.2, 10.7, 9.8, 10.6)))
        val s = listOf(Vela(10.0, 10.7, 9.9, 10.6), Vela(10.6, 11.3, 10.5, 11.2), Vela(11.2, 11.9, 11.1, 11.8))
        assertTrue(Patron.TRES_VELAS in patronesAlcistas(s, 1.0, 0.0))
        assertTrue("un doji no confirma", pat(x, x, Vela(11.0, 11.5, 10.5, 11.0)).isEmpty())
    }

    @Test fun `RSI y media calculados a mano`() {
        val v = listOf(10.0, 11.0, 10.0, 12.0).let { c -> c.mapIndexed { i, x -> val a = if (i == 0) x else c[i - 1]; Vela(a, maxOf(a, x), minOf(a, x), x) } }
        // Cambios +1, −1, +2. RSI(2): g = 0,5, p = 0,5; luego g = (0,5+2)/2 = 1,25, p = 0,25 → 83,33
        assertEquals(83.3333, rsi(v, 2)!!, 1e-3); assertEquals(11.0, media(v, 2)!!, 1e-9); assertEquals(10.5, media(v, 2, 1)!!, 1e-9)
    }

    // --- Vigencia ---

    private fun emitir(g: GestorSenal, t: Long = 0, v: List<Vela> = buena, contexto: String = "c60") = g.nuevaVela(motor.decidir(v, minuto), "EURUSD 1m", contexto, minuto, t, v.last().cierre)

    @Test fun `la senal caduca por vela, tiempo, precio o contexto`() {
        val precio = buena.last().cierre
        fun nueva() = GestorSenal().also { emitir(it); assertNotNull(it.vigente) }
        nueva().let { assertNotNull(it.revisar("c60", precio, 59_999)); assertNull(it.revisar("c60", precio, 60_000)); assertEquals(Fin.TIEMPO, it.ultimoFin) }
        nueva().let { val a = it.vigente!!.decision.fibonacci.atrActual!!
            assertNotNull(it.revisar("c60", precio + 0.24 * a, 1)); assertNull(it.revisar("c60", precio - 0.26 * a, 1)); assertEquals(Fin.PRECIO, it.ultimoFin) }
        nueva().let { assertNull(it.revisar("c300", precio, 1)); assertEquals(Fin.CONTEXTO, it.ultimoFin); assertNull("no revive", it.revisar("c60", precio, 2)) }
        nueva().let { assertNotNull("no leer no prueba un cambio", it.revisar(null, null, 1)) }
        nueva().let { emitir(it, 1, retroceso(114.4)); assertNull(it.vigente); assertEquals(Fin.VELA, it.ultimoFin) }
    }

    @Test fun `caduca al cierre de la vela aunque se detecte tarde`() {
        val g = GestorSenal(); emitir(g, 600_000 + 45_000) // A las 10:45, vela de 1 minuto.
        assertEquals(660_000L, g.vigente!!.caducaMs)
    }

    @Test fun `una sola senal por impulso`() {
        val g = GestorSenal()
        assertEquals(Accion.SUBIR, emitir(g).accion)
        val r = emitir(g, 60_000)
        assertEquals(Accion.NO_OPERAR, r.accion); assertEquals(listOf(Bloqueo.IMPULSO_USADO), r.bloqueos); assertNull(g.vigente)
        assertEquals("otro activo", Accion.SUBIR, g.nuevaVela(motor.decidir(buena, minuto), "GBPUSD 1m", "x", minuto, 0, buena.last().cierre).accion)
    }

    // --- Muchos mercados ---

    @Test fun `simetria, escala y ninguna senal con bloqueo`() {
        var senales = 0
        for (s in 1..1500) {
            val v = aleatoria(120, s)
            val a = motor.decidir(v, minuto); val b = motor.decidir(reflejar(v), minuto)
            assertEquals("semilla $s", a.puntuacion, b.puntuacion); assertEquals("semilla $s", a.bloqueos, b.bloqueos)
            assertEquals(a.accion == Accion.SUBIR, b.accion == Accion.BAJAR)
            if (a.accion != Accion.NO_OPERAR) {
                senales++
                assertTrue(a.bloqueos.isEmpty() && a.puntuacion!!.total >= 75 && (a.estrategia != Estrategia.FIBONACCI || a.zona!!.admiteConfirmacion))
                assertEquals(a.estrategia, b.estrategia)
                if (a.estrategia == Estrategia.FIBONACCI) assertEquals(a.accion == Accion.SUBIR, a.fibonacci.impulso!!.direccion == Direccion.ALCISTA)
            } else assertTrue("NO OPERAR siempre explica el motivo", a.bloqueos.isNotEmpty())
        }
        assertTrue("$senales", senales > 0)
    }

    /**
     * Control de honestidad: en un paseo aleatorio nadie puede acertar más del 50 %.
     * Si el motor lo hiciera, estaría usando información futura.
     */
    @Test fun `en mercado aleatorio acierta la mitad`() {
        val horizontes = listOf(1, 3, 5, 10, 15)
        // Por mercado: señales y aciertos en cada horizonte.
        val r = IntStream.range(0, 1200).parallel().mapToObj { s ->
            val z = java.util.SplittableRandom(s * 7919L + 4242); var p = 1000.0
            val v = List(620) { val a = p; var mx = p; var mn = p; repeat(30) { p += z.nextGaussian() * 0.1; mx = maxOf(mx, p); mn = minOf(mn, p) }; Vela(a, mx, mn, p) }
            val g = GestorSenal(); val n = IntArray(8); val porEstrategia = IntArray(9)
            for (t in 60..600) {
                val d = g.nuevaVela(motor.decidir(v.subList(maxOf(0, t - 120), t), minuto), "x", "x", minuto, t * 60_000L, v[t - 1].cierre)
                if (d.accion == Accion.NO_OPERAR) continue
                n[0]++; val x = d.puntuacion!!.penalizaciones; if (x.isEmpty()) n[6]++; if (x.any { "Media" in it.first }) n[7]++
                val k0 = d.estrategia.ordinal * 3; porEstrategia[k0]++; for ((j, h) in listOf(1, 5).withIndex()) if ((v[t - 1 + h].cierre > v[t - 1].cierre) == (d.accion == Accion.SUBIR)) porEstrategia[k0 + 1 + j]++
                horizontes.forEachIndexed { k, h -> if ((v[t - 1 + h].cierre > v[t - 1].cierre) == (d.accion == Accion.SUBIR)) n[k + 1]++ }
            }
            n + porEstrategia
        }.toList()
        val n = r.sumOf { it[0] }
        println("Aleatorio: ${1200 * 541} velas, $n señales (1 cada ${1200 * 541 / maxOf(n, 1)}); acierto " +
            horizontes.indices.joinToString { k -> "${horizontes[k]} velas: %.1f %%".format(100.0 * r.sumOf { it[k + 1] } / n) })
        println("Aleatorio: señales sin restas ${r.sumOf { it[6] }}, con media y RSI en contra ${r.sumOf { it[7] }}")
        for (x in Estrategia.entries) { val k = 8 + x.ordinal * 3; val m = r.sumOf { it[k] }
            println("Aleatorio ${x.name}: $m señales; acierto 1 vela %.1f %%, 5 velas %.1f %%".format(100.0 * r.sumOf { it[k + 1] } / m, 100.0 * r.sumOf { it[k + 2] } / m))
            assertTrue("$x $m", m > 100)
            for (j in 1..2) assertEquals("$x", 0.5, r.sumOf { it[k + j] }.toDouble() / m, 4.0 * 0.5 / sqrt(m.toDouble()))
        }
        assertTrue(r.sumOf { it[6] } > 0)
        assertTrue("$n", n > 300)
        for (k in horizontes.indices) assertEquals(0.5, r.sumOf { it[k + 1] }.toDouble() / n, 4.0 * 0.5 / sqrt(n.toDouble()))
    }
}
