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
    private class Emitida(val clave: String, val accion: Accion, val ms: Long)
    private val emitidas = ArrayDeque<Emitida>()
    private var siguiente = 1
    var vigente: Senal? = null; private set
    var ultimoFin: Fin? = null; private set

    /** Una vez por vela cerrada. Devuelve la decisión ya corregida si el impulso se había usado. */
    fun nuevaVela(d: Decision, clave: String, contexto: String, e: Entorno, ahoraMs: Long, precio: Double): Decision {
        if (vigente != null) terminar(Fin.VELA)
        val i = d.fibonacci.impulso
        if (d.accion == Accion.NO_OPERAR) return d
        val duracion = e.temporalidadSeg * 1000L
        if (d.estrategia == Estrategia.FIBONACCI) {
            if (i == null) return d.copy(accion = Accion.NO_OPERAR, bloqueos = listOf(Bloqueo.SIN_IMPULSO))
            val margen = maxOf(4 * e.errorPrecio, i.tamano * 0.01)
            if (usados.any { it.clave == clave && it.d == i.direccion && abs(it.a - i.precioA) <= margen && abs(it.b - i.precioB) <= margen })
                return d.copy(accion = Accion.NO_OPERAR, bloqueos = listOf(Bloqueo.IMPULSO_USADO))
            usados += Usado(clave, i.direccion, i.precioA, i.precioB)
            if (usados.size > 200) usados.removeFirst()
        // Sin un impulso que identifique el movimiento, no se repite dirección durante diez velas.
        } else if (emitidas.any { it.clave == clave && it.accion == d.accion && ahoraMs - it.ms < PAUSA_VELAS * duracion })
            return d.copy(accion = Accion.NO_OPERAR, bloqueos = listOf(Bloqueo.SENAL_RECIENTE))
        emitidas += Emitida(clave, d.accion, ahoraMs)
        if (emitidas.size > 200) emitidas.removeFirst()
        ultimoFin = null
        // Con hora fija, la compra se cierra antes de vencer: la señal no puede durar más que ese margen.
        // Las velas cierran en múltiplos exactos de su duración (10:31:00, 10:32:00…).
        val cierre = (ahoraMs / duracion + 1) * duracion
        val caduca = if (e.horaFija) minOf(cierre, ahoraMs + (e.vencimientoSeg - 30) * 1000L) else cierre
        vigente = Senal(siguiente++, d.accion, d, contexto, precio, ahoraMs, caduca)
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

    private companion object { const val PAUSA_VELAS = 10 }

    private fun terminar(f: Fin) { vigente = null; ultimoFin = f }
}
