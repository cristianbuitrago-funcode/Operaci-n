package com.fiboanalyzer.vision

import com.fiboanalyzer.analisis.Vela
import kotlin.math.abs

/**
 * Estado confirmado del gráfico tras varias imágenes. `serie` solo contiene velas cerradas.
 * `dudosa`: la última imagen no se pudo leer y `lectura` es la anterior; mientras dure no debe mostrarse ninguna señal.
 */
data class EstadoGrafico(val lectura: LecturaGrafico, val serie: List<Vela>, val velaNueva: Boolean, val contextoCambio: Boolean, val dudosa: Boolean = false)

/**
 * Exige varias imágenes iguales y une las velas que van saliendo de la pantalla.
 * Una imagen suelta ilegible no borra lo confirmado; una incoherencia repetida sí: es preferible esperar a mezclar dos gráficos.
 */
class Seguimiento(private val consenso: Int = 3, private val maximo: Int = 300, private val fallosAdmitidos: Int = 2) {
    private var contexto: Contexto? = null
    private var candidato: Contexto? = null
    /** Contexto al que pertenece `serie`; sobrevive a los cambios que no afectan a las velas. */
    private var dueno: Contexto? = null
    private var sospecha: Contexto? = null
    private var repeticiones = 0
    private var fallos = 0
    private var ultima: LecturaGrafico? = null
    private var serie: List<Vela> = emptyList()
    private var pendiente: List<Vela>? = null
    private var vecesPendiente = 0

    fun reiniciar() {
        contexto = null; dueno = null; candidato = null; sospecha = null; repeticiones = 0; fallos = 0; ultima = null
        serie = emptyList(); pendiente = null; vecesPendiente = 0
    }

    fun procesar(leida: LecturaGrafico): EstadoGrafico {
        // El rótulo del tipo de opción es pequeño y a veces no se lee: no haberlo visto no es un cambio.
        val l = if (leida.tipo == TipoOpcion.DESCONOCIDO) leida.copy(tipo = dueno?.tipo ?: leida.tipo) else leida
        val c = l.contexto
        // Un contexto distinto y legible anula la señal en la primera imagen, sin esperar al consenso.
        val cambio = c != null && contexto != null && c != contexto
        if (c != null && dueno?.mismasVelas(c) == false) {
            // Un nombre mal leído una sola vez no borra las velas; repetido, sí.
            if (sospecha != c) { sospecha = c; return EstadoGrafico(l.copy(rechazos = l.rechazos.ifEmpty { listOf(Rechazo.SIN_CONSENSO) }), emptyList(), false, true) }
            reiniciar()
        } else if (cambio) { contexto = null; candidato = null; repeticiones = 0; ultima = null }
        if (c != null) sospecha = null
        // Una vela plana bajo la línea de precio parte la lectura. Un trozo corto solo sirve para confirmar lo que ya había.
        val trozo = l.valida && c == contexto && serie.size >= SOLAPE && l.cerradas.size < SOLAPE
        val confirma = trozo && l.cerradas.size >= 3 && iguales(serie.takeLast(l.cerradas.size), l.cerradas, l.precisionPrecio)
        if (!l.valida || c == null || trozo && !confirma) {
            val previa = ultima
            if (previa != null && Rechazo.IMAGEN_NEGRA !in l.rechazos && ++fallos <= fallosAdmitidos) return EstadoGrafico(previa, serie, false, cambio, dudosa = true)
            repeticiones = 0; candidato = null; ultima = null
            return EstadoGrafico(if (trozo) l.copy(rechazos = listOf(Rechazo.SIN_CONSENSO)) else l, serie, false, cambio)
        }
        fallos = 0
        if (confirma) { ultima = l; return EstadoGrafico(l, serie, false, cambio) }

        if (c == candidato) repeticiones++ else { candidato = c; repeticiones = 1 }
        if (repeticiones < consenso) return EstadoGrafico(l.copy(rechazos = listOf(Rechazo.SIN_CONSENSO)), serie, false, cambio)
        contexto = c
        dueno = c

        val tol = l.precisionPrecio
        val unida = if (serie.isEmpty()) null else unir(serie, l.cerradas, tol)
        if (unida != null && unida.last() === serie.last()) { // Las mismas velas: nada que confirmar.
            pendiente = null; serie = repasar(unida, l).takeLast(maximo); ultima = l
            return EstadoGrafico(l, serie, false, cambio)
        }
        // Una vela nueva se confirma en dos imágenes: evita leer a medias el instante del cierre.
        val p = pendiente
        if (p != null && mismoFinal(p, l.cerradas, tol)) vecesPendiente++ else { pendiente = l.cerradas; vecesPendiente = 1 }
        if (vecesPendiente < 2) {
            // Si encaja con lo confirmado, solo falta esa vela y el gráfico sigue siendo válido.
            if (unida != null) return EstadoGrafico(l, serie, false, cambio)
            // No encaja: puede ser una sola imagen mal leída. Se queda en duda, sin señal, hasta ver la siguiente.
            ultima?.let { return EstadoGrafico(it, serie, false, cambio, dudosa = true) }
            return EstadoGrafico(l.copy(rechazos = listOf(Rechazo.SIN_CONSENSO)), serie, false, cambio)
        }
        pendiente = null
        serie = unida?.takeLast(maximo) ?: l.cerradas
        ultima = l
        return EstadoGrafico(l, serie, serie.isNotEmpty(), cambio)
    }

    /** Vuelve a medir las velas que la línea de precio ya no toca: al cerrar, esa línea tapaba justo el borde de su cuerpo. */
    private fun repasar(s: List<Vela>, l: LecturaGrafico): List<Vela> {
        val p = l.precioActual ?: return s
        // Una lectura con una vela de atraso no está alineada: repasarla mezclaría velas distintas.
        if (!iguales(s.takeLast(l.cerradas.size), l.cerradas.takeLast(s.size), l.precisionPrecio)) return s
        val n = minOf(s.size, l.cerradas.size); val limpio = 4 * l.precisionPrecio
        return s.dropLast(n) + s.takeLast(n).zip(l.cerradas.takeLast(n)) { vieja, v ->
            if (listOf(v.apertura, v.maximo, v.minimo, v.cierre).all { abs(it - p) > limpio } && igual(vieja, v, 2 * l.precisionPrecio)) v else vieja
        }
    }

    companion object {
        /** Velas que deben coincidir para unir dos lecturas. */
        private const val SOLAPE = 8
        private fun igual(a: Vela, b: Vela, t: Double) = abs(a.apertura - b.apertura) <= 2 * t && abs(a.maximo - b.maximo) <= 2 * t &&
            abs(a.minimo - b.minimo) <= 2 * t && abs(a.cierre - b.cierre) <= 2 * t
        /** La línea de precio tapa unos píxeles del borde de alguna vela al pasar: se admite en pocas y por poco. */
        private fun iguales(a: List<Vela>, b: List<Vela>, t: Double): Boolean {
            val distintas = a.indices.filterNot { igual(a[it], b[it], t) }
            return distintas.size * 8 <= a.size && distintas.all { igual(a[it], b[it], 2 * t) }
        }
        /** La primera vela visible cambia al desplazarse el gráfico: cuenta el final común. */
        private fun mismoFinal(a: List<Vela>, b: List<Vela>, t: Double): Boolean {
            val n = minOf(a.size, b.size)
            return n >= minOf(SOLAPE, maxOf(a.size, b.size)) && iguales(a.takeLast(n), b.takeLast(n), t)
        }

        /** Une por solape. Null si no hay un único encaje claro de al menos 8 velas. */
        internal fun unir(vieja: List<Vela>, nueva: List<Vela>, tol: Double): List<Vela>? {
            if (vieja.isEmpty()) return nueva
            // Mientras la vela en curso no tiene cuerpo puede no verse, y la lectura llega una vela atrasada.
            val m = minOf(nueva.size, vieja.size - 1)
            if (m >= SOLAPE && iguales(vieja.dropLast(1).takeLast(m), nueva.takeLast(m), tol) && !iguales(vieja.takeLast(m), nueva.takeLast(m), tol)) return vieja
            // `d`: velas nuevas que se añaden al final de la serie.
            val encajes = (0..minOf(5, nueva.size)).filter { d ->
                val n = minOf(nueva.size - d, vieja.size)
                n >= SOLAPE && iguales(vieja.takeLast(n), nueva.dropLast(d).takeLast(n), tol)
            }
            val d = encajes.singleOrNull() ?: return null
            // Una lectura más larga que lo guardado también aporta las velas antiguas que faltaban.
            return nueva.dropLast(d).dropLast(minOf(nueva.size - d, vieja.size)) + vieja + nueva.takeLast(d)
        }
    }
}
