package com.fiboanalyzer.analisis

import kotlin.math.abs

enum class Accion(val texto: String) { SUBIR("SUBIR"), BAJAR("BAJAR"), NO_OPERAR("NO OPERAR") }

/** Puntos por componente. Miden calidad técnica: NO son una probabilidad de ganar. */
data class Puntuacion(
    val fibonacci: Int, val priceAction: Int, val tendencia: Int, val estructura: Int, val soporte: Int,
    val indicadores: Int, val volatilidad: Int, val reconocimiento: Int, val penalizaciones: List<Pair<String, Int>>,
) {
    val total get() = (fibonacci + priceAction + tendencia + estructura + soporte + indicadores + volatilidad + reconocimiento +
        penalizaciones.sumOf { it.second }).coerceIn(0, 100)
}

/** Datos ajenos a las velas que el motor necesita. */
data class Entorno(
    val temporalidadSeg: Int,
    /** Segundos reales hasta vencer. Con hora fija bajan mientras se espera. */
    val vencimientoSeg: Int,
    val horaFija: Boolean = false,
    /** Imprecisión de lectura de un precio. 0 con datos históricos. */
    val errorPrecio: Double = 0.0,
    val enNoticia: Boolean = false,
)

data class Decision(
    val accion: Accion,
    val fibonacci: AnalisisFibonacci,
    val bloqueos: List<Bloqueo>,
    val puntuacion: Puntuacion? = null,
    val zona: ZonaFib? = null,
    val confirmaciones: List<String> = emptyList(),
)

/**
 * Une Fibonacci y confirmaciones. Orden obligatorio: bloqueos, después puntos.
 * Solo recibe velas CERRADAS, así que nunca decide con la vela en curso (V06).
 */
class MotorDecision(private val p: ParametrosDecision = ParametrosDecision()) {
    private val fibonacci = MotorFibonacci(p.fibonacci)

    fun decidir(velas: List<Vela>, e: Entorno): Decision {
        val f = fibonacci.analizar(velas)
        val externos = buildList {
            if (if (e.horaFija) e.vencimientoSeg !in 60..900 else e.vencimientoSeg !in VENCIMIENTOS) add(Bloqueo.VENCIMIENTO)
            if (e.enNoticia) add(Bloqueo.NOTICIA)
        }
        fun no(b: List<Bloqueo>, zona: ZonaFib? = f.zona, puntos: Puntuacion? = null, conf: List<String> = emptyList()) =
            Decision(Accion.NO_OPERAR, f, b + externos, puntos, zona, conf)

        val real = f.impulso
        val atr = f.atrActual
        // FUERA_DE_ZONA se vuelve a comprobar con todas las velas del patrón, no solo la última.
        val firmes = f.bloqueos - Bloqueo.FUERA_DE_ZONA
        if (real == null || atr == null || f.estructura == null || firmes.isNotEmpty()) return no(f.bloqueos)

        // Toda la lógica está escrita en alcista: el caso bajista se analiza reflejado.
        val dir = real.direccion
        val bajista = dir == Direccion.BAJISTA
        val v = if (bajista) velas.map { it.reflejada() } else velas
        val piv = if (bajista) f.estructura.pivotes.map { it.copy(precio = -it.precio, esMaximo = !it.esMaximo) } else f.estructura.pivotes
        val imp = if (bajista) real.copy(precioA = -real.precioA, precioB = -real.precioB) else real
        val ultima = v.last()

        val patrones = patronesAlcistas(v, atr, e.errorPrecio).filter { v.size - it.velas > imp.fin }
        val rechazo = rechazoAlcista(ultima, atr)

        // Zona que tocó la confirmación completa.
        val ventana = patrones.maxOfOrNull { it.velas } ?: 1
        val fondo = v.takeLast(ventana).minOf { it.minimo }
        val zona = MotorFibonacci.clasificarZona(imp.profundidad(fondo), p.fibonacci.toleranciaZonaAtr * atr / imp.tamano)
        if (!zona.admiteConfirmacion) return no(listOf(Bloqueo.FUERA_DE_ZONA), zona)
        if (patrones.isEmpty() && !rechazo) return no(listOf(Bloqueo.SIN_CONFIRMACION), zona)

        val conf = patrones.map { it.nombre(dir) } + if (rechazo) listOf("Rechazo de la zona") else emptyList()
        val contrarios = patronesAlcistas(v.map { it.reflejada() }, atr, e.errorPrecio)
        if (contrarios.isNotEmpty()) return no(listOf(Bloqueo.CONTRADICCION), zona, conf = conf)

        // Confluencias.
        val soporte = piv.count { it.indice < imp.fin && abs(it.precio - fondo) <= p.margenSoporteAtr * atr } >= 2
        val sma = media(v, 21); val smaPrevia = media(v, 21, 3)
        val mediaFavor = sma != null && smaPrevia != null && sma > smaPrevia && ultima.cierre > sma
        val mediaContra = sma != null && smaPrevia != null && sma < smaPrevia && ultima.cierre < sma
        val fuerza = rsi(v)
        val rsiFavor = fuerza != null && fuerza > 50; val rsiContra = fuerza != null && fuerza < 50
        val confluencias = listOf(soporte, mediaFavor, rsiFavor).count { it }

        val bloqueos = buildList {
            if (zona == ZonaFib.NIVEL_38 && (f.estructura.secuencias < 2 || confluencias < 2)) add(Bloqueo.EXIGENCIA_38)
            if (zona == ZonaFib.PROFUNDA && !(patrones.isNotEmpty() && rechazo)) add(Bloqueo.EXIGENCIA_PROFUNDA)
        }

        val atrs = atr(velas, p.fibonacci.periodoAtr).filterNotNull().sorted()
        val normal = atr / atrs[atrs.size / 2] in 0.5..2.0
        val velasRetroceso = v.lastIndex - imp.fin
        val bajada = (imp.precioB - v.drop(imp.fin + 1).minOf { it.minimo }) / velasRetroceso
        val subida = imp.tamano / (imp.fin - imp.inicio)
        val espacio = imp.precioB - ultima.cierre
        val puntos = Puntuacion(
            fibonacci = 7 + (if (imp.tamano >= 5 * imp.atrAlConfirmar) 3 else 0) + (if (imp.velasAFavor >= 0.75) 3 else 0) +
                when (zona) { ZonaFib.PRINCIPAL -> 12; ZonaFib.PROFUNDA -> 8; else -> 6 },
            priceAction = if (patrones.isNotEmpty() && rechazo) 20 else 12,
            tendencia = if (f.estructura.secuencias >= 2) 15 else 9,
            estructura = if (imp.rupturaAtr >= p.rupturaClaraAtr) 15 else 8,
            soporte = if (soporte) 10 else 0,
            indicadores = (if (mediaFavor) 3 else 0) + (if (rsiFavor) 2 else 0),
            volatilidad = if (normal) 5 else 0,
            reconocimiento = if (e.errorPrecio <= 0.10 * atr) 5 else 0,
            penalizaciones = buildList {
                if (velasRetroceso < 3 || bajada > subida) add("Retroceso brusco o muy corto" to -10)
                if (mediaContra && rsiContra) add("Media y RSI en contra" to -10)
                else if (espacio < atr) add("Poco espacio hasta el extremo anterior" to -10)
                // El CHoCH en contra (−15 en el informe) no se puntúa: un máximo menor o perder el origen ya bloquean (V10, V09).
                if (e.errorPrecio > 0.15 * atr) add("Lectura poco precisa" to -10)
            },
        )
        val textos = conf + buildList {
            if (soporte) add(if (bajista) "Resistencia coincidente" else "Soporte coincidente")
            if (mediaFavor) add("Media 21 a favor")
            if (rsiFavor) add("RSI a favor")
        }
        val insuficiente = puntos.total < p.umbral || puntos.fibonacci < p.minimoFibonacci || puntos.priceAction < p.minimoPriceAction
        val todos = bloqueos + if (insuficiente && bloqueos.isEmpty()) listOf(Bloqueo.PUNTUACION) else emptyList()
        if (todos.isNotEmpty() || externos.isNotEmpty()) return no(todos, zona, puntos, textos)
        return Decision(if (bajista) Accion.BAJAR else Accion.SUBIR, f, emptyList(), puntos, zona, textos)
    }

    companion object { val VENCIMIENTOS = setOf(60, 90, 180, 300, 600, 900) }
}
