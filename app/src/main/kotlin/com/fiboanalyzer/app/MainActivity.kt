package com.fiboanalyzer.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fiboanalyzer.captura.VigilanteUso

class MainActivity : ComponentActivity() {
    private var permisos by mutableStateOf(Triple(false, false, false))

    private val pedirCaptura = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.takeIf { r.resultCode == RESULT_OK }?.let { ServicioAnalisis.iniciar(this, it) }
    }
    private val pedirAviso = registerForActivityResult(ActivityResultContracts.RequestPermission()) { revisar() }

    private fun revisar() {
        permisos = Triple(Settings.canDrawOverlays(this), VigilanteUso.permitido(this),
            Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
    }

    override fun onResume() { super.onResume(); revisar() }

    override fun onCreate(b: Bundle?) {
        val barra = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(barra, barra)
        super.onCreate(b)
        setContent {
            MaterialTheme(darkColorScheme(primary = Color(0xFFF2C14E), background = Color(0xFF0F141E), surface = Color(0xFF1A2130))) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { Pantalla() }
            }
        }
    }

    @Composable private fun Pantalla() {
        val e by Tablero.estado.collectAsState()
        val u by Tablero.usuario.collectAsState()
        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp), Arrangement.spacedBy(14.dp)) {
            Text("Fibo Analyzer", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Asistente visual. No opera ni toca IQ Option. Las señales SUBIR y BAJAR están SIN VALIDAR: no hay estadísticas que demuestren que ganen.",
                color = Color.LightGray, style = MaterialTheme.typography.bodyMedium)

            Tarjeta("Permisos") {
                Permiso("Mostrar el semáforo sobre IQ Option", permisos.first) { abrir(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, true) }
                Permiso("Saber si IQ Option está delante", permisos.second) { abrir(Settings.ACTION_USAGE_ACCESS_SETTINGS, false) }
                Permiso("Aviso con botón de detener (recomendado)", permisos.third) { if (Build.VERSION.SDK_INT >= 33) pedirAviso.launch(Manifest.permission.POST_NOTIFICATIONS) }
            }

            Tarjeta("Si la pantalla no lo muestra") {
                Text("Se usa solo cuando no puede leerse. No cambia nada en IQ Option.", style = MaterialTheme.typography.bodySmall, color = Color.LightGray)
                Opciones("Temporalidad (duración de cada vela)", listOf(null to "Automática", 5 to "5s", 15 to "15s", 30 to "30s", 60 to "1m", 120 to "2m", 300 to "5m", 900 to "15m"),
                    u.temporalidadSeg) { v -> Tablero.usuario.value = u.copy(temporalidadSeg = v) }
                Opciones("Vencimiento (cuándo termina la operación)", listOf(null to "Automático", 60 to "1:00", 90 to "1:30", 180 to "3:00", 300 to "5:00", 600 to "10:00", 900 to "15:00"),
                    u.vencimientoSeg) { v -> Tablero.usuario.value = u.copy(vencimientoSeg = v) }
            }

            val noticia by Tablero.noticiaMs.collectAsState()
            Tarjeta("Noticias") {
                Text(noticia?.let { "Noticia a las ${Dictamen.hora(it).take(5)}. Sin señales desde 30 min antes hasta 30 min después." }
                    ?: "Si hay una noticia económica importante, márcala: la app no la detecta.", style = MaterialTheme.typography.bodySmall, color = Color.LightGray)
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                    listOf(null to "Ninguna", 0 to "Ahora", 15 to "En 15 min", 30 to "En 30 min", 60 to "En 1 h", 120 to "En 2 h").forEach { (m, t) ->
                        AssistChip({ Tablero.noticiaMs.value = m?.let { System.currentTimeMillis() + it * 60_000L } }, { Text(t) })
                    }
                }
            }

            if (e.fase == Fase.DETENIDO) {
                val listo = permisos.first && permisos.second
                Button({ pedirCaptura.launch(getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent()) }, Modifier.fillMaxWidth().height(54.dp), enabled = listo) { Text("Iniciar análisis") }
                Text(if (listo) "Android pedirá permiso: elige «Una sola app» y luego IQ Option." else "Activa los dos primeros permisos para continuar.", style = MaterialTheme.typography.bodySmall)
            } else OutlinedButton({ ServicioAnalisis.detener(this@MainActivity) }, Modifier.fillMaxWidth().height(54.dp)) { Text("Detener análisis") }

            Tarjeta("Estado: ${e.fase.texto}") {
                Text(Dictamen.titulo(e), fontWeight = FontWeight.Bold)
                Text(Dictamen.motivo(e))
                if (e.fase != Fase.DETENIDO) Detalles.lineas(e).forEach { Dato(it.first, it.second) }
            }

            val d = e.diagnostico
            if (d.imagenes > 0 || d.msDetencion != null) Tarjeta("Prueba de compatibilidad") {
                Dato("Imágenes recibidas", "${d.imagenes}")
                Dato("Imágenes negras", "${d.negras}")
                Dato("Lecturas completas", "${d.validas}")
                Dato("Tamaño", d.tamano)
                Dato("Tipo de captura", if (d.pantallaCompleta) "Pantalla completa" else "Una sola app")
                Dato("Lectura de texto / velas", "${d.msTexto} / ${d.msVision} ms")
                Dato("Detención al salir", d.msDetencion?.let { "$it ms" } ?: "—")
            }
        }
    }

    private fun abrir(accion: String, conPaquete: Boolean) {
        startActivity(if (conPaquete) Intent(accion, Uri.parse("package:$packageName")) else Intent(accion))
    }

    @Composable private fun Tarjeta(titulo: String, contenido: @Composable ColumnScope.() -> Unit) =
        Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) { Text(titulo, fontWeight = FontWeight.SemiBold); contenido() } }

    @Composable private fun Dato(a: String, b: String) = Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text(a, color = Color.LightGray); Text(b) }

    @Composable private fun Permiso(nombre: String, dado: Boolean, pedir: () -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(nombre, Modifier.weight(1f)); if (dado) Text("Activo", color = Color(0xFF7BD88F)) else TextButton(pedir) { Text("Activar") }
    }

    @Composable private fun Opciones(nombre: String, lista: List<Pair<Int?, String>>, actual: Int?, elegir: (Int?) -> Unit) {
        Text(nombre)
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            lista.forEach { (v, t) -> FilterChip(v == actual, { elegir(v) }, { Text(t) }) }
        }
    }
}
