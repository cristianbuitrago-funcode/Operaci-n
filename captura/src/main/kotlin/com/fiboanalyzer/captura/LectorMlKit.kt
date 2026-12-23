package com.fiboanalyzer.captura

import android.graphics.Bitmap
import com.fiboanalyzer.vision.Rect
import com.fiboanalyzer.vision.Texto
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.Closeable
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Reconocimiento de texto dentro del teléfono (modelo incluido en la app). */
class LectorMlKit : Closeable {
    private val lector = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    suspend fun leer(b: Bitmap): List<Texto> = suspendCancellableCoroutine { c ->
        lector.process(InputImage.fromBitmap(b, 0))
            .addOnSuccessListener { r ->
                c.resume(r.textBlocks.flatMap { it.lines }.flatMap { linea ->
                    val partes = linea.elements.mapNotNull { e -> e.boundingBox?.let { Texto(e.text, Rect(it.left, it.top, it.right, it.bottom)) } }
                    agrupar(partes)
                })
            }
            .addOnFailureListener { c.resumeWithException(it) }
    }

    override fun close() = lector.close()

    companion object {
        /** ML Kit puede unir en una línea textos lejanos (dos horas del eje): se separan si el hueco es grande. */
        internal fun agrupar(partes: List<Texto>): List<Texto> {
            val salida = mutableListOf<Texto>()
            for (p in partes.sortedBy { it.caja.x0 }) {
                val u = salida.lastOrNull()
                if (u != null && p.caja.x0 - u.caja.x1 < 0.9 * maxOf(p.caja.alto, u.caja.alto)) {
                    salida[salida.lastIndex] = Texto("${u.valor} ${p.valor}", Rect(minOf(u.caja.x0, p.caja.x0), minOf(u.caja.y0, p.caja.y0),
                        maxOf(u.caja.x1, p.caja.x1), maxOf(u.caja.y1, p.caja.y1)))
                } else salida += p
            }
            return salida
        }
    }
}
