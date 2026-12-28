package com.fiboanalyzer.vision

import com.fiboanalyzer.analisis.Accion
import com.fiboanalyzer.analisis.Entorno
import com.fiboanalyzer.analisis.MotorDecision
import com.fiboanalyzer.analisis.MotorFibonacci
import com.fiboanalyzer.analisis.Vela
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

/** Fases 4 y 5 unidas: el análisis hecho desde la imagen debe coincidir con el hecho desde los datos exactos. */
class DeImagenAFibonacciTest {
    private fun mercado(semilla: Int, tendencia: Boolean = false): List<Vela> {
        val r = Random(semilla)
        val fin = if (tendencia) r.nextDouble(109.0, 118.0) else r.nextDouble(105.0, 122.0)
        val puntos = if (tendencia) listOf(8 to 97.5, 8 to 104.0, 4 to 101.0, 8 to 110.0, 5 to 105.0, 15 to 125.0, 13 to fin)
            else listOf(18 to 100.0, 9 to 110.0, 5 to 105.0, 18 to 125.0, 8 to fin)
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

    /** Retroceso con vela de confirmación variada (unas válidas y otras no) y una vela en curso detrás. */
    private fun conConfirmacion(semilla: Int): List<Vela> {
        val r = Random(semilla + 5000)
        val base = mercado(semilla * 2, tendencia = true) // Los pares son alcistas.
        val p = base.last().cierre
        val c = p + r.nextDouble(0.3, 2.0)
        val conf = Vela(p, maxOf(p, c) + r.nextDouble(0.05, 0.6), minOf(p, c) - r.nextDouble(0.3, 2.0), c)
        val v = base + conf + Vela(c, c + 0.4, c - 0.3, c + 0.2)
        return if (semilla % 2 == 0) v else v.map { Vela(230 - it.apertura, 230 - it.minimo, 230 - it.maximo, 230 - it.cierre) }
    }

    @Test fun `800 graficos - misma decision desde la imagen`() {
        val motor = MotorDecision()
        var n = 0; var senales = 0; var iguales = 0; var inventadas = 0; var perdidas = 0; var opuestas = 0
        for (s in 1..800) {
            val e = Escena(conConfirmacion(s), paso = 14, cuerpo = 9).dibujar()
            val l = LectorGrafico.leer(e.imagen, e.textos(), 36_000)
            if (!l.valida || l.cerradas.size != e.velas.size - 1) continue
            n++
            val real = motor.decidir(e.velas.dropLast(1), Entorno(60, 300)).accion
            val leida = motor.decidir(l.cerradas, Entorno(60, 300, errorPrecio = l.precisionPrecio)).accion
            if (real != Accion.NO_OPERAR) senales++
            when {
                real == leida -> iguales++
                leida == Accion.NO_OPERAR -> perdidas++
                real == Accion.NO_OPERAR -> inventadas++
                else -> opuestas++
            }
        }
        println("Imagen→Decisión: $n comparados, $senales con señal; iguales $iguales, no emitidas $perdidas, de más $inventadas, opuestas $opuestas")
        assertTrue(n > 400 && senales > 60); assertEquals(0, opuestas)
        assertTrue("$perdidas $inventadas", perdidas + inventadas <= n * 5 / 100)
    }

    @Test fun `medias y rango - misma decision desde la imagen`() {
        val motor = MotorDecision(); val e0 = Entorno(60, 60)
        for (x in listOf(com.fiboanalyzer.analisis.Estrategia.MEDIAS, com.fiboanalyzer.analisis.Estrategia.RANGO)) {
            var n = 0; var iguales = 0; var perdidas = 0; var opuestas = 0
            for (s in 1..60_000) {
                if (n >= 60) break
                val z = java.util.SplittableRandom(s * 7919L); var p = 100.0
                val v = List(66) { val a = p; var mx = p; var mn = p; repeat(30) { p += z.nextGaussian() * 0.1; mx = maxOf(mx, p); mn = minOf(mn, p) }; Vela(a, mx, mn, p) }
                val real = motor.decidir(v.dropLast(1), e0)
                if (real.accion == Accion.NO_OPERAR || real.estrategia != x) continue
                val e = Escena(v, paso = 14, cuerpo = 9).dibujar()
                val l = LectorGrafico.leer(e.imagen, e.textos(), 36_000)
                if (!l.valida || l.cerradas.size != v.size - 1) continue
                n++
                val leida = motor.decidir(l.cerradas, e0.copy(errorPrecio = l.precisionPrecio)).accion
                when (leida) { real.accion -> iguales++; Accion.NO_OPERAR -> perdidas++; else -> opuestas++ }
            }
            println("Imagen→Decisión ${x.name}: $n con señal; iguales $iguales, no emitidas $perdidas, opuestas $opuestas")
            assertTrue("$n", n >= 40); assertEquals(0, opuestas); assertTrue("$perdidas de $n", perdidas * 4 <= n)
        }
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
