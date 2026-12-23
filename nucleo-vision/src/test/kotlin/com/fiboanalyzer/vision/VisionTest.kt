package com.fiboanalyzer.vision

import org.junit.Assert.*
import org.junit.Test

class VisionTest {
    private val ahora = 10 * 3600

    @Test fun `300 graficos generados - precios dentro de 1,5 pixeles y direccion correcta`() {
        var velas = 0; var fallosPrecio = 0; var direccion = 0; var rechazados = 0; var sinMotivo = 0; var cortas = 0; var atrasos = 0; var peor = 0.0
        for (s in 1..300) {
            val paso = 11 + s % 13; val cuerpo = (paso * 0.7).toInt() or 1
            val n = minOf(56, 940 / paso)
            val e = Escena(Escena.serie(n, s), paso = paso, cuerpo = cuerpo).dibujar()
            val l = LectorGrafico.leer(e.imagen, e.textos(), ahora)
            if (!l.valida) {
                rechazados++
                // Rechazar es correcto si la vela en curso aún no tiene cuerpo visible.
                val u = e.velas.last()
                if (kotlin.math.abs(u.apertura - u.cierre) >= 4 * e.porPixel) sinMotivo++
                continue
            }
            if (l.cerradas.size < n - 1) cortas++
            fun errores(atraso: Int) = e.velas.dropLast(1 + atraso).takeLast(l.cerradas.size).zip(l.cerradas)
                .count { (a, b) -> !Escena.igual(a, b, e.porPixel * 1.5) }
            // Solo se admite una vela de atraso si la vela en curso casi no tiene cuerpo.
            val u = e.velas.last()
            val atraso = if (errores(1) < errores(0)) 1 else 0
            if (atraso == 1) { atrasos++; assertTrue("semilla $s", kotlin.math.abs(u.apertura - u.cierre) < 4 * e.porPixel) }
            for ((a, b) in e.velas.dropLast(1 + atraso).takeLast(l.cerradas.size).zip(l.cerradas)) {
                velas++
                if (!Escena.igual(a, b, e.porPixel * 1.5)) fallosPrecio++
                peor = maxOf(peor, listOf(a.apertura - b.apertura, a.maximo - b.maximo, a.minimo - b.minimo, a.cierre - b.cierre).maxOf { kotlin.math.abs(it) } / e.porPixel)
                // Un cuerpo de menos de 2 píxeles no tiene dirección distinguible.
                if (kotlin.math.abs(a.apertura - a.cierre) > 2 * e.porPixel && a.alcista != b.alcista) direccion++
            }
        }
        println("Generados: $velas velas; fuera de 1,5 px: $fallosPrecio; dirección errónea: $direccion; peor error: ${"%.2f".format(peor)} px; gráficos rechazados: $rechazados (con vela en curso visible: $sinMotivo); cortados: $cortas; atrasados: $atrasos")
        assertEquals(0, direccion); assertTrue("$fallosPrecio de $velas", fallosPrecio <= velas / 1000)
        assertTrue("rechazados sin motivo: $sinMotivo", sinMotivo <= 6)
    }

    private fun escena() = Escena(Escena.serie(56, 7)).dibujar()

    @Test fun `lectura completa valida`() {
        val e = escena(); val l = LectorGrafico.leer(e.imagen, e.textos(), ahora)
        assertEquals(emptyList<Rechazo>(), l.rechazos)
        assertEquals(Cuenta.PRACTICE, l.cuenta); assertEquals(Activo("EUR/USD", true), l.activo)
        assertEquals(60, l.temporalidad!!.segundos); assertEquals(300, l.vencimiento!!.segundos)
        assertEquals(TipoOpcion.BINARIA, l.tipo); assertEquals(85, l.pagoPorcentaje); assertEquals(55, l.cerradas.size)
    }

    @Test fun `REAL y desconocida tambien se analizan`() {
        val e = escena()
        for ((texto, c) in listOf("Real account" to Cuenta.REAL, "Cuenta real" to Cuenta.REAL, "Cuenta de práctica" to Cuenta.PRACTICE,
            "$ 10,000.00" to Cuenta.DESCONOCIDA, null to Cuenta.DESCONOCIDA)) {
            val l = LectorGrafico.leer(e.imagen, e.textos(cuenta = texto), ahora)
            assertEquals(texto, c, l.cuenta); assertTrue(texto, l.valida)
        }
        // Menú de cuentas abierto: aparecen ambas y no se elige ninguna.
        assertEquals(Cuenta.DESCONOCIDA, LectorTextos.cuenta(listOf(e.texto("Real account", 1, 1), e.texto("Practice account", 1, 1))))
    }

    @Test fun `imagen negra y pantalla sin grafico`() {
        assertEquals(listOf(Rechazo.IMAGEN_NEGRA), LectorGrafico.leer(Imagen(200, 200, IntArray(40000)), emptyList(), 0).rechazos)
        // Pantalla protegida con barra de estado y semáforo encima: visto en el emulador.
        val protegida = Imagen(200, 400, IntArray(80000) { i -> val x = i % 200; val y = i / 200; if (y in 80..120 && x in 5..120 || y in 5..9 && x % 9 == 0) Escena.rgb(230, 230, 230) else 0 })
        assertEquals(listOf(Rechazo.IMAGEN_NEGRA), LectorGrafico.leer(protegida, emptyList(), 0).rechazos)
        val lisa = Imagen(300, 300, IntArray(90000) { Escena.rgb(40, 40, 60) })
        assertTrue(Rechazo.SIN_VELAS in LectorGrafico.leer(lisa, emptyList(), 0).rechazos)
    }

    @Test fun `grafico desplazado al pasado se rechaza`() {
        val e = escena(); val otro = e.y(e.velas.last().cierre).let { if (it > 950) it - 300 else it + 300 }
        val t = e.textos().map { if (it.valor.length == 8 && it.caja.cx > 950 && ":" !in it.valor) {
            val p = e.max - (otro - e.yArriba) * e.porPixel; e.texto("%.6f".format(java.util.Locale.US, p), 1030, otro) } else it }
        assertTrue(Rechazo.NO_ES_PRESENTE in LectorGrafico.leer(e.imagen, t, ahora).rechazos)
    }

    @Test fun `etiqueta sobre una vela o vela ilegible corta la serie`() {
        val e = escena(); val y = e.y(e.velas[50].cierre)
        e.rect(e.x(50) - 12, y - 25, e.x(50) + 12, y + 25, Escena.VERDE)
        val l = LectorGrafico.leer(e.imagen, e.textos(), ahora)
        assertTrue("${l.cerradas.size}", l.cerradas.size <= 5)
    }

    @Test fun `temporalidad y vencimiento no se confunden ni se inventan`() {
        val e = escena()
        fun leer(t: List<Texto>, u: DatosUsuario = DatosUsuario()) = LectorGrafico.leer(e.imagen, t, ahora, u)
        assertTrue(Rechazo.TEMPORALIDAD_CONTRADICTORIA in leer(e.textos(rotulos = listOf("5m"))).rechazos)
        assertTrue(Rechazo.SIN_TEMPORALIDAD in leer(e.textos(eje = false)).rechazos)
        assertEquals(Origen.USUARIO, leer(e.textos(eje = false), DatosUsuario(60)).temporalidad!!.origen)
        assertTrue(Rechazo.TEMPORALIDAD_CONTRADICTORIA in leer(e.textos(), DatosUsuario(300)).rechazos)
        assertTrue(Rechazo.SIN_VENCIMIENTO in leer(e.textos(vence = emptyList())).rechazos)
        val m = leer(e.textos(vence = emptyList()), DatosUsuario(vencimientoSeg = 90))
        assertTrue(m.valida); assertEquals("1:30", m.vencimiento!!.etiqueta); assertEquals(60, m.temporalidad!!.segundos)
    }

    @Test fun `vencimiento como hora, duracion o ambiguo`() {
        val v = LectorTextos::interpretarVencimiento
        assertEquals(120, v("11:28", 11 * 3600 + 26 * 60)!!.segundos)
        assertEquals(30, v("30 sec", 0)!!.segundos); assertEquals(90, v("1:30", 50000)!!.segundos)
        assertEquals(180, v("23:59", 23 * 3600 + 56 * 60)!!.segundos)
        assertNull("01:30 a la 01:10 puede ser hora o duración", v("01:30", 70 * 60))
        assertNull(v("$ 100", 0)); assertNull(v("12:75", 0)); assertNull(v("18:00", 8 * 3600))
    }

    @Test fun `activos con pestanas, cortados y OTC`() {
        val e = escena(); fun a(vararg s: String) = LectorTextos.activo(s.map { e.texto(it, 9, 9) })
        assertEquals("USD/JPY", a("EUR/JPY", "EUR/USD", "USD/JPY", "USD/JPY").toString())
        assertNull(a("EUR/JPY", "EUR/USD")); assertNull(a("Info", "ABC/DEF"))
        assertEquals("EUR/USD (OTC)", a("EUR/USD (O…").toString())
        assertNull("dos petróleos posibles", a("Crude Oi…")); assertEquals("CRUDE OIL BRENT", a("Crude Oil Br...").toString())
    }

    @Test fun `escala con High y Low como en el movil, y numeros ajenos`() {
        val e = escena(); val v = DetectorVelas.detectar(e.imagen)!!
        val f = { p: Double -> "%.5f".format(java.util.Locale.US, p) }
        val c = e.velas.last().cierre
        val t = listOf(e.texto("High ${f(e.max)}", 300, 470), e.texto("Low ${f(e.min)}", 300, 1430), e.texto(f(c), 1030, e.y(c)))
        val s = LectorTextos.escala(t, v)!!
        assertEquals(e.max, s.precio(e.yArriba.toDouble()), e.porPixel * 2); assertEquals(c, s.precioActual!!, 1e-5)
        assertNull("dos puntos no bastan", LectorTextos.escala(t.take(2), v))
        assertNull(LectorTextos.escala(listOf(e.texto("1.5", 1030, 300), e.texto("9.9", 1030, 600), e.texto("4.1", 1030, 900)), v))
    }

    @Test fun `la app no lee su propio rotulo de cuenta`() {
        fun t(v: String, y: Int) = Texto(v, Rect(20, y, 200, y + 20))
        val zona = { _: Int, y: Int -> y in 300..420 }
        val propios = listOf(t("FIB0 ANALYZER", 310), t("Cuenta: PRACTICE (demo)", 340), t("NO OPERAR", 380))
        val pantalla = listOf(t("EUR/USD", 100))
        assertEquals(Cuenta.PRACTICE, LectorTextos.cuenta(pantalla + propios)) // El riesgo existe sin el filtro.
        assertEquals(Cuenta.DESCONOCIDA, LectorTextos.cuenta(TextosPropios.quitar(pantalla + propios, zona)))
        val real = pantalla + t("Real account", 60)
        assertEquals(Cuenta.REAL, LectorTextos.cuenta(TextosPropios.quitar(real + propios, zona)))
        // Con captura de una sola app no sale el semáforo: esa zona pertenece a IQ Option y no se descarta.
        assertEquals(real + t("5 min", 350), TextosPropios.quitar(real + t("5 min", 350), zona))
    }

    @Test fun `un guion de la linea de precio no es una vela`() {
        // Guiones de 5 px, el mismo ancho que estas velas: visto en la prueba con emulador.
        for (s in 1..40) {
            val e = Escena(Escena.serie(60, s), paso = 8, cuerpo = 5).dibujar(lineaPrecio = false)
            val y = e.y(e.velas.last().cierre)
            for (x in 0 until e.ancho step 12) for (k in 0..5) { val i = y * e.ancho + x + k; if (e.px[i] != Escena.VERDE && e.px[i] != Escena.ROJO) e.px[i] = Escena.rgb(170, 175, 185) }
            val v = DetectorVelas.detectar(e.imagen) ?: continue
            assertTrue("semilla $s: ${v.velas.last().x} > ${e.x(59)}", v.velas.last().x < e.x(59) + 3)
        }
    }

    @Test fun `velas azules y mecha gruesa`() {
        val e = escena()
        for (i in e.px.indices) if (e.px[i] == Escena.VERDE) e.px[i] = Escena.AZUL
        assertEquals(56, DetectorVelas.detectar(e.imagen)!!.velas.size)
    }

    // --- Seguimiento entre imágenes ---

    private fun lectura(v: List<com.fiboanalyzer.analisis.Vela>, activo: String = "EUR/USD", vence: String = "5:00") = LecturaGrafico(
        emptyList(), Cuenta.REAL, Activo(activo, false), TipoOpcion.BINARIA, Temporalidad(60, Origen.PANTALLA),
        Vencimiento(vence, 300, Origen.PANTALLA), null, v, 1e-6)

    @Test fun `consenso, union de velas y reinicio por cambio`() {
        val todas = Escena.serie(120, 3); val s = Seguimiento()
        repeat(2) { assertFalse(s.procesar(lectura(todas.take(40))).lectura.valida) }
        s.procesar(lectura(todas.take(40)))
        assertEquals(40, s.procesar(lectura(todas.take(40))).serie.size)
        for (i in 1..30) repeat(2) { s.procesar(lectura(todas.subList(i, 40 + i))) }
        val r = s.procesar(lectura(todas.subList(30, 70)))
        assertEquals("acumula las que salieron de pantalla", todas.take(70), r.serie); assertFalse(r.velaNueva)

        val v = s.procesar(lectura(todas.subList(30, 70), vence = "10:41"))
        assertTrue(v.contextoCambio); assertFalse(v.lectura.valida); assertEquals("el vencimiento no borra velas", 70, v.serie.size)
        val c = s.procesar(lectura(todas.subList(30, 70), activo = "USD/JPY"))
        assertTrue(c.serie.isEmpty())
    }

    @Test fun `si las velas no encajan no se mezclan graficos`() {
        assertNull(Seguimiento.unir(Escena.serie(40, 1), Escena.serie(40, 2), 1e-6))
        val t = Escena.serie(60, 5); assertNull("salto mayor de lo admitido", Seguimiento.unir(t.take(40), t.subList(18, 58), 1e-6))
    }
}
