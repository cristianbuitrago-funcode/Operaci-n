package com.fiboanalyzer.analisis

import org.junit.Assert.*
import org.junit.Test

class EstrategiasTest {
    private val motor = MotorDecision()
    private val minuto = Entorno(60, 60)

    /** Tendencia escalonada; el último retroceso es corto para Fibonacci, pero llega a la media de 9. */
    private fun subida(fin: Double = 118.0) = camino(100.0, 15 to 106.0, 6 to 103.0, 15 to 112.0, 6 to 109.0, 24 to 121.0, 4 to fin, mecha = 0.4)
    private fun apoyo(q: Double) = Vela(q, q + 1.5, q - 1.2, q + 1.4)
    private val conMedias = subida() + apoyo(118.0)
    /** Rango 99,6–106,4; la última llegada al suelo es lenta y la vela final sale y vuelve a entrar. */
    private val alSuelo = camino(103.0, 6 to 106.0, 8 to 100.0, 8 to 106.0, 8 to 100.0, 8 to 105.8, 8 to 101.5, 12 to 100.2, mecha = 0.4)
    private val conRango = alSuelo + Vela(100.2, 101.3, 99.2, 101.2)

    private fun comprobar(v: List<Vela>, x: Estrategia, puntos: Int, texto: String, textoBaja: String) {
        val d = motor.decidir(v, minuto); val r = motor.decidir(reflejar(v), minuto)
        assertEquals("$d", Accion.SUBIR, d.accion); assertEquals(Accion.BAJAR, r.accion)
        assertEquals(x, d.estrategia); assertEquals(x, r.estrategia); assertEquals(puntos, d.puntuacion!!.total); assertEquals(d.puntuacion, r.puntuacion)
        assertTrue("$d", texto in d.confirmaciones); assertTrue("$r", textoBaja in r.confirmaciones)
        // Solo Fibonacci: la misma imagen sigue siendo NO OPERAR.
        assertEquals(Accion.NO_OPERAR, MotorDecision(ParametrosDecision(estrategias = setOf(Estrategia.FIBONACCI))).decidir(v, minuto).accion)
        // Los bloqueos generales también mandan aquí.
        for ((e, b) in listOf(minuto.copy(enNoticia = true) to Bloqueo.NOTICIA, minuto.copy(vencimientoSeg = 45) to Bloqueo.VENCIMIENTO))
            motor.decidir(v, e).let { assertEquals(Accion.NO_OPERAR, it.accion); assertTrue(b in it.bloqueos) }
        assertEquals("sin vela de confirmación", Accion.NO_OPERAR, motor.decidir(v.dropLast(1), minuto).accion)
    }

    @Test fun `medias da senal en tendencia`() = comprobar(conMedias, Estrategia.MEDIAS, 84, "Apoyo en las medias", "Apoyo en las medias")

    @Test fun `rango da senal en el extremo`() = comprobar(conRango, Estrategia.RANGO, 79, "Suelo del rango", "Techo del rango")

    private fun motivo(v: List<Vela>, x: Estrategia) = motor.decidir(v, minuto).let { assertEquals("$it", Accion.NO_OPERAR, it.accion); it.revisadas[x] }

    @Test fun `cada motivo de descarte`() {
        assertEquals("el precio está lejos de las medias", motivo(subida(120.0) + apoyo(120.0), Estrategia.MEDIAS))
        assertEquals("el cierre no recupera la media de 9", motivo(subida(117.0) + apoyo(117.0), Estrategia.MEDIAS))
        assertEquals("falta una vela de confirmación", motivo(alSuelo, Estrategia.RANGO))
        assertEquals("el centro del rango se descarta", "el precio no está en un extremo", motivo(alSuelo + camino(100.2, 4 to 103.0), Estrategia.RANGO))
        assertEquals("llega con demasiada fuerza", motivo(alSuelo.dropLast(12) + camino(101.5, 4 to 100.2, mecha = 0.4) + Vela(100.2, 101.3, 99.2, 101.2), Estrategia.RANGO))
    }

    @Test fun `no sustituyen a un rechazo de Fibonacci`() {
        // 48 % de retroceso con puntos insuficientes: Fibonacci encontró su zona y decide él.
        val d = motor.decidir(subida(115.0) + apoyo(115.0), minuto)
        assertEquals(listOf(Bloqueo.PUNTUACION), d.bloqueos); assertTrue(d.revisadas.isEmpty())
    }

    @Test fun `media exponencial a mano`() {
        val v = listOf(1.0, 2.0, 3.0, 6.0).map { Vela(it, it, it, it) }
        assertEquals(listOf(null, null, 2.0, 4.0), ema(v, 3)) // (1+2+3)/3 = 2; 2 + (6 − 2) · 2/4 = 4
    }

    @Test fun `no repite la direccion durante diez velas`() {
        val g = GestorSenal()
        fun emitir(v: List<Vela>, minutoN: Int, clave: String = "EURUSD") = g.nuevaVela(motor.decidir(v, minuto), clave, "c", minuto, minutoN * 60_000L, v.last().cierre)
        assertEquals(Accion.SUBIR, emitir(conMedias, 0).accion); assertNotNull(g.vigente)
        emitir(conMedias, 9).let { assertEquals(listOf(Bloqueo.SENAL_RECIENTE), it.bloqueos); assertEquals(Accion.NO_OPERAR, it.accion); assertNull(g.vigente) }
        assertEquals("otro activo", Accion.SUBIR, emitir(conMedias, 9, "GBPUSD").accion)
        assertEquals("otra dirección", Accion.BAJAR, emitir(reflejar(conRango), 9).accion)
        assertEquals(Accion.SUBIR, emitir(conMedias, 10).accion)
    }
}
