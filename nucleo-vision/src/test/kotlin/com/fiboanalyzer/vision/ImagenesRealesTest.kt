package com.fiboanalyzer.vision

import org.junit.Assume.assumeTrue
import org.junit.Test
import java.awt.Color
import java.io.File
import javax.imageio.ImageIO

/**
 * Revisión con imágenes reales guardadas FUERA del repositorio (variable FIBO_IMAGENES).
 * Dibuja la lectura sobre cada imagen en build/lecturas para revisarla a simple vista.
 */
class ImagenesRealesTest {
    @Test fun `dibujar lectura sobre imagenes reales`() {
        val dir = System.getenv("FIBO_IMAGENES")?.let(::File)
        assumeTrue("Sin FIBO_IMAGENES", dir?.isDirectory == true)
        val salida = File("build/lecturas").apply { mkdirs() }
        dir!!.listFiles()!!.filter { it.extension == "png" }.sorted().forEach { f ->
            val b = ImageIO.read(f)
            val img = Imagen(b.width, b.height, b.getRGB(0, 0, b.width, b.height, null, 0, b.width))
            val t = System.nanoTime()
            val r = DetectorVelas.detectar(img)
            val ms = (System.nanoTime() - t) / 1_000_000
            // Gráfico de la guía de IQ Option anotado a mano: 24 velas, una de ellas sin cuerpo.
            if (f.name == "r06.png") org.junit.Assert.assertEquals("BBBBBBS=BBBBBSSSSSSBSSBS", r!!.velas.joinToString("") { when (it.sube) { true -> "S"; false -> "B"; null -> "=" } })
            println("${f.name}: ${r?.velas?.size ?: "sin lectura"} velas, paso=${r?.paso}, ancho=${r?.anchoCuerpo}, hueco=${r?.huecoDescartado}, $ms ms " +
                (r?.velas?.joinToString("") { when (it.sube) { true -> "S"; false -> "B"; null -> "=" } } ?: ""))
            val g = java.awt.image.BufferedImage(b.width, b.height, 1).also { it.graphics.drawImage(b, 0, 0, null) }
            val d = g.createGraphics()
            r?.velas?.forEach { v ->
                d.color = when (v.sube) { true -> Color.CYAN; false -> Color.YELLOW; null -> Color.MAGENTA }
                val a = r.anchoCuerpo
                d.drawRect((v.x - a / 2).toInt() - 2, v.cuerpoSup, a + 3, v.cuerpoInf - v.cuerpoSup)
                d.drawLine(v.x.toInt() + 4, v.mechaSup, v.x.toInt() + 4, v.mechaInf)
            }
            ImageIO.write(g, "png", File(salida, f.name))
        }
    }
}
