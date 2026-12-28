package com.fiboanalyzer.analisis

/** Umbrales iniciales del informe de fases 1-2. Se ajustarán con datos, nunca para que un caso encaje. */
data class ParametrosFibonacci(
    val velasMinimas: Int = 50,
    val periodoAtr: Int = 14,
    val oscilacionMinimaAtr: Double = 1.0,
    val impulsoMinimoAtr: Double = 3.0,
    val velasAFavorMinimo: Double = 0.60,
    val toleranciaZonaAtr: Double = 0.15,
    val alejamientoMaximoAtr: Double = 1.0,
    val velaAnomalaAtr: Double = 2.5,
)

/** Valores iniciales [P] de la decisión. Sin validar: se revisarán en la fase 11 con datos separados. */
data class ParametrosDecision(
    val fibonacci: ParametrosFibonacci = ParametrosFibonacci(),
    val umbral: Int = 75,
    val minimoFibonacci: Int = 15,
    val minimoPriceAction: Int = 12,
    val margenSoporteAtr: Double = 0.5,
    val rupturaClaraAtr: Double = 0.25,
    val complementarias: ParametrosComplementarias = ParametrosComplementarias(),
    /** Permite medir cada estrategia por separado. Fibonacci siempre se analiza. */
    val estrategias: Set<Estrategia> = Estrategia.entries.toSet(),
)
