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
    /** Textos transcritos a mano de la captura móvil (2000 px de ancho) y escalados a la imagen original. */
    private fun textosMovil(real: Boolean, y: Int, precio: String): List<Texto> {
        fun t(v: String, cx: Int, cy: Int, an: Int, al: Int = 20) = Texto(v, Rect(((cx - an / 2) * 1.196).toInt(), ((cy - al / 2) * 1.196).toInt(), ((cx + an / 2) * 1.196).toInt(), ((cy + al / 2) * 1.196).toInt()))
        return listOf(t("OpenAI (...", 331, 41, 115, 26), t("Blitz", 293, 70, 39), t("OTC", 230, 70, 34), t(if (real) "CUENTA REAL" else "CUENTA DE PRÁCTICA", 1570, 74, 120),
            t("VENCIM.", 1798, 155, 84), t("30 seg", 1925, 155, 77, 24), t("INVERS.", 1795, 232, 78), t("COL$ 2,000", 1912, 232, 103), t("BENEFICIO", 1804, 370, 97), t("85%", 1922, 385, 85, 40),
            t("78%", 138, 141, 38), t("148.5", 1691, 135, 48), t("148.0", 1691, 326, 48), t("147.5", 1691, 517, 48), t("147.0", 1691, 708, 48), t(precio, 1656, y, 120, 24),
            t("Mín. 146.956625", 947, 758, 146), t("00:05", 1427, 606, 48), t("17:45", 213, 829, 48), t("18:00", 860, 829, 48), t("18:15", 1507, 829, 48),
            t("1m", 505, 876, 30), t("1M", 616, 876, 26), t("1D", 786, 876, 24), t("3H", 956, 876, 24), t("1H", 1126, 876, 24), t("38m", 1296, 876, 38), t("15m", 1466, 876, 38), t("5m", 1636, 876, 28),
            t("23 Dec 18:11:56", 1860, 876, 157), t("CALL", 1876, 535, 100, 34), t("PUT", 1876, 724, 76, 34))
    }

    @Test fun `capturas del movil del usuario`() {
        val dir = System.getenv("FIBO_IMAGENES")?.let(::File)
        for ((nombre, real, y, precio) in listOf(listOf("5160bd6a-image.png", true, 606, "147.299915"), listOf("e499ba07-image.png", false, 584, "147.355915"))) {
            val f = File(dir ?: return, nombre as String); assumeTrue(f.exists())
            val b = ImageIO.read(f)
            val l = LectorGrafico.leer(Imagen(b.width, b.height, b.getRGB(0, 0, b.width, b.height, null, 0, b.width)), textosMovil(real as Boolean, y as Int, precio as String), 65_516, DatosUsuario(vencimientoSeg = 60))
            org.junit.Assert.assertTrue("${l.rechazos}", l.valida)
            org.junit.Assert.assertEquals(listOf(if (real) Cuenta.REAL else Cuenta.PRACTICE, Activo("OPENAI", true), 60, 30, 85), listOf(l.cuenta, l.activo, l.temporalidad!!.segundos, l.vencimiento!!.segundos, l.pagoPorcentaje))
            // Comprobación independiente: IQ Option escribe el mínimo visible.
            org.junit.Assert.assertEquals(146.956625, l.cerradas.minOf { it.minimo }, 0.006)
            println("MOVIL ${l.rechazos} ${l.cuenta} ${l.activo} ${l.tipo} ${l.temporalidad} ${l.vencimiento} pago=${l.pagoPorcentaje} n=${l.cerradas.size} minimo=${l.cerradas.minOfOrNull { it.minimo }} precio=${l.precioActual} ultima=${l.cerradas.lastOrNull()}")
        }
    }

    @Test fun `opcion digital del usuario, con el precio de ejercicio a la derecha`() {
        fun t(v: String, cx: Int, cy: Int, an: Int, al: Int = 20) = Texto(v, Rect(((cx - an / 2) * 1.196).toInt(), ((cy - al / 2) * 1.196).toInt(), ((cx + an / 2) * 1.196).toInt(), ((cy + al / 2) * 1.196).toInt()))
        val f = File(System.getenv("FIBO_IMAGENES") ?: return, "oro.png"); assumeTrue(f.exists())
        val b = ImageIO.read(f)
        val textos = listOf(t("Oro/Plata", 329, 41, 112, 28), t("DIGITAL", 308, 70, 68), t("CUENTA DE PRÁCTICA", 1533, 74, 190), t("\$115.37", 1583, 43, 92, 26), t("+DEPÓSITO", 1857, 54, 135),
            t("52%", 138, 141, 38), t("48%", 138, 831, 38), t("Mostrar todo", 1637, 145, 112), t("INVERS.", 1795, 155, 78), t("\$1", 1948, 155, 28), t("VENCIMIENTO", 1823, 232, 135), t("10:17", 1933, 232, 63, 26),
            t("STR", 1775, 275, 39), t("85.881 095", 1907, 275, 115, 24), t("BENEFICIO", 1804, 352, 97), t("\$0.86", 1794, 385, 76, 26), t("86%", 1921, 371, 86, 40),
            t("86.2", 1696, 248, 38), t("86.0", 1696, 410, 38), t("85.8", 1696, 572, 38), t("85.6", 1696, 734, 38), t("Máx. 86.090885", 1225, 328, 140), t("Mín. 85.612265", 259, 758, 136), t("85.883385", 1643, 517, 104, 24),
            t("00:15", 1422, 517, 48), t("09:30", 519, 829, 48), t("10:00", 1077, 829, 48), t("10:16:30", 1383, 829, 75), t("1m", 505, 876, 30), t("1M", 616, 876, 26), t("1D", 786, 876, 24), t("3H", 956, 876, 24), t("1H", 1126, 876, 24), t("30m", 1296, 876, 38), t("15m", 1466, 876, 38), t("5m", 1636, 876, 28), t("28 Dec 10:15:45", 1860, 876, 157), t("COMPRAR", 1876, 533, 174, 34), t("VENDER", 1876, 740, 147, 34))
        val l = LectorGrafico.leer(Imagen(b.width, b.height, b.getRGB(0, 0, b.width, b.height, null, 0, b.width)), textos, 36_945, semaforo = Rect(1113, 0, 1702, 313))
        org.junit.Assert.assertTrue("${l.rechazos}", l.valida)
        org.junit.Assert.assertEquals(listOf(Cuenta.PRACTICE, Activo("ORO/PLATA", false), TipoOpcion.DIGITAL, 60, "10:17", 86, 65), listOf(l.cuenta, l.activo, l.tipo, l.temporalidad!!.segundos, l.vencimiento!!.etiqueta, l.pagoPorcentaje, l.cerradas.size))
        org.junit.Assert.assertEquals("el precio actual, no el de ejercicio", 85.883385, l.precioActual!!, 1e-9)
        org.junit.Assert.assertEquals(85.612265, l.cerradas.minOf { it.minimo }, 0.003)
    }

    @Test fun `velas grises y solo dos numeros en el eje`() {
        fun t(v: String, cx: Int, cy: Int, an: Int, al: Int = 20) = Texto(v, Rect(((cx - an / 2) * 1.196).toInt(), ((cy - al / 2) * 1.196).toInt(), ((cx + an / 2) * 1.196).toInt(), ((cy + al / 2) * 1.196).toInt()))
        val f = File(System.getenv("FIBO_IMAGENES") ?: return, "jpy.png"); assumeTrue(f.exists())
        val b = ImageIO.read(f); val img = Imagen(b.width, b.height, b.getRGB(0, 0, b.width, b.height, null, 0, b.width))
        val textos = listOf(t("USD/JPY", 326, 41, 106, 28), t("Blitz", 293, 70, 39), t("CUENTA DE PRÁCTICA", 1533, 74, 190), t("\$115.37", 1583, 43, 92, 26), t("53%", 138, 141, 38), t("46%", 138, 831, 38),
        t("VENCIM.", 1798, 155, 84), t("1 min", 1931, 155, 63, 24), t("INVERS.", 1795, 232, 78), t("\$1", 1948, 232, 28), t("BENEFICIO", 1804, 370, 97), t("\$1.87", 1794, 406, 76, 26), t("87%", 1921, 390, 86, 40),
        t("162.7", 1691, 222, 48), t("162.5", 1691, 766, 48), t("Máx. 162.6580", 503, 328, 130), t("Mín. 162.5155", 859, 758, 126), t("162.5985", 1669, 510, 90, 24), t("00:11", 1436, 512, 48),
        t("09:30", 201, 829, 48), t("10:00", 525, 829, 48), t("10:30", 849, 829, 48), t("11:00", 1172, 829, 48), t("11:31", 1496, 829, 48), t("1m", 505, 876, 30), t("1M", 616, 876, 26), t("1D", 786, 876, 24), t("2H", 956, 876, 24), t("1H", 1126, 876, 24), t("30m", 1296, 876, 38), t("15m", 1466, 876, 38), t("5m", 1636, 876, 28), t("28 Dec 11:19:48", 1860, 876, 157), t("CALL", 1876, 546, 100, 34), t("PUT", 1876, 736, 76, 34))
        // Precio partido en dos por sus dos colores: se deduce del punto.
        val partido = LectorGrafico.leer(img, textos.filterNot { it.valor == "162.5985" } + t("162.59", 1655, 510, 62, 24) + t("85", 1702, 510, 26, 24), 40_788, semaforo = Rect(982, 25, 1571, 338))
        org.junit.Assert.assertTrue("${partido.rechazos}", partido.valida); org.junit.Assert.assertEquals(162.5985, partido.precioActual!!, 0.001)
        // Con y sin los rótulos de máximo y mínimo: bastan las dos líneas de la cuadrícula y el precio.
        for (l in listOf(textos, textos.filterNot { it.valor.startsWith("M") }).map { LectorGrafico.leer(img, it, 40_788, semaforo = Rect(982, 25, 1571, 338)) }) {
            org.junit.Assert.assertTrue("${l.rechazos}", l.valida)
            org.junit.Assert.assertEquals(listOf(Activo("USD/JPY", false), TipoOpcion.BLITZ, 60, 60, 115), listOf(l.activo, l.tipo, l.temporalidad!!.segundos, l.vencimiento!!.segundos, l.cerradas.size))
            org.junit.Assert.assertEquals(162.6580, l.cerradas.maxOf { it.maximo }, 0.001); org.junit.Assert.assertEquals(162.5155, l.cerradas.minOf { it.minimo }, 0.001)
            org.junit.Assert.assertEquals("velas sin cuerpo", 3, l.cerradas.count { it.apertura == it.cierre })
        }
    }

    @Test fun `tres pestanas abiertas y eje con numeros enteros`() {
        fun t(v: String, cx: Int, cy: Int, an: Int, al: Int = 20) = Texto(v, Rect(((cx - an / 2) * 1.196).toInt(), ((cy - al / 2) * 1.196).toInt(), ((cx + an / 2) * 1.196).toInt(), ((cy + al / 2) * 1.196).toInt()))
        val f = File(System.getenv("FIBO_IMAGENES") ?: return, "aapl.png"); assumeTrue(f.exists())
        val b = ImageIO.read(f); val img = Imagen(b.width, b.height, b.getRGB(0, 0, b.width, b.height, null, 0, b.width))
        val textos = listOf(t("Apple Inc.", 329, 41, 112, 28), t("Blitz", 293, 70, 39), t("EU 50", 587, 41, 67, 28), t("Blitz", 573, 70, 39), t("USD/JPY", 822, 41, 106, 28), t("Blitz", 788, 70, 39),
        t("CUENTA DE PRÁCTICA", 1533, 74, 190), t("\$115.37", 1583, 43, 92, 26), t("VENCIM.", 1798, 155, 84), t("1 min", 1931, 155, 63, 24), t("INVERS.", 1795, 232, 78), t("\$1", 1948, 232, 28), t("BENEFICIO", 1804, 370, 97), t("\$1.83", 1794, 406, 76, 26), t("83%", 1921, 390, 86, 40),
        t("345", 1698, 172, 33), t("344", 1698, 414, 33), t("343", 1698, 656, 33), t("Máx. 344.3200", 399, 328, 130), t("Mín. 342.7200", 228, 758, 126), t("343.7900", 1668, 478, 94, 24), t("00:31", 1440, 478, 48),
        t("10:00", 270, 829, 48), t("10:30", 594, 829, 48), t("11:00", 917, 829, 48), t("11:30", 1241, 829, 48), t("12:01", 1564, 829, 48), t("1m", 505, 876, 30), t("1M", 616, 876, 26), t("1D", 786, 876, 24), t("2H", 956, 876, 24), t("1H", 1126, 876, 24), t("30m", 1296, 876, 38), t("15m", 1466, 876, 38), t("5m", 1636, 876, 28), t("28 Dec 11:43:29", 1860, 876, 157), t("CALL", 1876, 546, 100, 34), t("PUT", 1876, 736, 76, 34))
        fun leer(x: List<Texto>) = LectorGrafico.leer(img, x, 42_209, semaforo = Rect(1094, 0, 1682, 313))
        // El lector del teléfono puede fallar en alguno: ningún número suelto es imprescindible.
        val numeros = listOf("345", "344", "343", "343.7900", "Máx. 344.3200", "Mín. 342.7200")
        for (falta in listOf<String?>(null) + numeros) {
            val l = leer(textos.filterNot { it.valor == falta })
            org.junit.Assert.assertTrue("sin $falta: ${l.rechazos}", l.valida)
            org.junit.Assert.assertEquals("no es USD/JPY, que está en otra pestaña", "APPLE INC.", l.activo!!.nombre)
            org.junit.Assert.assertEquals("sin $falta", 344.32, l.cerradas.maxOf { it.maximo }, 0.02); org.junit.Assert.assertEquals("sin $falta", 343.79, l.precioActual!!, 0.02)
        }
        // Pestaña activa tapada: no se toma otra.
        val tapada = leer(textos.filterNot { it.valor == "Apple Inc." })
        org.junit.Assert.assertNull(tapada.activo); org.junit.Assert.assertTrue(Rechazo.SIN_ACTIVO in tapada.rechazos)
    }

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
