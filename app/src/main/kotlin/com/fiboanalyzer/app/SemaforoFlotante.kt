package com.fiboanalyzer.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.fiboanalyzer.analisis.Accion
import com.fiboanalyzer.vision.Cuenta
import com.fiboanalyzer.vision.Origen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Ventana pequeña y movible sobre IQ Option. Solo atiende toques sobre sí misma:
 * no reenvía ni simula ninguno. Tocar = ver detalles; arrastrar = mover; × = detener.
 */
class SemaforoFlotante(private val c: Context, private val alCerrar: () -> Unit) {
    private val ventanas = c.getSystemService(WindowManager::class.java)
    private val ambito = CoroutineScope(Dispatchers.Main + Job())
    private val dp = c.resources.displayMetrics.density
    private fun Int.enPx() = (this * dp).toInt()
    private fun texto(tam: Float, color: Int) = TextView(c).apply { textSize = tam; setTextColor(color) }
    private val titulo = texto(17f, AMARILLO)
    private val cuenta = texto(13f, Color.WHITE)
    private val motivo = texto(12f, Color.WHITE)
    private val detalle = texto(11f, Color.LTGRAY).apply { visibility = View.GONE }
    private val vista = LinearLayout(c).apply {
        orientation = LinearLayout.VERTICAL
        val m = (10 * dp).toInt(); setPadding(m, m / 2, m, m)
        background = GradientDrawable().apply { setColor(Color.rgb(15, 20, 30)); cornerRadius = 12 * dp; setStroke((1 * dp).toInt(), Color.rgb(70, 80, 100)) }
        addView(LinearLayout(c).apply {
            addView(texto(10f, Color.GRAY).apply { text = MARCA }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(texto(18f, Color.LTGRAY).apply {
                text = "×"; contentDescription = "Detener análisis"; setPadding(m * 2, 0, m / 2, 0); setOnClickListener { alCerrar() }
            })
        }, LinearLayout.LayoutParams(ANCHO_DP.enPx(), -2))
        // Todos con el mismo ancho fijo: si se midieran más anchos de lo que se dibujan, la última línea quedaría cortada.
        for (t in listOf(cuenta, titulo, motivo, detalle)) addView(t, LinearLayout.LayoutParams(ANCHO_DP.enPx(), -2))
    }
    private val lugar = WindowManager.LayoutParams(-2, -2, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL, PixelFormat.TRANSLUCENT
    ).apply { gravity = Gravity.TOP or Gravity.START; x = (12 * dp).toInt(); y = (90 * dp).toInt() }

    fun mostrar() {
        arrastrable()
        ventanas.addView(vista, lugar)
        ambito.launch { Tablero.estado.collect(::pintar) }
        // La señal debe apagarse a su hora aunque no llegue ninguna imagen nueva.
        ambito.launch { while (true) { delay(500); pintar(Tablero.estado.value) } }
    }

    private fun pintar(e: EstadoApp) {
        cuenta.text = "Cuenta: ${(e.lectura?.cuenta ?: Cuenta.DESCONOCIDA).texto}"
        titulo.text = Dictamen.titulo(e)
        titulo.setTextColor(when (Dictamen.senal(e)?.accion) { Accion.SUBIR -> VERDE; Accion.BAJAR -> ROJO; else -> AMARILLO })
        motivo.text = Dictamen.motivo(e)
        detalle.text = Detalles.lineas(e).drop(1).joinToString("\n") { "${it.first}: ${it.second}" }
    }

    fun zona(): Rect { val p = IntArray(2); vista.getLocationOnScreen(p); return Rect(p[0], p[1], p[0] + vista.width, p[1] + vista.height) }

    fun quitar() { ambito.cancel(); runCatching { ventanas.removeView(vista) } }

    @SuppressLint("ClickableViewAccessibility")
    private fun arrastrable() {
        var x0 = 0f; var y0 = 0f; var px = 0; var py = 0; var movido = false
        vista.setOnTouchListener { _, t ->
            when (t.action) {
                MotionEvent.ACTION_DOWN -> { x0 = t.rawX; y0 = t.rawY; px = lugar.x; py = lugar.y; movido = false }
                MotionEvent.ACTION_MOVE -> if (movido || abs(t.rawX - x0) + abs(t.rawY - y0) > 12 * dp) {
                    movido = true; lugar.x = px + (t.rawX - x0).toInt(); lugar.y = py + (t.rawY - y0).toInt(); ventanas.updateViewLayout(vista, lugar)
                }
                MotionEvent.ACTION_UP -> if (!movido) detalle.visibility = if (detalle.visibility == View.GONE) View.VISIBLE else View.GONE
            }
            true
        }
    }

    companion object {
        private const val ANCHO_DP = 210
        const val MARCA = "FIBO ANALYZER"; 
        private val AMARILLO = Color.rgb(242, 193, 78)
        // Tonos pálidos: si el semáforo sale en la imagen, el detector no los toma por velas.
        private val VERDE = Color.rgb(130, 216, 150)
        private val ROJO = Color.rgb(255, 160, 150)
    }
}

object Detalles {
    fun lineas(e: EstadoApp): List<Pair<String, String>> = buildList {
        val l = e.lectura; val a = e.decision?.fibonacci; val p = e.decision?.puntuacion
        add("Cuenta" to (l?.cuenta?.texto ?: "Desconocida"))
        add("Activo" to (l?.activo?.toString() ?: "—"))
        add("Velas de" to (l?.temporalidad?.etiqueta ?: "—"))
        add("Vence" to (l?.vencimiento?.let { "${it.etiqueta}${if (it.origen == Origen.USUARIO) " (puesto por ti)" else ""} · ${if (it.admitido) "SIN VALIDAR" else "NO ADMITIDO"}" } ?: "—"))
        add("Velas leídas" to "${maxOf(e.velasAcumuladas, l?.cerradas?.size ?: 0)} (mínimo 50)")
        if (l != null && l.rechazos.size > 1) add("También" to l.rechazos.drop(1).joinToString("; ") { it.texto })
        add("Tendencia" to (a?.estructura?.tendencia?.name?.lowercase() ?: "—"))
        add("Retroceso al cierre" to (a?.profundidadCierre?.let { "%.1f %%".format(it * 100) } ?: "—"))
        e.decision?.zona?.let { add("Zona" to it.texto) }
        e.decision?.takeIf { it.puntuacion != null }?.let { add("Estrategia" to it.estrategia.texto) }
        e.decision?.revisadas?.forEach { (k, v) -> add(k.texto to v) }
        e.decision?.confirmaciones?.takeIf { it.isNotEmpty() }?.let { add("Confirma" to it.joinToString(", ")) }
        if (p != null) {
            add("Puntos" to "${p.total}/100")
            add("Desglose" to "${e.decision.estrategia.base} ${p.fibonacci}, velas ${p.priceAction}, tend. ${p.tendencia}, estr. ${p.estructura}, S/R ${p.soporte}, ind. ${p.indicadores}, vol. ${p.volatilidad}, lect. ${p.reconocimiento}")
            p.penalizaciones.forEach { add("Resta ${-it.second}" to it.first) }
        }
        Dictamen.senal(e)?.let { add("Señal" to "nº ${it.id} · ${Dictamen.hora(it.nacioMs)}") }
    }
}
