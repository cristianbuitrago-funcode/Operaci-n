package com.fiboanalyzer.vision

import com.fiboanalyzer.analisis.Vela

enum class Cuenta(val texto: String) { PRACTICE("PRACTICE (demo)"), REAL("REAL"), DESCONOCIDA("Desconocida") }

enum class TipoOpcion { BINARIA, DIGITAL, BLITZ, TURBO, DESCONOCIDO }

/** Vencimiento tal como se ve. Con hora fija, los segundos restantes bajan mientras se espera. */
data class Vencimiento(val etiqueta: String, val segundos: Int, val origen: Origen) {
    val horaFija get() = etiqueta != LectorTextos.texto(segundos)
    /** Los seis vencimientos aprobados. Con hora fija ("11:28") cuenta el tiempo real que falta. */
    val admitido get() = if (horaFija) segundos in 60..900 else segundos in APROBADOS
    companion object { val APROBADOS = setOf(60, 90, 180, 300, 600, 900) }
}

/** Temporalidad: duración de cada vela. Es un tipo distinto del vencimiento para no confundirlos. */
data class Temporalidad(val segundos: Int, val origen: Origen) {
    val etiqueta get() = when {
        segundos % 86400 == 0 -> "${segundos / 86400}D"
        segundos % 3600 == 0 -> "${segundos / 3600}h"
        segundos % 60 == 0 -> "${segundos / 60}m"
        else -> "${segundos}s"
    }
}

/** PANTALLA: leído y contrastado. USUARIO: indicado por la persona porque no se pudo leer. */
enum class Origen { PANTALLA, USUARIO }

data class Activo(val nombre: String, val otc: Boolean) {
    override fun toString() = if (otc) "$nombre (OTC)" else nombre
}

/** Lo que indica el usuario en la app cuando la pantalla no lo muestra con claridad. */
data class DatosUsuario(val temporalidadSeg: Int? = null, val vencimientoSeg: Int? = null)

enum class Rechazo(val codigo: String, val texto: String) {
    IMAGEN_NEGRA("CAPTURA", "No me llega la imagen: pulsa × y vuelve a iniciar"),
    SIN_VELAS("V03", "No veo bien las velas: aparta el semáforo o aleja el gráfico"),
    SEMAFORO_ENCIMA("V03", "Aparta el semáforo: tapa las últimas velas"),
    SIN_ESCALA("V03", "No se pudo leer la escala de precios"),
    SIN_ACTIVO("V03", "No veo el activo: aparta el semáforo de su pestaña"),
    SIN_TEMPORALIDAD("V03", "Temporalidad no identificada: indícala en la app"),
    TEMPORALIDAD_CONTRADICTORIA("V03", "La temporalidad no coincide con el eje de tiempo"),
    SIN_VENCIMIENTO("V04", "Vencimiento no identificado"),
    NO_ES_PRESENTE("V03", "La última vela no coincide con el precio actual"),
    POCA_PRECISION("V03", "Las velas se ven demasiado pequeñas"),
    SIN_CONSENSO("V05", "Comprobando el gráfico: tarda unos segundos"),
}

/** Contexto de una señal: si cambia algo aquí, la señal queda anulada. La cuenta no figura: es informativa y no debe interrumpir. */
data class Contexto(val activo: Activo, val temporalidadSeg: Int, val vencimiento: String, val tipo: TipoOpcion) {
    /** Las velas acumuladas siguen valiendo si solo cambia el vencimiento o el tipo de opción. */
    fun mismasVelas(o: Contexto) = activo == o.activo && temporalidadSeg == o.temporalidadSeg
}

data class LecturaGrafico(
    val rechazos: List<Rechazo>,
    val cuenta: Cuenta = Cuenta.DESCONOCIDA,
    val activo: Activo? = null,
    val tipo: TipoOpcion = TipoOpcion.DESCONOCIDO,
    val temporalidad: Temporalidad? = null,
    val vencimiento: Vencimiento? = null,
    val pagoPorcentaje: Int? = null,
    /** Solo velas cerradas, en precio. */
    val cerradas: List<Vela> = emptyList(),
    /** Error de lectura de un precio, en unidades de precio. */
    val precisionPrecio: Double = 0.0,
    val precioActual: Double? = null,
) {
    val valida get() = rechazos.isEmpty()
    val contexto get() = if (activo == null || temporalidad == null || vencimiento == null) null
        else Contexto(activo, temporalidad.segundos, vencimiento.etiqueta, tipo)
}
