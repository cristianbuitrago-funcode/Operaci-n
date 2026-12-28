package com.fiboanalyzer.captura

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.WindowManager
import com.fiboanalyzer.vision.Imagen

/** Imagen capturada en sus dos formas. Vive solo en memoria y nunca se guarda. */
class Fotograma(val bitmap: Bitmap, val imagen: Imagen)

/**
 * Una sesión de captura autorizada por el usuario. No puede reutilizarse: Android exige un permiso por sesión.
 * Solo recibe imágenes; MediaProjection no ofrece ninguna forma de tocar la pantalla.
 */
class SesionCaptura(
    contexto: Context,
    private val proyeccion: MediaProjection,
    private val alTerminar: () -> Unit,
    private val alCambiarVisibilidad: (Boolean) -> Unit,
) {
    private val hilo = Handler(Looper.getMainLooper())
    private val densidad = contexto.resources.configuration.densityDpi
    private val candado = Any()
    private var lector: ImageReader
    private var pantalla: VirtualDisplay? = null
    private var cerrada = false
    private val monitor = contexto.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
    /** Giro del teléfono para el que vale el tamaño actual. */
    @Volatile private var giroMedido = monitor.rotation

    private val aviso = object : MediaProjection.Callback() {
        override fun onStop() { cerrar(); alTerminar() }
        override fun onCapturedContentResize(width: Int, height: Int) { giroMedido = monitor.rotation; redimensionar(width, height) }
        override fun onCapturedContentVisibilityChanged(isVisible: Boolean) = alCambiarVisibilidad(isVisible)
    }

    init {
        val b = contexto.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
        lector = nuevoLector(b.width(), b.height())
        proyeccion.registerCallback(aviso, hilo)
        pantalla = proyeccion.createVirtualDisplay("FiboAnalyzer", b.width(), b.height(), densidad,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, lector.surface, null, hilo)
    }

    private fun nuevoLector(w: Int, h: Int) = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)

    private fun redimensionar(w: Int, h: Int): Unit = synchronized(candado) {
        if (cerrada || w <= 0 || h <= 0 || (w == lector.width && h == lector.height)) return@synchronized
        val viejo = lector
        lector = nuevoLector(w, h)
        pantalla?.resize(w, h, densidad)
        pantalla?.surface = lector.surface
        viejo.close()
    }

    /** Última imagen, o null si la pantalla no cambió desde la anterior. */
    fun tomar(): Fotograma? = synchronized(candado) {
        if (cerrada) return null
        // Android no siempre avisa del giro. Sin esto, el gráfico horizontal llega diminuto en una franja, con el resto en negro.
        val giro = monitor.rotation
        if (giro != giroMedido) {
            val (w, h) = trasGiro(lector.width, lector.height, giroMedido, giro)
            giroMedido = giro
            redimensionar(w, h)
        }
        val im = lector.acquireLatestImage() ?: return null
        im.use {
            val plano = it.planes[0]
            val anchoFila = plano.rowStride / plano.pixelStride
            val bruto = Bitmap.createBitmap(anchoFila, it.height, Bitmap.Config.ARGB_8888)
            bruto.copyPixelsFromBuffer(plano.buffer)
            val bitmap = if (anchoFila == it.width) bruto else Bitmap.createBitmap(bruto, 0, 0, it.width, it.height)
            val px = IntArray(it.width * it.height)
            bitmap.getPixels(px, 0, it.width, 0, 0, it.width, it.height)
            Fotograma(bitmap, Imagen(it.width, it.height, px))
        }
    }

    fun cerrar(): Unit = synchronized(candado) {
        if (cerrada) return@synchronized
        cerrada = true
        pantalla?.release(); pantalla = null
        lector.close()
        runCatching { proyeccion.unregisterCallback(aviso) }
        proyeccion.stop()
    }
}

/** Tamaño de la pantalla al pasar de un giro a otro (0 a 3, en cuartos de vuelta). */
internal fun trasGiro(w: Int, h: Int, antes: Int, ahora: Int) = if ((antes - ahora) % 2 == 0) w to h else h to w
