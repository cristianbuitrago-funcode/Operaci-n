package com.fiboanalyzer.captura

import com.fiboanalyzer.captura.PrimerPlano.Estado.*
import com.fiboanalyzer.captura.TipoEvento.*
import org.junit.Assert.assertEquals
import org.junit.Test

class PrimerPlanoTest {
    private fun p(vararg e: EventoUso) = PrimerPlano(600, 45_000).apply { e.forEach(::evento) }
    private fun iq(ms: Long, t: TipoEvento, a: String = "Main") = EventoUso(ms, true, a, t)
    private fun otra(ms: Long, t: TipoEvento) = EventoUso(ms, false, "", t)

    @Test fun `espera al inicio y caduca`() {
        assertEquals(ESPERANDO, p().estado(1_000, 0)); assertEquals(FUERA, p().estado(46_000, 0))
    }
    @Test fun `delante al activarse`() = assertEquals(DELANTE, p(otra(1, ACTIVA), otra(5, INACTIVA), iq(9, ACTIVA)).estado(10, 0))
    @Test fun `otra app delante detiene aunque falte el aviso de pausa`() =
        assertEquals(FUERA, p(iq(10, ACTIVA), otra(1_000, ACTIVA)).estado(1_600, 0))
    @Test fun `pausa sin otra app detiene`() = assertEquals(FUERA, p(iq(10, ACTIVA), iq(1_000, INACTIVA)).estado(1_600, 0))
    @Test fun `durante la duda no se analiza`() = assertEquals(ESPERANDO, p(iq(10, ACTIVA), iq(1_000, INACTIVA)).estado(1_200, 0))
    @Test fun `cambiar de pantalla dentro de la app no detiene`() =
        assertEquals(DELANTE, p(iq(10, ACTIVA, "A"), iq(1_000, INACTIVA, "A"), iq(1_100, ACTIVA, "B"), iq(1_300, INACTIVA, "A")).estado(9_000, 0))
    @Test fun `pantalla apagada detiene`() = assertEquals(FUERA, p(iq(10, ACTIVA), otra(1_000, PANTALLA_APAGADA)).estado(1_700, 0))
}
