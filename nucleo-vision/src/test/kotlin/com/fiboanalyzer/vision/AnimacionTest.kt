package com.fiboanalyzer.vision

import com.fiboanalyzer.analisis.Vela
import org.junit.Assert.*
import org.junit.Test

/** El gráfico en movimiento, como en el móvil. En la 0.3 alternaba entre «no se distinguen velas» y «confirmando». */
class AnimacionTest {
    private fun peor(a: Vela, b: Vela, px: Double) = listOf(a.apertura - b.apertura, a.maximo - b.maximo, a.minimo - b.minimo, a.cierre - b.cierre).maxOf { kotlin.math.abs(it) } / px
    /** Error de cada vela contra las verdaderas, admitiendo `atraso` velas sin leer al final. */
    private fun errores(reales: List<Vela>, leidas: List<Vela>, atraso: Int, px: Double) =
        reales.dropLast(atraso).takeLast(leidas.size).let { r -> if (r.size < leidas.size) listOf(999.0) else r.zip(leidas) { a, b -> peor(a, b, px) } }

    private fun recorrer(paso: Double, semillas: IntRange, minutos: Int, cadaSeg: Int, digital: Boolean = false) {
        for (n in semillas) {
            var (cerradas, viva) = EscenaMovil.sesion(minOf(70, (1500 / paso).toInt()), n)
            val s = Seguimiento(); var confirmado = false; var caidas = 0; var dudas = 0; var atrasos = 0; var velasMal = 0; var velas = 0; var peor = 0.0; var total = 0
            for (minuto in 0 until minutos) {
                for (seg in (if (minuto == 0) 6 else 0) until 60 step cadaSeg) {
                    val e = EscenaMovil(cerradas + viva[seg], paso, seg, digital, horaVela = 18 * 3600 + 11 * 60 + minuto * 60)
                    val r = s.procesar(LectorGrafico.leer(e.imagen, e.textos(), 18 * 3600)); total++
                    if (r.dudosa) dudas++ else if (r.lectura.valida) confirmado = true else if (confirmado) caidas++
                    if (!r.lectura.valida) continue
                    val porAtraso = (0..1).map { errores(cerradas, r.serie, it, e.porPixel) }
                    val i = porAtraso.indices.minByOrNull { porAtraso[it].average() }!!
                    // Solo al nacer la vela, cuando aún es plana, puede ir una vela por detrás.
                    if (i == 1) { atrasos++; assertTrue("$paso/$n $minuto:$seg atrasada", seg <= 12) }
                    velas += porAtraso[i].size; velasMal += porAtraso[i].count { it > 3 }; peor = maxOf(peor, porAtraso[i].max())
                }
                cerradas = cerradas + viva.last()
                viva = EscenaMovil.sesion(0, n * 100 + minuto).second.map { v -> val d = cerradas.last().cierre - 147.3; Vela(v.apertura + d, v.maximo + d, v.minimo + d, v.cierre + d) }
            }
            println("MOVIL digital=$digital paso=$paso semilla=$n: $total imágenes, caídas tras confirmar=$caidas, dudas=$dudas, atrasos=$atrasos, velas=$velas, >3px=$velasMal, peor=${"%.1f".format(peor)}px")
            assertTrue("nunca confirmó", confirmado)
            assertEquals("$paso/$n: el aviso no debe volver a cambiar", 0, caidas); assertTrue("$paso/$n: $dudas dudas de $total", dudas * 10 <= total)
            assertTrue("$paso/$n: peor $peor px", peor < 8); assertTrue("$velasMal de $velas", velasMal * 50 <= velas)
        }
    }

    @Test fun `tres minutos con velas anchas`() = recorrer(51.6, 1..4, 3, 3)
    @Test fun `tres minutos con velas medianas`() { recorrer(33.0, 1..4, 3, 3); recorrer(24.0, 1..4, 3, 3) }
    @Test fun `tres minutos con velas estrechas`() { recorrer(17.0, 1..3, 3, 3); recorrer(13.0, 1..3, 3, 3) }

    @Test fun `tres minutos en opciones digitales`() { for (p in listOf(33.0, 22.2)) recorrer(p, 1..4, 3, 3, true) }
    @Test fun `tres minutos en opciones digitales, velas estrechas`() { for (p in listOf(17.0, 13.0)) recorrer(p, 1..3, 3, 3, true) }

    @Test fun `la barra PUT CALL no se lee como vela`() {
        // Con este ancho de vela, la barra lateral mide lo mismo que un cuerpo.
        for (n in 1..4) for (seg in 5..55 step 10) {
            val (c, v) = EscenaMovil.sesion(66, n); val e = EscenaMovil(c + v[seg], 24.0, seg)
            for (vela in DetectorVelas.detectar(e.imagen)!!.velas) assertTrue("vela en x=${vela.x}", vela.x - e.cuerpo / 2 > 162)
        }
    }

    @Test fun `varias pestanas y eje entero`() {
        val (c, v) = EscenaMovil.sesion(60, 5); val e = EscenaMovil(c + v[25], 24.0, 25)
        fun p(n: String, x: Int) = listOf(Texto(n, Rect(x, 34, x + 125, 65)), Texto("Blitz", Rect(x, 72, x + 46, 96)))
        val otras = p("EU 50", 660) + p("USD/JPY", 920)
        val l = LectorGrafico.leer(e.imagen, e.textos(por = 10) + otras, 64_800)
        assertTrue("${l.rechazos}", l.valida); assertEquals(Activo("OPENAI", true), l.activo)
        assertEquals(e.velas.last().cierre * 10, l.precioActual!!, 0.05); assertTrue(errores(c.map { Vela(it.apertura * 10, it.maximo * 10, it.minimo * 10, it.cierre * 10) }, l.cerradas, 0, e.porPixel * 10).all { it < 4 })
        // Sin la activa a la vista no se elige ninguna de las otras, aunque solo quede una.
        val sin = e.textos().filterNot { it.valor.startsWith("OpenAI") }
        assertNull(LectorGrafico.leer(e.imagen, sin + otras, 64_800).activo); assertNull(LectorGrafico.leer(e.imagen, sin + p("USD/JPY", 920), 64_800).activo)
    }

    @Test fun `semaforo encima de las velas`() {
        val (c, v) = EscenaMovil.sesion(45, 2); val e = EscenaMovil(c + v[30], 33.0, 30)
        fun con(z: Rect): LecturaGrafico {
            val p = e.px().also { a -> for (y in z.y0 until z.y1) for (x in z.x0 until z.x1) a[y * EscenaMovil.ANCHO + x] = Escena.rgb(15, 20, 30) }
            return LectorGrafico.leer(Imagen(EscenaMovil.ANCHO, EscenaMovil.ALTO, p), e.textos(), 18 * 3600, semaforo = z)
        }
        // Tapa la mitad inferior de las velas de la izquierda: esas no valen, las demás siguen exactas.
        val izquierda = con(Rect(400, e.y(c[15].cierre).toInt(), 900, 1000))
        assertTrue("${izquierda.rechazos}", izquierda.valida)
        assertTrue("${izquierda.cerradas.size}", izquierda.cerradas.size in 15..24)
        assertTrue(errores(c, izquierda.cerradas, 0, e.porPixel).all { it < 8 })
        // Encima de las últimas: no hay lectura posible y se dice qué hacer.
        val derecha = con(Rect(1400, 150, 1990, 1000))
        assertFalse(derecha.valida); assertTrue("${derecha.rechazos}", derecha.rechazos.any { it == Rechazo.SEMAFORO_ENCIMA || it == Rechazo.SIN_VELAS || it == Rechazo.NO_ES_PRESENTE })
    }

    @Test fun `un trozo corto confirma o deja en duda, pero no sustituye a las velas guardadas`() {
        val todas = Escena.serie(60, 3); val s = Seguimiento()
        fun leer(v: List<Vela>) = s.procesar(LecturaGrafico(emptyList(), Cuenta.REAL, Activo("EUR/USD", true), TipoOpcion.BLITZ,
            Temporalidad(60, Origen.PANTALLA), Vencimiento("1:00", 60, Origen.PANTALLA), null, v, 1e-6))
        repeat(4) { leer(todas) }
        leer(todas.takeLast(5)).let { assertTrue(it.lectura.valida); assertFalse(it.dudosa); assertEquals(todas, it.serie) }
        val otras = Escena.serie(5, 9)
        repeat(2) { leer(otras).let { r -> assertTrue(r.dudosa); assertFalse(r.velaNueva); assertEquals(todas, r.serie) } }
        assertFalse(leer(otras).lectura.valida)
    }

    @Test fun `una imagen suelta ilegible no reinicia, y mientras tanto queda en duda`() {
        val todas = Escena.serie(60, 3); val s = Seguimiento()
        fun buena(activo: String = "EUR/USD", tipo: TipoOpcion = TipoOpcion.BLITZ) = LecturaGrafico(emptyList(), Cuenta.REAL, Activo(activo, true), tipo,
            Temporalidad(60, Origen.PANTALLA), Vencimiento("1:00", 60, Origen.PANTALLA), null, todas, 1e-6)
        val mala = LecturaGrafico(listOf(Rechazo.SIN_VELAS))
        repeat(4) { s.procesar(buena()) }
        s.procesar(mala).let { assertTrue(it.dudosa); assertTrue(it.lectura.valida); assertEquals(60, it.serie.size) }
        s.procesar(buena()).let { assertFalse(it.dudosa); assertTrue(it.lectura.valida); assertFalse(it.velaNueva) }
        // No leer el rótulo del tipo no es un cambio de gráfico.
        s.procesar(buena(tipo = TipoOpcion.DESCONOCIDO)).let { assertFalse(it.contextoCambio); assertTrue(it.lectura.valida) }
        // A la tercera seguida, se dice que no se lee y hay que confirmar de nuevo.
        assertEquals(listOf(true, true, false), List(3) { s.procesar(mala).dudosa })
        assertFalse(s.procesar(buena()).lectura.valida)
        repeat(3) { s.procesar(buena()) }
        // Pantalla protegida: nunca se disimula.
        assertFalse(s.procesar(LecturaGrafico(listOf(Rechazo.IMAGEN_NEGRA))).dudosa)
        repeat(4) { s.procesar(buena()) }
        // Otro activo una vez: anula la señal, pero conserva las velas. Dos veces: empieza de cero.
        s.procesar(buena("USD/JPY")).let { assertTrue(it.contextoCambio); assertFalse(it.lectura.valida); assertTrue(it.serie.isEmpty()) }
        assertEquals(60, s.procesar(buena()).serie.size)
        repeat(2) { assertTrue(s.procesar(buena("USD/JPY")).serie.isEmpty()) }
    }
}
