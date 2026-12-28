package com.fiboanalyzer.analisis

import kotlin.math.abs

/** Fibonacci va siempre primero. Las otras solo se consultan en los mercados donde él no puede trazar nada útil. */
enum class Estrategia(val texto: String, val base: String) {
    FIBONACCI("Fibonacci", "Fib"),
    MEDIAS("Medias móviles 9 y 21", "medias"),
    RANGO("Rebote en rango", "rango"),
}

/** Valores iniciales [P] de las estrategias complementarias. Sin validar: se revisarán en la fase 11. */
data class ParametrosComplementarias(
    val rapida: Int = 9,
    val lenta: Int = 21,
    val velasOrdenadas: Int = 5,
    val separacionMinimaAtr: Double = 0.2,
    val pendienteMinimaAtr: Double = 0.1,
    val alejamientoMaximoAtr: Double = 1.5,
    val velasRango: Int = 60,
    val margenZonaAtr: Double = 0.5,
    val alturaMinimaAtr: Double = 3.0,
    val rsiExtremo: Double = 45.0,
)

/** Media exponencial en cada vela; se inicia con la media simple de las primeras `n`. */
internal fun ema(v: List<Vela>, n: Int): List<Double?> {
    val salida = MutableList<Double?>(v.size) { null }
    if (v.size < n) return salida
    var m = v.take(n).sumOf { it.cierre } / n
    salida[n - 1] = m
    for (i in n until v.size) { m += (v[i].cierre - m) * 2 / (n + 1); salida[i] = m }
    return salida
}

/** Lo que concluye una estrategia: o `puntos` o el motivo por el que no aplica. */
internal class Propuesta(val puntos: Puntuacion?, val textos: List<String>, val motivo: String)

/** Todo está escrito en alcista. Para BAJAR se pasan velas y pivotes reflejados. */
internal class Complementarias(private val p: ParametrosComplementarias, private val margenSoporteAtr: Double) {
    private fun no(motivo: String) = Propuesta(null, emptyList(), motivo)

    /** Vela de confirmación en la última cerrada, sin otra que la contradiga. */
    private class Confirmacion(val patrones: List<Patron>, val rechazo: Boolean, val contraria: Boolean, val fondo: Double, val velas: Int)
    private fun confirmacion(v: List<Vela>, atr: Double, error: Double): Confirmacion? {
        val patrones = patronesAlcistas(v, atr, error); val rechazo = rechazoAlcista(v.last(), atr)
        if (patrones.isEmpty() && !rechazo) return null
        val n = patrones.maxOfOrNull { it.velas } ?: 1
        return Confirmacion(patrones, rechazo, patronesAlcistas(v.map { it.reflejada() }, atr, error).isNotEmpty(), v.takeLast(n).minOf { it.minimo }, n)
    }
    private fun volatilidad(v: List<Vela>, atr: Double, periodo: Int = 14): Int {
        val todos = atr(v, periodo).filterNotNull().sorted()
        return if (atr / todos[todos.size / 2] in 0.5..2.0) 5 else 0
    }
    private fun Confirmacion.textos(dir: Direccion) = patrones.map { it.nombre(dir) } + if (rechazo) listOf("Rechazo de la zona") else emptyList()

    /** Tendencia con medias: el precio retrocede hasta la zona entre las dos medias y una vela cerrada confirma que sigue. */
    fun medias(v: List<Vela>, piv: List<Pivote>, secuencias: Int, atr: Double, error: Double, dir: Direccion): Propuesta {
        val r = ema(v, p.rapida); val l = ema(v, p.lenta); val u = v.lastIndex
        val rapida = r[u]; val lenta = l[u]; val antes = l.getOrNull(u - p.velasOrdenadas)
        if (rapida == null || lenta == null || antes == null) return no("faltan velas")
        val separacion = (rapida - lenta) / atr; val pendiente = (lenta - antes) / atr
        if ((u - p.velasOrdenadas + 1..u).any { r[it]!! <= l[it]!! } || separacion < p.separacionMinimaAtr || pendiente < p.pendienteMinimaAtr)
            return no("no acompañan la tendencia")
        val c = v.last()
        if (c.cierre < lenta) return no("el precio perdió la media de 21")
        if (c.cierre - lenta > p.alejamientoMaximoAtr * atr) return no("el precio está lejos de las medias")
        val conf = confirmacion(v, atr, error) ?: return no("falta una vela de confirmación")
        if (conf.fondo > rapida) return no("el precio no ha retrocedido hasta las medias")
        if (c.cierre <= rapida) return no("el cierre no recupera la media de 9")
        if (conf.contraria) return no("velas contradictorias")
        val soporte = piv.count { it.indice <= u - conf.velas && abs(it.precio - conf.fondo) <= margenSoporteAtr * atr } >= 2
        val fuerza = rsi(v)
        val espacio = (piv.lastOrNull { it.esMaximo }?.precio ?: c.maximo) - c.cierre
        val puntos = Puntuacion(
            fibonacci = 15 + (if (separacion >= 0.5) 5 else 0) + (if (pendiente >= 0.3) 5 else 0),
            priceAction = if (conf.patrones.isNotEmpty() && conf.rechazo) 20 else 12,
            tendencia = if (secuencias >= 2) 15 else 9,
            estructura = if ((u - 9..u).all { val m = l[it]; m != null && v[it].cierre >= m }) 15 else 8,
            soporte = if (soporte) 10 else 0,
            indicadores = if (fuerza != null && fuerza in 50.0..70.0) 5 else 0,
            volatilidad = volatilidad(v, atr),
            reconocimiento = if (error <= 0.10 * atr) 5 else 0,
            penalizaciones = buildList {
                if (espacio < atr) add("Poco espacio hasta el extremo anterior" to -10)
                if (error > 0.15 * atr) add("Lectura poco precisa" to -10)
            },
        )
        val textos = conf.textos(dir) + "Apoyo en las medias" + if (soporte) listOf(if (dir == Direccion.ALCISTA) "Soporte coincidente" else "Resistencia coincidente") else emptyList()
        return Propuesta(puntos, textos, "")
    }

    /** Rango: solo interesa el extremo, con reacciones previas en los dos lados. El centro se descarta. */
    fun rango(v: List<Vela>, piv: List<Pivote>, atr: Double, error: Double, dir: Direccion): Propuesta {
        val u = v.lastIndex; val desde = maxOf(0, u + 1 - p.velasRango); val margen = p.margenZonaAtr * atr
        val recientes = piv.filter { it.indice >= desde }
        val techo = recientes.filter { it.esMaximo }.maxOfOrNull { it.precio } ?: return no("no hay un rango claro")
        val suelo = recientes.filter { !it.esMaximo }.minOfOrNull { it.precio } ?: return no("no hay un rango claro")
        val conf = confirmacion(v, atr, error)
        val previos = recientes.filter { it.indice <= u - (conf?.velas ?: 1) }
        val arriba = previos.count { it.esMaximo && techo - it.precio <= margen }
        val abajo = previos.count { !it.esMaximo && it.precio - suelo <= margen }
        if (arriba < 2 || abajo < 2 || techo - suelo < p.alturaMinimaAtr * atr) return no("no hay un rango claro")
        val c = v.last()
        if (c.cierre < suelo) return no("el precio salió del rango")
        val fondo = conf?.fondo ?: c.minimo
        if (fondo > suelo + margen) return no("el precio no está en un extremo")
        if (conf == null) return no("falta una vela de confirmación")
        if (conf.contraria) return no("velas contradictorias")
        // Llegar al extremo con una media muy inclinada suele ser una ruptura, no un rebote.
        val l = ema(v, p.lenta); val hoy = l[u]; val antes = l.getOrNull(u - 5)
        if (hoy == null || antes == null) return no("faltan velas")
        val pendiente = (hoy - antes) / atr
        if (pendiente < -0.5) return no("llega con demasiada fuerza")
        val fuerza = rsi(v)
        if (fuerza == null || fuerza > p.rsiExtremo) return no("el RSI no acompaña")
        val puntos = Puntuacion(
            fibonacci = 15 + (if (abajo >= 3) 5 else 0) + (if (techo - suelo >= 5 * atr) 5 else 0),
            priceAction = if (conf.patrones.isNotEmpty() && conf.rechazo) 20 else 12,
            tendencia = if (abs(pendiente) <= 0.25) 15 else 9,
            // Falsa ruptura: sale del rango y vuelve a cerrar dentro.
            estructura = if (conf.fondo < suelo) 15 else 8,
            soporte = 10,
            indicadores = if (fuerza <= 35) 5 else 3,
            volatilidad = volatilidad(v, atr),
            reconocimiento = if (error <= 0.10 * atr) 5 else 0,
            penalizaciones = buildList {
                if ((techo + suelo) / 2 - c.cierre < atr) add("Poco espacio hasta el centro del rango" to -10)
                if (error > 0.15 * atr) add("Lectura poco precisa" to -10)
            },
        )
        val textos = conf.textos(dir) + (if (dir == Direccion.ALCISTA) "Suelo del rango" else "Techo del rango") + if (conf.fondo < suelo) listOf("Falsa ruptura") else emptyList()
        return Propuesta(puntos, textos, "")
    }
}
