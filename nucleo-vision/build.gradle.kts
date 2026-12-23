plugins { alias(libs.plugins.kotlin.jvm) }

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }

dependencies {
    api(project(":nucleo-analisis"))
    testImplementation(libs.junit)
}

// Carpeta opcional con imágenes reales que no se publican en el repositorio.
tasks.test { inputs.property("imagenesReales", System.getenv("FIBO_IMAGENES") ?: ""); testLogging { showStandardStreams = true } }
