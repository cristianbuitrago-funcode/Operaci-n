package com.fiboanalyzer.analisis

import kotlin.math.abs

/** Patrones del informe aprobado. El doji no figura: es indecisión y no da dirección. */
enum class Patron(val alza: String, val baja: String, val velas: Int) {
    ENVOLVENTE("Envolvente alcista", "Envolvente bajista", 2),
    PIN_BAR("Martillo", "Estrella fugaz", 1),
    ESTRELLA("Estrella del amanecer", "Estrella del atardecer", 3),
    PENETRACION("Perforación", "Nube oscura", 2),
    HARAMI("Harami alcista", "Harami bajista", 2),
    TRES_VELAS("Tres soldados", "Tres cuervos", 3);

    fun nombre(d: Direccion) = if (d == Direccion.ALCISTA) alza else baja
}

private val Vela.cuerpo get() = abs(cierre - apertura)

/**
 * Patrones ALCISTAS que se completan en la última vela cerrada. Para los bajistas se pasan velas reflejadas.
 * `error`: imprecisión de lectura de un precio; evita exigir igualdades exactas.
 */
internal fun patronesAlcistas(v: List<Vela>, atr: Double, error: Double): List<Patron> {
    if (v.size < 3 || atr <= 0) return emptyList()
    val (a, b, c) = v.takeLast(3)
    val hueco = maxOf(error, 0.02 * atr) // Diferencia despreciable entre un cierre y la apertura siguiente.
    // Una vela diminuta cumple cualquier proporción por azar.
    val visible = c.rango >= 0.5 * atr
    val grande = { x: Vela -> x.cuerpo >= 0.5 * atr }
    val mediaA = (a.apertura + a.cierre) / 2; val mediaB = (b.apertura + b.cierre) / 2
    return buildList {
        if (b.bajista && c.alcista && b.cuerpo >= 0.1 * atr && c.cuerpo > b.cuerpo && c.cuerpo >= 0.3 * atr &&
            c.apertura <= b.cierre + hueco && c.cierre >= b.apertura) add(Patron.ENVOLVENTE)
        val abajo = minOf(c.apertura, c.cierre) - c.minimo; val arriba = c.maximo - maxOf(c.apertura, c.cierre)
        // Con un cuerpo menor del 10 % del rango es un doji.
        if (visible && c.cuerpo >= 0.1 * c.rango && abajo >= 2 * c.cuerpo && arriba <= abajo / 3) add(Patron.PIN_BAR)
        if (a.bajista && grande(a) && b.cuerpo <= a.cuerpo / 2 && maxOf(b.apertura, b.cierre) <= mediaA && c.alcista && c.cierre >= mediaA) add(Patron.ESTRELLA)
        if (b.bajista && grande(b) && c.alcista && c.apertura <= b.cierre + hueco && c.cierre > mediaB && c.cierre < b.apertura) add(Patron.PENETRACION)
        if (b.bajista && grande(b) && c.alcista && c.cuerpo >= 0.1 * atr && c.cuerpo <= b.cuerpo / 2 && c.maximo <= b.maximo && c.minimo >= b.minimo) add(Patron.HARAMI)
        if (listOf(a, b, c).all { it.alcista && grande(it) } && b.cierre > a.cierre && c.cierre > b.cierre) add(Patron.TRES_VELAS)
    }
}

/** Rechazo claro: mecha inferior amplia y cierre en el tercio superior de la vela. */
internal fun rechazoAlcista(c: Vela, atr: Double) = c.rango >= 0.5 * atr &&
    minOf(c.apertura, c.cierre) - c.minimo >= c.rango / 3 && c.maximo - c.cierre <= c.rango / 3

/** Media simple de los últimos `n` cierres, terminando `atras` velas antes de la última. */
internal fun media(v: List<Vela>, n: Int, atras: Int = 0): Double? =
    if (v.size < n + atras) null else v.subList(v.size - n - atras, v.size - atras).sumOf { it.cierre } / n

/** RSI de Wilder en la última vela. */
internal fun rsi(v: List<Vela>, n: Int = 14): Double? {
    if (v.size <= n) return null
    var g = 0.0; var p = 0.0
    for (i in 1 until v.size) {
        val d = v[i].cierre - v[i - 1].cierre
        val gi = maxOf(d, 0.0); val pi = maxOf(-d, 0.0)
        if (i <= n) { g += gi / n; p += pi / n } else { g = (g * (n - 1) + gi) / n; p = (p * (n - 1) + pi) / n }
    }
    return if (g + p == 0.0) 50.0 else 100 * g / (g + p)
}
