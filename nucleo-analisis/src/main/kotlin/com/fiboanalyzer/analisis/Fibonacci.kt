package com.fiboanalyzer.analisis

import kotlin.math.abs

/**
 * Impulso A→B. El trazado queda fijo: depende solo de los dos pivotes y del ATR al confirmarse B.
 * `inicio` y `fin` son índices dentro de la serie recibida.
 */
data class Impulso(
    val direccion: Direccion,
    val inicio: Int,
    val fin: Int,
    val precioA: Double,
    val precioB: Double,
    val atrAlConfirmar: Double,
    val velasAFavor: Double,
    /** Cuánto superó el mejor cierre del tramo al extremo anterior, en ATR. */
    val rupturaAtr: Double = 0.0,
) {
    val tamano get() = abs(precioB - precioA)

    /** Precio del retroceso `r` (0,5 = 50 %). Con r > 1 queda más allá del origen. */
    fun retroceso(r: Double) = precioB - r * (precioB - precioA)

    /** Extensión medida desde A: 1,272 y 1,618 quedan más allá de B. */
    fun extension(e: Double) = precioA + e * (precioB - precioA)

    /** Profundidad del precio: 0 en B y 1 en A. Negativa si supera B. */
    fun profundidad(precio: Double) = (precioB - precio) / (precioB - precioA)
}

enum class ZonaFib(val texto: String) {
    SIN_RETROCESO("Todavía sin retroceso suficiente"),
    SOLO_INFORMATIVA("23,6 %: solo informativa"),
    NIVEL_38("38,2 %: exige tendencia fuerte y dos confluencias"),
    PRINCIPAL("50–61,8 %: zona principal"),
    PROFUNDA("61,8–78,6 %: exige confirmación más estricta"),
    LIMITE("78,6–100 %: sin señal nueva"),
    INTERMEDIA("Entre niveles: sin zona válida"),
    INVALIDADA("Más del 100 %: estructura invalidada");

    /** Solo indica que la zona PUEDE continuar a las confirmaciones; no es una señal. */
    val admiteConfirmacion get() = this == NIVEL_38 || this == PRINCIPAL || this == PROFUNDA
}

/** Motivos de NO OPERAR. Los códigos son los del informe aprobado. */
enum class Bloqueo(val codigo: String, val texto: String) {
    POCAS_VELAS("V07", "Faltan velas legibles"),
    SIN_IMPULSO("V08", "No hay un impulso claro para trazar Fibonacci"),
    MAS_ALLA_100("V09", "El precio pasó el 100 % del impulso"),
    LATERAL("V10", "Mercado sin tendencia definida"),
    TARDIO("V12", "El precio ya se alejó de la zona"),
    VELA_ANOMALA("V13", "Última vela anormalmente grande"),
    FUERA_DE_ZONA("ZONA", "El retroceso no está en una zona válida"),
    SIN_CONFIRMACION("V11", "Precio en zona, pero sin vela de confirmación"),
    CONTRADICCION("V14", "Señales contradictorias"),
    NOTICIA("V15", "Pausa por noticia marcada por ti"),
    VENCIMIENTO("V04", "Vencimiento fuera de los acordados"),
    EXIGENCIA_38("ZONA", "38,2 %: faltan tendencia fuerte o confluencias"),
    EXIGENCIA_PROFUNDA("ZONA", "Zona profunda: falta confirmación más clara"),
    PUNTUACION("PUNTOS", "Calidad técnica insuficiente"),
    IMPULSO_USADO("UNA", "Ya hubo una señal en este impulso"),
    SENAL_RECIENTE("UNA", "Ya hubo una señal parecida hace poco"),
}

data class AnalisisFibonacci(
    val velasUsadas: Int,
    val bloqueos: List<Bloqueo>,
    val estructura: Estructura? = null,
    val impulso: Impulso? = null,
    val atrActual: Double? = null,
    /** Profundidad del cierre y del extremo de la última vela cerrada. */
    val profundidadCierre: Double? = null,
    val profundidadExtremo: Double? = null,
    val zona: ZonaFib? = null,
) {
    /** Hay una zona Fibonacci utilizable. NO equivale a SUBIR ni BAJAR. */
    val zonaUtilizable get() = bloqueos.isEmpty() && zona?.admiteConfirmacion == true
}

val NIVELES_RETROCESO = listOf(0.236, 0.382, 0.5, 0.618, 0.786, 1.0)
val NIVELES_EXTENSION = listOf(1.272, 1.618)

/** Analiza una serie de velas CERRADAS, de la más antigua a la más reciente. */
class MotorFibonacci(private val p: ParametrosFibonacci = ParametrosFibonacci()) {

    fun analizar(velas: List<Vela>): AnalisisFibonacci {
        if (velas.size < p.velasMinimas) return AnalisisFibonacci(velas.size, listOf(Bloqueo.POCAS_VELAS))
        val atr = atr(velas, p.periodoAtr)
        val atrActual = atr.last() ?: return AnalisisFibonacci(velas.size, listOf(Bloqueo.POCAS_VELAS))
        if (atrActual <= 0.0) return AnalisisFibonacci(velas.size, listOf(Bloqueo.LATERAL))

        val estructura = clasificar(buscarPivotes(velas, atr, p.oscilacionMinimaAtr))
        val base = AnalisisFibonacci(velas.size, emptyList(), estructura, atrActual = atrActual)
        // Se compara con el ATR anterior para que la propia vela grande no eleve su umbral.
        val atrPrevio = atr[velas.lastIndex - 1] ?: atrActual
        val anomala = if (velas.last().rango > p.velaAnomalaAtr * atrPrevio) listOf(Bloqueo.VELA_ANOMALA) else emptyList()

        if (estructura.tendencia == Tendencia.LATERAL) return base.copy(bloqueos = listOf(Bloqueo.LATERAL) + anomala)

        // Un mercado bajista se analiza reflejado y luego se devuelve a precios reales.
        val bajista = estructura.tendencia == Tendencia.BAJISTA
        val vs = if (bajista) velas.map { it.reflejada() } else velas
        val ps = if (bajista) estructura.pivotes.map { it.copy(precio = -it.precio, esMaximo = !it.esMaximo) } else estructura.pivotes
        val impulso = buscarImpulso(vs, ps, atr)
            ?: return base.copy(bloqueos = listOf(Bloqueo.SIN_IMPULSO) + anomala)

        val ultima = vs.last()
        val cierre = impulso.profundidad(ultima.cierre)
        val extremo = impulso.profundidad(ultima.minimo)
        val tolerancia = p.toleranciaZonaAtr * atrActual / impulso.tamano
        val rota = (impulso.fin + 1..vs.lastIndex).any { vs[it].minimo < impulso.precioA }

        val zonaExtremo = clasificarZona(extremo, tolerancia)
        val zonaCierre = clasificarZona(cierre, tolerancia)
        // Cuenta la zona tocada, salvo que el cierre haya quedado más profundo o en una zona no válida por debajo.
        val zona = when {
            rota -> ZonaFib.INVALIDADA
            zonaExtremo.admiteConfirmacion -> zonaExtremo
            zonaCierre.admiteConfirmacion && zonaExtremo != ZonaFib.LIMITE -> zonaCierre
            else -> zonaExtremo
        }
        // Tarde: tras tocar una zona válida, el cierre ya está a más de 1 ATR por encima de ella.
        val masProfundo = (impulso.fin + 1..vs.lastIndex).maxOfOrNull { impulso.profundidad(vs[it].minimo) } ?: 0.0
        val borde = when (clasificarZona(masProfundo, tolerancia)) {
            ZonaFib.PRINCIPAL, ZonaFib.PROFUNDA, ZonaFib.LIMITE -> 0.5
            ZonaFib.NIVEL_38 -> 0.382
            ZonaFib.INTERMEDIA -> if (masProfundo > 0.382) 0.382 else null
            else -> null
        }
        val tardio = borde != null && (borde - cierre) * impulso.tamano > p.alejamientoMaximoAtr * atrActual

        val bloqueos = buildList {
            if (rota) add(Bloqueo.MAS_ALLA_100)
            else if (tardio) add(Bloqueo.TARDIO)
            else if (!zona.admiteConfirmacion) add(Bloqueo.FUERA_DE_ZONA)
            addAll(anomala)
        }
        val real = if (!bajista) impulso else impulso.copy(
            direccion = Direccion.BAJISTA, precioA = -impulso.precioA, precioB = -impulso.precioB)
        return base.copy(bloqueos = bloqueos, impulso = real, profundidadCierre = cierre,
            profundidadExtremo = extremo, zona = zona)
    }

    /** Último tramo mínimo→máximo que rompió con CIERRE el máximo anterior. Trabaja siempre en alcista. */
    private fun buscarImpulso(velas: List<Vela>, pivotes: List<Pivote>, atr: List<Double?>): Impulso? {
        for (k in pivotes.lastIndex downTo 2) {
            val b = pivotes[k]
            if (!b.esMaximo) continue
            // Si después se superó B, el trazado viejo ya no describe el movimiento actual.
            if ((b.indice + 1..velas.lastIndex).any { velas[it].maximo > b.precio }) return null
            val a = pivotes[k - 1]
            val maximoPrevio = pivotes[k - 2]
            val tramo = a.indice + 1..b.indice
            val atrB = atr[b.confirmadoEn] ?: continue
            val aFavor = tramo.count { velas[it].alcista }.toDouble() / tramo.count()
            val ruptura = tramo.maxOf { velas[it].cierre } - maximoPrevio.precio
            val rompio = ruptura > 0
            if (rompio && b.precio - a.precio >= p.impulsoMinimoAtr * atrB && aFavor >= p.velasAFavorMinimo)
                return Impulso(Direccion.ALCISTA, a.indice, b.indice, a.precio, b.precio, atrB, aFavor, ruptura / atrB)
        }
        return null
    }

    companion object {
        /** `t`: tolerancia expresada como fracción del impulso. Los límites prudentes tienen prioridad. */
        fun clasificarZona(profundidad: Double, t: Double): ZonaFib = when {
            profundidad > 1.0 -> ZonaFib.INVALIDADA
            profundidad > 0.786 + t -> ZonaFib.LIMITE
            profundidad > 0.618 + t -> ZonaFib.PROFUNDA
            profundidad >= 0.5 - t -> ZonaFib.PRINCIPAL
            abs(profundidad - 0.382) <= t -> ZonaFib.NIVEL_38
            abs(profundidad - 0.236) <= t -> ZonaFib.SOLO_INFORMATIVA
            profundidad > 0.236 -> ZonaFib.INTERMEDIA
            else -> ZonaFib.SIN_RETROCESO
        }
    }
}
