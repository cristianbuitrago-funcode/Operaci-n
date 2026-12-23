package com.fiboanalyzer.vision

import com.fiboanalyzer.analisis.MotorFibonacci
import com.fiboanalyzer.analisis.Vela
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

/** Fases 4 y 5 unidas: el análisis hecho desde la imagen debe coincidir con el hecho desde los datos exactos. */
class DeImagenAFibonacciTest {
    private fun mercado(semilla: Int): List<Vela> {
        val r = Random(semilla)
        val fin = r.nextDouble(105.0, 122.0)
        val puntos = listOf(18 to 100.0, 9 to 110.0, 5 to 105.0, 18 to 125.0, 8 to fin)
        var p = 104.0
        val v = puntos.flatMap { (n, d) ->
            val paso = (d - p) / n
            List(n) {
                val c = p + paso + r.nextDouble(-0.15, 0.15)
                Vela(p, maxOf(p, c) + r.nextDouble(0.05, 0.3), minOf(p, c) - r.nextDouble(0.05, 0.3), c).also { p = c }
            }
        }
        return if (semilla % 2 == 0) v else v.map { Vela(230 - it.apertura, 230 - it.minimo, 230 - it.maximo, 230 - it.cierre) }
    }

    @Test fun `200 graficos - mismo impulso y zona desde la imagen`() {
        val motor = MotorFibonacci()
        var comparados = 0; var conImpulso = 0; var zonaDistinta = 0; var bloqueoDistinto = 0; var impulsoDistinto = 0; var peor = 0.0
        for (s in 1..200) {
            val e = Escena(mercado(s), paso = 15, cuerpo = 9).dibujar()
            val l = LectorGrafico.leer(e.imagen, e.textos(), 36_000)
            if (!l.valida || l.cerradas.size != e.velas.size - 1) continue
            comparados++
            val real = motor.analizar(e.velas.dropLast(1)); val leido = motor.analizar(l.cerradas)
            val a = real.impulso; val b = leido.impulso
            // Se compara por precio: si dos velas vecinas tienen el mismo extremo, puede elegirse una u otra.
            val px = 2 * e.porPixel
            val igual = if (a == null || b == null) a == b else
                a.direccion == b.direccion && abs(a.precioA - b.precioA) <= px && abs(a.precioB - b.precioB) <= px
            if (!igual) { impulsoDistinto++; continue }
            if (real.bloqueos != leido.bloqueos) bloqueoDistinto++
            if (a == null) continue
            conImpulso++
            peor = maxOf(peor, abs(real.profundidadCierre!! - leido.profundidadCierre!!))
            if (real.zona != leido.zona) zonaDistinta++
        }
        println("Imagen→Fibonacci: $comparados comparados, $conImpulso con impulso, impulso distinto: $impulsoDistinto, zona distinta: $zonaDistinta, bloqueos distintos: $bloqueoDistinto, peor diferencia de retroceso: ${"%.2f".format(peor * 100)} puntos")
        assertTrue(comparados > 150 && conImpulso > 100)
        // La zona solo puede cambiar cuando el precio está justo en un límite.
        assertTrue(peor < 0.01); assertTrue("$impulsoDistinto", impulsoDistinto <= 2); assertTrue("$bloqueoDistinto", bloqueoDistinto <= 6); assertTrue("$zonaDistinta", zonaDistinta <= 6)
    }
}
