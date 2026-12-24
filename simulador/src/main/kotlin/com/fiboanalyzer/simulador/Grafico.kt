package com.fiboanalyzer.simulador

import android.app.Activity
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.view.View
import java.time.LocalTime
import java.util.Locale

/**
 * Gráfico inventado para probar la captura sin IQ Option. Imita colores y disposición, no la marca.
 * Extras: senal (true: la última vela cerrada confirma en zona), cuenta (texto), segura (FLAG_SECURE), segundos (duración de cada vela en la simulación).
 */
class Grafico : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (intent.getBooleanExtra("segura", false)) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        setContentView(Vista(intent.getStringExtra("cuenta") ?: "Practice account", intent.getIntExtra("segundos", 30), intent.getBooleanExtra("senal", false)))
    }

    private inner class Vista(val cuenta: String, val segundos: Int, val senal: Boolean) : View(this) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val inicio = System.currentTimeMillis()
        private val base = LocalTime.now().toSecondOfDay() / segundos * segundos

        /** Impulso 100→125 con retroceso a la zona 50-61,8 %, como en las pruebas de Fibonacci. */
        private val puntos = if (senal) listOf(0 to 104.0, 8 to 98.5, 16 to 104.0, 20 to 101.0, 28 to 110.0, 33 to 105.0, 48 to 125.0, 61 to 114.4, 62 to 115.7, 90 to 117.0)
            else listOf(0 to 104.0, 20 to 100.0, 30 to 110.0, 35 to 105.0, 55 to 125.0, 66 to 113.5, 90 to 114.5)
        private fun precio(i: Double): Double {
            val k = puntos.indexOfLast { it.first <= i }.coerceIn(0, puntos.size - 2)
            val (a, pa) = puntos[k]; val (b, pb) = puntos[k + 1]
            return pa + (pb - pa) * (i - a) / (b - a) + if (senal) 0.0 else kotlin.math.sin(i * 2.1) * 0.25
        }

        override fun onDraw(c: Canvas) {
            c.drawColor(Color.rgb(28, 34, 50))
            val w = width.toFloat(); val h = height.toFloat()
            val paso = kotlin.math.floor(w * 0.80f / 66); val cuerpo = kotlin.math.floor(paso * 0.7f)
            val arriba = h * 0.25f; val abajo = h * 0.62f; val max = 127.0; val min = 98.0
            fun y(v: Double) = (arriba + (max - v) / (max - min) * (abajo - arriba)).toFloat()
            fun txt(s: String, x: Float, yc: Float, t: Float = h / 72, col: Int = Color.LTGRAY) { p.color = col; p.textSize = t; c.drawText(s, x, yc - (p.ascent() + p.descent()) / 2, p) }

            val seg = (System.currentTimeMillis() - inicio) / 1000.0
            val nuevas = (seg / segundos).toInt(); val avance = (seg / segundos) % 1.0
            val ultima = 62 + nuevas; val primera = maxOf(0, ultima - 62)
            p.strokeWidth = 1f
            for (v in 100..125 step 5) { p.color = Color.rgb(60, 68, 86); c.drawLine(0f, y(v.toDouble()), w * .86f, y(v.toDouble()), p); txt("%d.00".format(v), w * .88f, y(v.toDouble())) }
            var cierre = 0.0
            for (i in primera..ultima) {
                val a = precio(i.toDouble()); cierre = if (i == ultima) a + (precio(i + 1.0) - a) * avance else precio(i + 1.0)
                val x = 8f + (i - primera) * paso
                p.color = if (cierre >= a) Color.rgb(44, 172, 64) else Color.rgb(219, 74, 49)
                val cx = kotlin.math.floor(x + cuerpo / 2)
                c.drawRect(cx - 1, y(maxOf(a, cierre) + .3), cx + 1, y(minOf(a, cierre) - if (senal && i == 61) 1.5 else .3), p)
                c.drawRect(x, y(maxOf(a, cierre)), x + cuerpo, maxOf(y(minOf(a, cierre)), y(maxOf(a, cierre)) + 2), p)
                if (i % 15 == 0 && i > primera + 2) {
                    val s = Math.floorMod(base + (i - 62) * segundos, 86400)
                    val t = "%02d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60); p.textSize = h / 80
                    txt(t, x + cuerpo / 2 - p.measureText(t) / 2, h * .66f, h / 80)
                }
            }
            p.color = Color.rgb(170, 175, 185); var x = 0f; while (x < w * .8f) { c.drawLine(x, y(cierre), x + 6, y(cierre), p); x += 12 }
            p.color = Color.rgb(225, 228, 232); c.drawRect(w * .86f, y(cierre) - h / 90, w, y(cierre) + h / 90, p)
            txt("%.4f".format(Locale.US, cierre), w * .87f, y(cierre), h / 75, Color.BLACK)

            txt(cuenta, w * .04f, h * .055f); txt("$10,000.00", w * .04f, h * .078f, h / 60, Color.rgb(240, 130, 20))
            txt("EUR/USD (OTC)", w * .04f, h * .12f, h / 60, Color.WHITE); txt("Binary", w * .04f, h * .142f)
            txt(if (segundos % 60 == 0) "${segundos / 60}m" else "${segundos}s", w * .04f, h * .70f); txt("2h", w * .16f, h * .70f)
            txt("Expiration", w * .55f, h * .74f); txt("5 min", w * .55f, h * .765f, h / 60, Color.WHITE)
            txt("+85%", w * .04f, h * .76f, h / 45, Color.rgb(44, 172, 64))
            p.color = Color.rgb(44, 172, 64); c.drawRect(w * .04f, h * .82f, w * .48f, h * .90f, p); txt("HIGHER", w * .2f, h * .86f, h / 60, Color.WHITE)
            p.color = Color.rgb(219, 74, 49); c.drawRect(w * .52f, h * .82f, w * .96f, h * .90f, p); txt("LOWER", w * .68f, h * .86f, h / 60, Color.WHITE)
            postInvalidateDelayed(500)
        }
    }
}
