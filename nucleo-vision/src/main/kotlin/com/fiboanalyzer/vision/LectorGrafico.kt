package com.fiboanalyzer.vision

import com.fiboanalyzer.analisis.Vela
import com.fiboanalyzer.analisis.atr
import kotlin.math.abs

/** Une velas y textos de UNA imagen. Cada dato queda confirmado o produce un rechazo con su motivo. */
object LectorGrafico {
    private const val ATR_MINIMO_PX = 8.0
    private const val CASI_NEGRA = 0.75

    fun leer(img: Imagen, textos: List<Texto>, ahoraSeg: Int, usuario: DatosUsuario = DatosUsuario()): LecturaGrafico {
        val negra = img.parteNegra()
        if (negra == 1.0) return LecturaGrafico(listOf(Rechazo.IMAGEN_NEGRA))
        val rechazos = mutableListOf<Rechazo>()
        val cuenta = LectorTextos.cuenta(textos) // Informativa: no bloquea en ningún caso.
        val activo = LectorTextos.activo(textos) ?: null.also { rechazos += Rechazo.SIN_ACTIVO }
        val vence = LectorTextos.vencimiento(textos, ahoraSeg)
            ?: usuario.vencimientoSeg?.takeUnless { LectorTextos.hayRotuloVencimiento(textos) }?.let { Vencimiento(LectorTextos.texto(it), it, Origen.USUARIO) }
            ?: null.also { rechazos += Rechazo.SIN_VENCIMIENTO }
        val base = LecturaGrafico(rechazos, cuenta, activo, LectorTextos.tipo(textos), vencimiento = vence, pagoPorcentaje = LectorTextos.pago(textos))

        val velas = DetectorVelas.detectar(img)
        if (velas == null) {
            // Las barras del sistema y el semáforo se ven aunque la app esté protegida: nunca es negra del todo.
            if (activo == null && negra >= CASI_NEGRA) return LecturaGrafico(listOf(Rechazo.IMAGEN_NEGRA))
            rechazos += Rechazo.SIN_VELAS; return base
        }

        val temporalidad = temporalidad(textos, velas.paso, usuario, rechazos)
        val escala = LectorTextos.escala(textos, velas)
        if (escala == null) { rechazos += Rechazo.SIN_ESCALA; return base.copy(temporalidad = temporalidad) }

        // La última vela visible debe ser la actual; si se desplazó el gráfico, no lo es.
        val enCurso = velas.velas.last()
        val yCierre = when (enCurso.sube) { true -> enCurso.cuerpoSup; false -> enCurso.cuerpoInf; null -> enCurso.cuerpoSup }
        val y = escala.yActual
        // El brillo de la vela en curso ensancha su cuerpo, de ahí el margen.
        if (y == null || abs(y - yCierre) > maxOf(6.0, velas.anchoCuerpo * 0.6)) rechazos += Rechazo.NO_ES_PRESENTE

        val cerradas = velas.velas.dropLast(1).map { aVela(it, escala) }
        val rangoMedio = atr(cerradas, minOf(14, cerradas.size.coerceAtLeast(1))).lastOrNull()
        if (rangoMedio == null || rangoMedio / escala.porPixel < ATR_MINIMO_PX) rechazos += Rechazo.POCA_PRECISION

        return base.copy(temporalidad = temporalidad, cerradas = cerradas, precisionPrecio = escala.porPixel * 1.5, precioActual = escala.precioActual)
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
