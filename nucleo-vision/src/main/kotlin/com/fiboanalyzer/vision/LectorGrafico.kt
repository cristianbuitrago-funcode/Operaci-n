package com.fiboanalyzer.vision

import com.fiboanalyzer.analisis.Vela
import com.fiboanalyzer.analisis.atr
import kotlin.math.abs

/** Une velas y textos de UNA imagen. Cada dato queda confirmado o produce un rechazo con su motivo. */
object LectorGrafico {
    private const val ATR_MINIMO_PX = 8.0
    private const val CASI_NEGRA = 0.75

    fun leer(img: Imagen, textos: List<Texto>, ahoraSeg: Int, usuario: DatosUsuario = DatosUsuario(), semaforo: Rect? = null): LecturaGrafico {
        val negra = img.parteNegra()
        if (negra == 1.0) return LecturaGrafico(listOf(Rechazo.IMAGEN_NEGRA))
        val rechazos = mutableListOf<Rechazo>()
        val cuenta = LectorTextos.cuenta(textos) // Informativa: no bloquea en ningún caso.
        val activo = (if (img.ancho > img.alto && LectorTextos.hayPestanas(textos)) LectorTextos.activoDePestana(textos) { resaltada(img, it) } else LectorTextos.activo(textos)) ?: null.also { rechazos += Rechazo.SIN_ACTIVO }
        val vence = LectorTextos.vencimiento(textos, ahoraSeg)
            ?: usuario.vencimientoSeg?.takeUnless { LectorTextos.hayRotuloVencimiento(textos) }?.let { Vencimiento(LectorTextos.texto(it), it, Origen.USUARIO) }
            ?: null.also { rechazos += Rechazo.SIN_VENCIMIENTO }
        val base = LecturaGrafico(rechazos, cuenta, activo, LectorTextos.tipo(textos), vencimiento = vence, pagoPorcentaje = LectorTextos.pago(textos))

        val todas = DetectorVelas.detectar(img)
        // Una vela medio tapada por el semáforo parecería entera: solo valen las que quedan a su derecha.
        val tapada = if (todas == null || semaforo == null) -1 else todas.velas.indexOfLast { v ->
            v.x + todas.anchoCuerpo / 2 >= semaforo.x0 - 3 && v.x - todas.anchoCuerpo / 2 <= semaforo.x1 + 3 && v.mechaInf >= semaforo.y0 - 6 && v.mechaSup <= semaforo.y1 + 6
        }
        val velas = todas?.copy(velas = todas.velas.drop(tapada + 1), huecoDescartado = todas.huecoDescartado || tapada >= 0)
        if (velas != null && tapada >= 0 && velas.velas.size < 5) { rechazos += Rechazo.SEMAFORO_ENCIMA; return base }
        if (velas == null) {
            // Las barras del sistema y el semáforo se ven aunque la app esté protegida: nunca es negra del todo.
            if (activo == null && negra >= CASI_NEGRA) return LecturaGrafico(listOf(Rechazo.IMAGEN_NEGRA))
            rechazos += Rechazo.SIN_VELAS; return base
        }

        val temporalidad = temporalidad(textos, velas.paso, usuario, rechazos)
        val escala = LectorTextos.escala(textos, velas) { lineaBajo(img, it) }
        if (escala == null) { rechazos += Rechazo.SIN_ESCALA; return base.copy(temporalidad = temporalidad) }

        // La última vela visible debe ser la actual; si se desplazó el gráfico, no lo es.
        val enCurso = velas.velas.last()
        val yCierre = when (enCurso.sube) { true -> enCurso.cuerpoSup; false -> enCurso.cuerpoInf; null -> enCurso.cuerpoSup }
        // Si el precio no se pudo leer (va en dos colores y puede partirse), el punto sobre la vela en curso marca su altura.
        val punto = enCurso.takeIf { velas.enCursoSinCuerpo && it.cuerpoSup == it.cuerpoInf }?.let { it.cuerpoSup + 0.5 }
        val y = escala.yActual ?: punto
        // El brillo de la vela en curso ensancha su cuerpo, de ahí el margen.
        val margen = maxOf(6.0, velas.anchoCuerpo * 0.6)
        val lejos = y == null || if (velas.enCursoSinCuerpo) y < enCurso.mechaSup - margen || y > enCurso.mechaInf + margen else abs(y - yCierre) > margen
        if (lejos) rechazos += Rechazo.NO_ES_PRESENTE

        val cerradas = velas.velas.dropLast(1).map { aVela(it, escala) }
        val rangoMedio = atr(cerradas, minOf(14, cerradas.size.coerceAtLeast(1))).lastOrNull()
        if (rangoMedio == null || rangoMedio / escala.porPixel < ATR_MINIMO_PX) rechazos += Rechazo.POCA_PRECISION

        return base.copy(temporalidad = temporalidad, cerradas = cerradas, precisionPrecio = escala.porPixel * 1.5, precioActual = escala.precioActual ?: y?.let(escala::precio))
    }

    /** La pestaña activa tiene un fondo más claro que el resto de la barra superior. */
    private fun resaltada(img: Imagen, nombre: Rect): Boolean {
        val y = (nombre.y0 - nombre.alto / 3).coerceIn(0, img.alto - 1)
        fun fondo(xs: IntRange) = xs.map { x -> img[x, y].let { rojo(it) + verde(it) + azul(it) } / 6 }.groupingBy { it }.eachCount().maxByOrNull { it.value }!!.key * 6
        val barra = fondo(0 until img.ancho)
        return fondo(nombre.x0.coerceIn(0, img.ancho - 1)..nombre.x1.coerceIn(0, img.ancho - 1)) - barra in 24..150
    }

    /** En el móvil, cada número del eje va encima de su línea de cuadrícula. Devuelve la altura de esa línea, o null si no se ve. */
    private fun lineaBajo(img: Imagen, r: Rect): Double? {
        val xs = maxOf(0, r.x0 - 260) until r.x0 - 10
        fun luz(x: Int, y: Int) = img[x, y].let { rojo(it) + verde(it) + azul(it) }
        val filas = ((r.cy + r.alto * 0.2).toInt()..(r.cy + r.alto * 1.3).toInt()).filter { y ->
            y >= 5 && y + 5 < img.alto && xs.count { luz(it, y) - maxOf(luz(it, y - 5), luz(it, y + 5)) > 40 } * 100 >= xs.count() * 40
        }
        return if (filas.isEmpty() || filas.last() - filas.first() > 4) null else (filas.first() + filas.last() + 1) / 2.0
    }

    private fun temporalidad(textos: List<Texto>, paso: Double, usuario: DatosUsuario, rechazos: MutableList<Rechazo>): Temporalidad? {
        val eje = LectorTextos.segundosPorVelaSegunEje(textos, paso)
        val rotulos = LectorTextos.rotulosDuracion(textos)
        val manual = usuario.temporalidadSeg
        return when {
            // Lo indicado a mano nunca prevalece sobre un eje que lo contradice.
            eje != null && manual != null && manual != eje -> null.also { rechazos += Rechazo.TEMPORALIDAD_CONTRADICTORIA }
            eje != null && eje in rotulos -> Temporalidad(eje, Origen.PANTALLA)
            eje != null && manual == eje -> Temporalidad(eje, Origen.USUARIO)
            eje != null && rotulos.isNotEmpty() -> null.also { rechazos += Rechazo.TEMPORALIDAD_CONTRADICTORIA }
            eje == null && manual != null -> Temporalidad(manual, Origen.USUARIO)
            else -> null.also { rechazos += Rechazo.SIN_TEMPORALIDAD }
        }
    }

    private fun aVela(v: VelaPx, e: LectorTextos.Escala): Vela {
        // El borde inferior de la última fila es y+1: sin esto cada vela mediría un píxel menos.
        val sup = e.precio(v.cuerpoSup.toDouble()); val inf = e.precio(v.cuerpoInf + 1.0)
        val medio = (sup + inf) / 2
        val (a, c) = when (v.sube) { true -> inf to sup; false -> sup to inf; null -> medio to medio }
        return Vela(a, maxOf(e.precio(v.mechaSup.toDouble()), a, c), minOf(e.precio(v.mechaInf + 1.0), a, c), c)
    }
}
