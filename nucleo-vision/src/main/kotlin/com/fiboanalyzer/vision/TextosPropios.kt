package com.fiboanalyzer.vision

/**
 * Con captura de pantalla completa, el semáforo sale en la imagen y muestra la cuenta y el activo.
 * Si se leyera, la app se confirmaría a sí misma: por eso se descarta todo lo que cae en su zona.
 */
object TextosPropios {
    /** Varias marcas: basta con que el lector reconozca una. */
    private val MARCAS = listOf("FIBO", "ANALYZER", "NO OPERAR", "SIN VALIDAR", "NO PROBABILIDAD")

    fun hay(textos: List<Texto>) = textos.any { t -> MARCAS.any { t.valor.contains(it, ignoreCase = true) } }

    fun quitar(textos: List<Texto>, dentro: (x: Int, y: Int) -> Boolean) =
        if (hay(textos)) textos.filterNot { dentro(it.caja.cx.toInt(), it.caja.cy.toInt()) } else textos
}
