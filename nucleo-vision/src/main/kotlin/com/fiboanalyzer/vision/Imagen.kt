package com.fiboanalyzer.vision

/** Imagen ARGB en memoria. No depende de Android, así que se puede probar en un ordenador. */
class Imagen(val ancho: Int, val alto: Int, val pixeles: IntArray) {
    init { require(ancho > 0 && alto > 0 && pixeles.size >= ancho * alto) { "Imagen no válida" } }

    operator fun get(x: Int, y: Int) = pixeles[y * ancho + x]

    /** Parte negra de la imagen, de 0 a 1. Una pantalla protegida (FLAG_SECURE) llega negra. Se muestrea una rejilla. */
    fun parteNegra(): Double {
        var negros = 0; var total = 0
        for (y in 0 until alto step maxOf(1, alto / 64)) for (x in 0 until ancho step maxOf(1, ancho / 64)) {
            val p = this[x, y]; total++
            if (rojo(p) <= 8 && verde(p) <= 8 && azul(p) <= 8) negros++
        }
        return negros.toDouble() / total
    }
}

internal fun rojo(p: Int) = p shr 16 and 255
internal fun verde(p: Int) = p shr 8 and 255
internal fun azul(p: Int) = p and 255

data class Rect(val x0: Int, val y0: Int, val x1: Int, val y1: Int) {
    val cx get() = (x0 + x1) / 2.0
    val cy get() = (y0 + y1) / 2.0
    val alto get() = y1 - y0
    val ancho get() = x1 - x0
}

/** Texto reconocido en pantalla con su posición. En Android lo entrega ML Kit. */
data class Texto(val valor: String, val caja: Rect)

internal const val NADA: Byte = 0
internal const val SUBE: Byte = 1
internal const val BAJA: Byte = 2

/**
 * Color de vela. Referencia: gráficos publicados por IQ Option (verde 44,172,64; rojo 219,74,49;
 * azul 0,176,232 en gráficos antiguos). El naranja de las medias (240,112,0) queda fuera.
 */
internal fun clase(p: Int): Byte {
    val r = rojo(p); val g = verde(p); val b = azul(p)
    val max = maxOf(r, g, b); val min = minOf(r, g, b)
    val d = max - min
    if (max < 75 || d * 100 < max * 45) return NADA
    val tono = when (max) {
        r -> 60.0 * (g - b) / d
        g -> 120 + 60.0 * (b - r) / d
        else -> 240 + 60.0 * (r - g) / d
    }
    return when {
        tono in 100.0..165.0 || tono in 185.0..205.0 -> SUBE
        tono in -12.0..20.0 -> BAJA
        else -> NADA
    }
}
