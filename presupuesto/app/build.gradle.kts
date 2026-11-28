import java.security.SecureRandom
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// La firma se lee de keystore.properties (que no se sube al repositorio).
val firma = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

// Clave de los códigos de activación. No se sube al repositorio (es público): se lee del secreto de GitHub
// ACTIVACION_SECRETO o de activacion.properties. Si no hay ninguna, se genera una al azar para esta compilación;
// en ese caso los códigos solo valen para el APK que salga de ella.
val activacion = Properties().apply {
    val f = rootProject.file("activacion.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val claveActivacion: String = System.getenv("ACTIVACION_SECRETO")?.trim()?.takeIf { it.matches(Regex("[0-9a-fA-F]{64}")) }
    ?: activacion.getProperty("secreto")?.trim()?.takeIf { it.matches(Regex("[0-9a-fA-F]{64}")) }
    ?: ByteArray(32).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }

// Móviles del propietario: pueden generar códigos y no necesitan activarse. No es secreto
// (un código de móvil solo sirve en ese teléfono).
val propietarios: String = rootProject.file("propietarios.txt").takeIf { it.exists() }
    ?.readLines()?.map { it.trim() }?.filter { it.isNotEmpty() && !it.startsWith("#") }?.joinToString(",")
    .orEmpty()

android {
    namespace = "app.presupuesto"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.presupuesto"
        minSdk = 26
        targetSdk = 35
        versionCode = 10
        versionName = "1.6.0"
        buildConfigField("String", "CLAVE_ACTIVACION", "\"$claveActivacion\"")
        buildConfigField("String", "PROPIETARIOS", "\"$propietarios\"")
    }

    signingConfigs {
        if (firma.containsKey("storeFile")) {
            create("release") {
                storeFile = rootProject.file(firma.getProperty("storeFile"))
                storePassword = firma.getProperty("storePassword")
                keyAlias = firma.getProperty("keyAlias")
                keyPassword = firma.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Sin clave propia, se firma con la de depuración: así se instala encima de las versiones anteriores.
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                // Las capturas del tutorial arrancan un Android simulado (descarga ~300 MB): fuera de las pruebas normales.
                if (!project.hasProperty("capturas")) it.exclude("**/TutorialCapturas*")
                // Capturas de pantalla para el vídeo tutorial: solo con ./gradlew testDebugUnitTest -Pcapturas
                it.systemProperty("capturas", if (project.hasProperty("capturas")) "true" else "false")
                it.systemProperty("roborazzi.test.record", "true")
                it.systemProperty("capturas.dir", rootProject.file("tutorial/capturas").absolutePath)
            }
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.05.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    // Lector de texto de los servicios de Google Play: el APK pesa ~40 MB menos. El modelo se descarga una vez.
    implementation("com.google.android.gms:play-services-mlkit-text-recognition:19.0.1")

    testImplementation("junit:junit:4.13.2")
    // Solo para generar las capturas del tutorial (no van en el APK).
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.43.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.43.0")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
