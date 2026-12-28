plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.fiboanalyzer.app"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.fiboanalyzer.app"
        minSdk = 30
        targetSdk = 36
        versionCode = 6
        versionName = "0.3.3-fases-6-7"
        // -Pmovil: deja solo los procesadores de teléfonos reales y reduce el tamaño del APK.
        if (project.hasProperty("movil")) ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildTypes {
        debug { isMinifyEnabled = false }
        release { isMinifyEnabled = false }
        // Variante para probar en el teléfono: rápida como la final, admite el simulador y usa la firma de depuración.
        create("prueba") {
            initWith(getByName("release"))
            matchingFallbacks += "release"
            signingConfig = signingConfigs.getByName("debug")
        }
        configureEach {
            val prueba = name != "release"
            buildConfigField("String", "APPS_OBSERVADAS", if (prueba) "\"com.iqoption,com.fiboanalyzer.simulador\"" else "\"com.iqoption\"")
            buildConfigField("boolean", "REGISTRO_TECNICO", "$prueba")
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    buildFeatures { compose = true; buildConfig = true }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    testImplementation(libs.junit)
    implementation(project(":captura"))
    implementation(project(":nucleo-analisis"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.core.ktx)
    implementation(libs.coroutines.android)
    androidTestImplementation(libs.test.ext.junit)
    androidTestImplementation(libs.test.runner)
}

/**
 * Candado de seguridad: la compilación falla si aparece un permiso o servicio que permita
 * salir a internet, tocar la pantalla o manejar otras apps, incluso si lo añade una librería.
 */
abstract class ComprobarManifiesto : DefaultTask() {
    @get:InputFile abstract val manifiesto: RegularFileProperty
    @TaskAction fun comprobar() {
        val t = manifiesto.get().asFile.readText()
        val permitidos = setOf("SYSTEM_ALERT_WINDOW", "PACKAGE_USAGE_STATS", "FOREGROUND_SERVICE", "FOREGROUND_SERVICE_MEDIA_PROJECTION",
            "POST_NOTIFICATIONS", "ACCESS_NETWORK_STATE")
        val pedidos = Regex("""<uses-permission(?:-sdk-\d+)?\s[^>]*android:name="([^"]+)"""").findAll(t).map { it.groupValues[1] }
        val extra = pedidos.filter { p -> !p.endsWith("DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION") && p.removePrefix("android.permission.") !in permitidos }.toList()
        check(extra.isEmpty()) { "Permisos no aprobados: $extra" }
        check("BIND_ACCESSIBILITY_SERVICE" !in t && "AccessibilityService" !in t) { "Servicio de accesibilidad no permitido" }
    }
}
androidComponents.onVariants { v ->
    val nombre = v.name.replaceFirstChar { it.uppercase() }
    val tarea = tasks.register<ComprobarManifiesto>("comprobarManifiesto$nombre") {
        manifiesto.set(v.artifacts.get(com.android.build.api.artifact.SingleArtifact.MERGED_MANIFEST))
    }
    tasks.matching { it.name == "package$nombre" }.configureEach { dependsOn(tarea) }
}
