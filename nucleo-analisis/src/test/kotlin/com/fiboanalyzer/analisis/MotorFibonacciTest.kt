package com.fiboanalyzer.analisis

import org.junit.Assert.*
import org.junit.Test

class MotorFibonacciTest {
    private val motor = MotorFibonacci()

    /** Tendencia alcista 100→110→105→125 y retroceso hasta `fin`. A = 104,8; B = 125,2 (con mechas). */
    private fun alcista(fin: Double, velas: Int = 10) =
        camino(104.0, 20 to 100.0, 10 to 110.0, 5 to 105.0, 20 to 125.0, velas to fin)

    @Test fun `ATR de Wilder calculado a mano`() {
        val v = listOf(Vela(10.0, 12.0, 9.0, 11.0), Vela(11.0, 13.0, 10.0, 12.0), Vela(12.0, 18.0, 12.0, 17.0))
        // RV: 3, 3, 6. ATR(2): null, 3, (3*1+6)/2 = 4,5
        assertEquals(listOf(null, 3.0, 4.5), atr(v, 2))
    }

    @Test fun `ATR incluye el hueco entre velas`() {
        val v = listOf(Vela(10.0, 11.0, 9.0, 10.0), Vela(15.0, 16.0, 15.0, 16.0))
        assertEquals(6.0, atr(v, 1)[1]!!, 1e-9)
    }

    @Test fun `niveles exactos en alcista y bajista`() {
        val a = Impulso(Direccion.ALCISTA, 0, 1, 100.0, 200.0, 1.0, 1.0)
        assertEquals(listOf(176.4, 161.8, 150.0, 138.2, 121.4, 100.0).toString(),
            NIVELES_RETROCESO.map { Math.round(a.retroceso(it) * 10) / 10.0 }.toString())
        assertEquals(227.2, a.extension(1.272), 1e-9); assertEquals(261.8, a.extension(1.618), 1e-9)
        val b = Impulso(Direccion.BAJISTA, 0, 1, 200.0, 100.0, 1.0, 1.0)
        assertEquals(161.8, b.retroceso(0.618), 1e-9); assertEquals(72.8, b.extension(1.272), 1e-9)
        assertEquals(0.5, b.profundidad(150.0), 1e-9)
    }

    @Test fun `limites de cada zona`() {
        val z = { d: Double -> MotorFibonacci.clasificarZona(d, 0.01) }
        assertEquals(ZonaFib.SIN_RETROCESO, z(-0.1)); assertEquals(ZonaFib.SIN_RETROCESO, z(0.2))
        assertEquals(ZonaFib.SOLO_INFORMATIVA, z(0.236)); assertEquals(ZonaFib.INTERMEDIA, z(0.30))
        assertEquals(ZonaFib.NIVEL_38, z(0.382)); assertEquals(ZonaFib.INTERMEDIA, z(0.45))
        assertEquals(ZonaFib.PRINCIPAL, z(0.495)); assertEquals(ZonaFib.PRINCIPAL, z(0.618))
        assertEquals(ZonaFib.PROFUNDA, z(0.70)); assertEquals(ZonaFib.LIMITE, z(0.80))
        assertEquals(ZonaFib.LIMITE, z(1.0)); assertEquals(ZonaFib.INVALIDADA, z(1.0001))
    }

    @Test fun `impulso alcista con retroceso en zona principal`() {
        val r = motor.analizar(alcista(114.4))
        assertEquals(Direccion.ALCISTA, r.impulso?.direccion)
        assertEquals(104.8, r.impulso!!.precioA, 1e-9); assertEquals(125.2, r.impulso!!.precioB, 1e-9)
        assertEquals((125.2 - 114.4) / 20.4, r.profundidadCierre!!, 1e-9)
        assertEquals(ZonaFib.PRINCIPAL, r.zona); assertTrue(r.zonaUtilizable)
    }

    @Test fun `caso bajista simetrico con precios reales`() {
        val r = motor.analizar(reflejar(alcista(114.4)))
        assertEquals(Direccion.BAJISTA, r.impulso?.direccion)
        assertEquals(95.2, r.impulso!!.precioA, 1e-9); assertEquals(74.8, r.impulso!!.precioB, 1e-9)
        assertEquals(ZonaFib.PRINCIPAL, r.zona)
    }

    @Test fun `V07 con 49 velas y no con 50`() {
        assertEquals(listOf(Bloqueo.POCAS_VELAS), motor.analizar(alcista(114.4).takeLast(49)).bloqueos)
        assertFalse(Bloqueo.POCAS_VELAS in motor.analizar(alcista(114.4).takeLast(50)).bloqueos)
        assertEquals(listOf(Bloqueo.POCAS_VELAS), motor.analizar(emptyList()).bloqueos)
    }

    @Test fun `V08 cuando el tramo no rompe con cierre`() {
        // Cierra en 109,9: supera el máximo previo (110,2) solo con la mecha.
        val v = camino(104.0, 20 to 100.0, 10 to 110.0, 5 to 105.0, 20 to 109.9).toMutableList()
        v[v.lastIndex] = v.last().copy(maximo = 111.0)
        v += camino(109.9, 5 to 107.5)
        assertEquals(listOf(Bloqueo.SIN_IMPULSO), motor.analizar(v).bloqueos)
    }

    @Test fun `V08 si el precio ya supero el fin del impulso`() {
        val v = alcista(116.0) + camino(116.0, 14 to 127.0)
        val r = motor.analizar(v)
        assertTrue(r.bloqueos.toString(), Bloqueo.SIN_IMPULSO in r.bloqueos); assertNull(r.impulso)
    }

    @Test fun `V09 al perder el origen aunque luego recupere`() {
        val r = motor.analizar(alcista(104.0, 20) + camino(104.0, 1 to 105.5))
        assertTrue(r.bloqueos.toString(), Bloqueo.MAS_ALLA_100 in r.bloqueos || Bloqueo.LATERAL in r.bloqueos)
        assertFalse(r.zonaUtilizable)
        assertEquals(listOf(Bloqueo.MAS_ALLA_100), motor.analizar(alcista(104.0, 20)).bloqueos)
    }

    @Test fun `V09 basta con que una mecha pase el origen`() {
        val v = alcista(107.0, 15).toMutableList()
        v[v.lastIndex] = v.last().copy(minimo = 104.7) // A = 104,8 y el cierre sigue por encima.
        assertTrue(Bloqueo.MAS_ALLA_100 in motor.analizar(v).bloqueos)
    }

    @Test fun `una oscilacion menor de 1 ATR no crea pivotes`() {
        val v = camino(100.0, 20 to 120.0).toMutableList() // ATR = 1,4
        v += Vela(120.0, 120.1, 119.5, 119.6); v += Vela(119.6, 120.0, 119.4, 119.9)
        v += camino(119.9, 5 to 125.0)
        val p = buscarPivotes(v, atr(v), 1.0)
        assertTrue(p.toString(), p.none { it.indice in 19..22 && !it.esMaximo })
        assertTrue("con umbral cero sí aparecería", buscarPivotes(v, atr(v), 0.0).any { it.indice == 21 })
    }

    @Test fun `V08 si el impulso mide menos de 3 ATR`() {
        val v = alcista(114.4)
        val r = MotorFibonacci(ParametrosFibonacci(impulsoMinimoAtr = 30.0)).analizar(v)
        assertEquals(listOf(Bloqueo.SIN_IMPULSO), r.bloqueos)
    }

    @Test fun `V10 en mercado lateral`() {
        val v = camino(100.0, *Array(8) { 8 to if (it % 2 == 0) 105.0 else 100.0 })
        assertEquals(listOf(Bloqueo.LATERAL), motor.analizar(v).bloqueos)
        assertEquals(listOf(Bloqueo.LATERAL), motor.analizar(List(60) { Vela(1.0, 1.0, 1.0, 1.0) }).bloqueos)
    }

    @Test fun `V12 si el cierre ya se alejo de la zona`() {
        val r = motor.analizar(alcista(114.0) + camino(114.0, 4 to 119.5))
        assertEquals(listOf(Bloqueo.TARDIO), r.bloqueos)
    }

    @Test fun `V13 con ultima vela anomala`() {
        val v = alcista(117.0)
        val u = Vela(117.0, 117.1, 112.5, 114.5)
        assertTrue(Bloqueo.VELA_ANOMALA in motor.analizar(v + u).bloqueos)
    }

    @Test fun `sin senal nueva entre 78 y 100`() {
        val r = motor.analizar(alcista(107.0, 15))
        assertEquals(ZonaFib.LIMITE, r.zona); assertEquals(listOf(Bloqueo.FUERA_DE_ZONA), r.bloqueos)
    }

    @Test fun `simetria y escala en 400 mercados aleatorios`() {
        var conImpulso = 0
        for (s in 1..400) {
            val v = aleatoria(120, s)
            val a = motor.analizar(v)
            val b = motor.analizar(reflejar(v))
            val c = motor.analizar(v.map { Vela(it.apertura * 8 + 16, it.maximo * 8 + 16, it.minimo * 8 + 16, it.cierre * 8 + 16) })
            assertEquals("semilla $s", a.bloqueos, b.bloqueos); assertEquals(a.zona, b.zona)
            assertEquals("semilla $s", a.bloqueos, c.bloqueos); assertEquals(a.zona, c.zona)
            a.impulso?.let {
                conImpulso++
                assertNotEquals(it.direccion, b.impulso!!.direccion)
                assertTrue(it.tamano >= 3 * it.atrAlConfirmar && it.velasAFavor >= 0.6)
            }
        }
        assertTrue("casos con impulso: $conImpulso", conImpulso > 50)
    }

    @Test fun `el trazado queda fijo y no usa velas futuras`() {
        for (s in 1..150) {
            val v = aleatoria(160, s)
            var previo: Impulso? = null
            for (n in 50..160) {
                val i = motor.analizar(v.take(n)).impulso
                // B debe estar confirmado por una vela ya conocida.
                i?.let { assertTrue(it.fin <= n - 2) }
                // Con los mismos extremos, nada del trazado puede haber cambiado.
                if (i != null && previo != null && i.inicio == previo.inicio && i.fin == previo.fin) assertEquals(previo, i)
                previo = i ?: previo
            }
        }
    }
}
