package com.fiboanalyzer.analisis

/** Máximo o mínimo relevante. `confirmadoEn` es la vela con cuyo cierre se pudo conocer. */
data class Pivote(val indice: Int, val precio: Double, val esMaximo: Boolean, val confirmadoEn: Int)

enum class Tendencia { ALCISTA, BAJISTA, LATERAL }

/** `secuencias`: cuántas veces seguidas se repite HH+HL (o LH+LL). */
data class Estructura(val pivotes: List<Pivote>, val tendencia: Tendencia, val secuencias: Int)

/**
 * Pivotes con la regla de tres velas, alternados y separados por al menos `minimoAtr` ATR.
 * Un pivote en `i` necesita el cierre de `i + 1`: no se mira más adelante.
 */
fun buscarPivotes(velas: List<Vela>, atr: List<Double?>, minimoAtr: Double): List<Pivote> {
    val lista = mutableListOf<Pivote>()
    for (i in 1 until velas.size - 1) {
        val a = atr[i + 1] ?: continue
        val (izq, v, der) = Triple(velas[i - 1], velas[i], velas[i + 1])
        // ">=" a la izquierda acepta máximos dobles contiguos y elige el último, sin duplicarlo.
        val esMax = v.maximo >= izq.maximo && v.maximo > der.maximo
        val esMin = v.minimo <= izq.minimo && v.minimo < der.minimo
        val nuevos = buildList {
            if (esMax) add(Pivote(i, v.maximo, true, i + 1))
            if (esMin) add(Pivote(i, v.minimo, false, i + 1))
        }
        // Con ambos en la misma vela no se sabe cuál ocurrió antes: primero se prolonga el tramo actual.
        for (p in nuevos.sortedBy { it.esMaximo != lista.lastOrNull()?.esMaximo }) {
            val u = lista.lastOrNull()
            when {
                u == null -> lista += p
                u.esMaximo == p.esMaximo ->
                    if (if (p.esMaximo) p.precio >= u.precio else p.precio <= u.precio) lista[lista.lastIndex] = p
                u.indice == p.indice -> Unit
                (if (p.esMaximo) p.precio - u.precio else u.precio - p.precio) >= minimoAtr * a -> lista += p
            }
        }
    }
    return lista
}

fun clasificar(pivotes: List<Pivote>): Estructura {
    val maximos = pivotes.filter { it.esMaximo }.map { it.precio }
    val minimos = pivotes.filter { !it.esMaximo }.map { it.precio }
    val alza = minOf(racha(maximos) { a, b -> b > a }, racha(minimos) { a, b -> b > a })
    val baja = minOf(racha(maximos) { a, b -> b < a }, racha(minimos) { a, b -> b < a })
    return when {
        alza > 0 -> Estructura(pivotes, Tendencia.ALCISTA, alza)
        baja > 0 -> Estructura(pivotes, Tendencia.BAJISTA, baja)
        else -> Estructura(pivotes, Tendencia.LATERAL, 0)
    }
}

private fun racha(valores: List<Double>, cumple: (Double, Double) -> Boolean): Int {
    var n = 0
    for (i in valores.lastIndex downTo 1) if (cumple(valores[i - 1], valores[i])) n++ else break
    return n
}
