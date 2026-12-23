package com.fiboanalyzer.captura

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process

/** Consulta los datos de uso de Android para saber si la app observada sigue delante. */
class VigilanteUso(contexto: Context, private val observadas: Set<String>, private val inicioMs: Long) {
    private val uso = contexto.getSystemService(UsageStatsManager::class.java)
    private val logica = PrimerPlano()
    private var leidoHasta = inicioMs - 1
    private val recientes = LinkedHashSet<String>()

    fun comprobar(ahora: Long = System.currentTimeMillis()): PrimerPlano.Estado {
        // Android puede publicar un evento con retraso: se relee el último tramo y se omiten los ya vistos.
        val eventos = uso.queryEvents(maxOf(inicioMs, leidoHasta - 3_000), ahora) ?: return PrimerPlano.Estado.FUERA
        val e = UsageEvents.Event()
        while (eventos.getNextEvent(e)) {
            val tipo = when (e.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> TipoEvento.ACTIVA
                UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED -> TipoEvento.INACTIVA
                UsageEvents.Event.SCREEN_NON_INTERACTIVE, UsageEvents.Event.KEYGUARD_SHOWN -> TipoEvento.PANTALLA_APAGADA
                else -> continue
            }
            val observada = e.packageName in observadas
            val pantalla = if (observada) e.className.orEmpty() else ""
            if (!recientes.add("${e.timeStamp}|$tipo|$observada|$pantalla")) continue
            if (recientes.size > 200) recientes.remove(recientes.first())
            logica.evento(EventoUso(e.timeStamp, observada, pantalla, tipo))
        }
        leidoHasta = ahora
        return logica.estado(ahora, inicioMs)
    }

    val perdidoEn get() = logica.perdidoEn

    companion object {
        fun permitido(c: Context): Boolean = c.getSystemService(AppOpsManager::class.java)
            .unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName) == AppOpsManager.MODE_ALLOWED
    }
}
