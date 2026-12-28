package com.fiboanalyzer.app

import com.fiboanalyzer.analisis.Accion
import com.fiboanalyzer.analisis.AnalisisFibonacci
import com.fiboanalyzer.analisis.Decision
import com.fiboanalyzer.analisis.Fin
import com.fiboanalyzer.analisis.Puntuacion
import com.fiboanalyzer.analisis.Senal
import com.fiboanalyzer.vision.LecturaGrafico
import com.fiboanalyzer.vision.Origen
import com.fiboanalyzer.vision.Rechazo
import com.fiboanalyzer.vision.Vencimiento
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

/** Lo que se ve en el semáforo. SUBIR y BAJAR solo pueden aparecer con una señal vigente y una lectura válida. */
class DictamenTest {
    private fun estado(accion: Accion = Accion.SUBIR, quedaMs: Long = 60_000, fase: Fase = Fase.VIGILANDO, rechazos: List<Rechazo> = emptyList()): EstadoApp {
        val d = Decision(accion, AnalisisFibonacci(62, emptyList()), emptyList(), Puntuacion(25, 20, 9, 15, 0, 0, 5, 5, emptyList()))
        val ahora = System.currentTimeMillis()
        return EstadoApp(fase, "x", LecturaGrafico(rechazos, vencimiento = Vencimiento("5:00", 300, Origen.PANTALLA)), d, Senal(1, accion, d, "c", 1.0, ahora, ahora + quedaMs))
    }

    @After fun limpiar() { Tablero.noticiaMs.value = null }

    @Test fun `senal vigente con sus avisos`() {
        assertEquals("SUBIR (CALL)", Dictamen.titulo(estado())); assertEquals("BAJAR (PUT)", Dictamen.titulo(estado(Accion.BAJAR)))
        val m = Dictamen.motivo(estado())
        for (x in listOf("Fibonacci", "79/100", "SIN VALIDAR", "no probabilidad de ganar", "Vence en 5:00", "válida hasta")) assertTrue(m, x in m)
    }

    @Test fun `se apaga sola al cumplirse la hora, sin imagenes nuevas`() {
        val e = estado(quedaMs = 300)
        assertEquals("SUBIR (CALL)", Dictamen.titulo(e))
        Thread.sleep(350)
        assertEquals("NO OPERAR", Dictamen.titulo(e)); assertEquals(Fin.TIEMPO.texto, Dictamen.motivo(e))
    }

    @Test fun `NO OPERAR ante cualquier duda`() {
        assertEquals("NO OPERAR", Dictamen.titulo(estado(rechazos = listOf(Rechazo.SIN_ACTIVO))))
        for (f in Fase.entries - Fase.VIGILANDO) assertEquals("NO OPERAR", Dictamen.titulo(estado(fase = f)))
        assertEquals("NO OPERAR", Dictamen.titulo(estado().copy(senal = null))); assertEquals("NO OPERAR", Dictamen.titulo(EstadoApp()))
    }

    @Test fun `en duda oculta la senal sin decir que caduco`() {
        assertEquals("NO OPERAR", Dictamen.titulo(estado(fase = Fase.DUDA))); assertEquals(Fase.DUDA.texto, Dictamen.motivo(estado(fase = Fase.DUDA)))
    }

    @Test fun `la noticia marcada apaga la senal 30 minutos antes y despues`() {
        for ((min, titulo) in listOf(29 to "NO OPERAR", -29 to "NO OPERAR", 31 to "SUBIR (CALL)", -31 to "SUBIR (CALL)")) {
            Tablero.noticiaMs.value = System.currentTimeMillis() + min * 60_000L
            assertEquals("$min", titulo, Dictamen.titulo(estado()))
        }
    }
}
