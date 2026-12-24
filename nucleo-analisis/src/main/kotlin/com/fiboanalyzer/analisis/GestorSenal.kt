package com.fiboanalyzer.analisis

import kotlin.math.abs

/** Señal vigente. `clave` identifica activo y temporalidad; `contexto` añade vencimiento y tipo de opción. */
data class Senal(val id: Int, val accion: Accion, val decision: Decision, val contexto: String, val precio: Double, val nacioMs: Long, val caducaMs: Long)

enum class Fin(val texto: String) {
    VELA("La señal caducó al cerrar otra vela"),
    TIEMPO("La señal caducó"),
    PRECIO("El precio se alejó: señal caducada"),
    CONTEXTO("Cambió el gráfico: señal anulada"),
}

/** No es seguro entre hilos: quien lo use debe sincronizarlo. Como máximo una señal por impulso, y solo mientras siga vigente. No emite avisos intermedios. */
class GestorSenal(private val alejamientoAtr: Double = 0.25) {
    private class Usado(val clave: String, val d: Direccion, val a: Double, val b: Double)
    private val usados = ArrayDeque<Usado>()
    private var siguiente = 1
    var vigente: Senal? = null; private set
    var ultimoFin: Fin? = null; private set

    /** Una vez por vela cerrada. Devuelve la decisión ya corregida si el impulso se había usado. */
    fun nuevaVela(d: Decision, clave: String, contexto: String, e: Entorno, ahoraMs: Long, precio: Double): Decision {
        if (vigente != null) terminar(Fin.VELA)
        val i = d.fibonacci.impulso
        if (d.accion == Accion.NO_OPERAR || i == null) return d
        val margen = maxOf(4 * e.errorPrecio, i.tamano * 0.01)
        if (usados.any { it.clave == clave && it.d == i.direccion && abs(it.a - i.precioA) <= margen && abs(it.b - i.precioB) <= margen })
            return d.copy(accion = Accion.NO_OPERAR, bloqueos = listOf(Bloqueo.IMPULSO_USADO))
        usados += Usado(clave, i.direccion, i.precioA, i.precioB)
        if (usados.size > 200) usados.removeFirst()
        ultimoFin = null
        // Con hora fija, la compra se cierra antes de vencer: la señal no puede durar más que ese margen.
        val vida = if (e.horaFija) minOf(e.temporalidadSeg, e.vencimientoSeg - 30) else e.temporalidadSeg
        vigente = Senal(siguiente++, d.accion, d, contexto, precio, ahoraMs, ahoraMs + vida * 1000L)
        return d
    }

    /** Con cada imagen. `contexto` o `precio` null: no se pudieron leer y no prueban ningún cambio. */
    fun revisar(contexto: String?, precio: Double?, ahoraMs: Long): Senal? {
        val s = vigente ?: return null
        val atr = s.decision.fibonacci.atrActual ?: 0.0
        when {
            contexto != null && contexto != s.contexto -> terminar(Fin.CONTEXTO)
            ahoraMs >= s.caducaMs -> terminar(Fin.TIEMPO)
            precio != null && abs(precio - s.precio) > alejamientoAtr * atr -> terminar(Fin.PRECIO)
        }
        return vigente
    }

    private fun terminar(f: Fin) { vigente = null; ultimoFin = f }
}
