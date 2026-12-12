import java.io.File

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Firma release: NUNCA incrustar contrasenas en el proyecto.
// Orden: variables de entorno XAUGUSTX_KEYSTORE_* >
//        %TEMP%\ados-apk-orig\android\certification.txt (keystore existente del propietario, alias adosmanos) >
//        sin firma release (el task de ensamblado lo senala).
fun signingFile(): Map<String, String> {
    val fromEnv = mapOf(
        "storeFile" to (System.getenv("XAUGUSTX_KEYSTORE_FILE") ?: ""),
        "storePassword" to (System.getenv("XAUGUSTX_KEYSTORE_PASSWORD") ?: ""),
        "keyAlias" to (System.getenv("XAUGUSTX_KEY_ALIAS") ?: ""),
        "keyPassword" to (System.getenv("XAUGUSTX_KEY_PASSWORD") ?: "")
    )
    if (fromEnv.values.none { it.isBlank() }) return fromEnv
    val cert = File(System.getenv("TEMP") ?: "", "ados-apk-orig/android/certification.txt")
    if (cert.isFile) {
        val parsed = cert.readLines().mapNotNull { line ->
            val p = line.split("-", limit = 2).map { it.trim() }
            if (p.size == 2) p[0] to p[1] else null
        }.toMap()
        val pass = parsed["app_password"] ?: ""
        val alias = parsed["app_alias"] ?: "adosmanos"
        val ks = File(cert.parentFile, "my-release-key.jks")
        if (ks.isFile && pass.isNotBlank()) {
            return mapOf(
                "storeFile" to ks.absolutePath,
                "storePassword" to pass,
                "keyAlias" to alias,
                "keyPassword" to pass
            )
        }
    }
    return emptyMap()
}

val signing = signingFile()
val hasReleaseSigning = signing.isNotEmpty()

android {
    namespace = "com.xaugustx.ai"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.xaugustx.ai"
        minSdk = 26
        targetSdk = 35
        versionCode = 5
        versionName = "1.4.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // llama.cpp (JNI/NDK): el dispositivo debe ser arm64 o x86_64 (emulador).
        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
        externalNativeBuild {
            cmake {
                cppFlags += listOf("-std=c++17", "-O2")
                arguments += listOf("-DANDROID_STL=c++_shared")
            }
        }
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(signing.getValue("storeFile"))
                storePassword = signing.getValue("storePassword")
                keyAlias = signing.getValue("keyAlias")
                keyPassword = signing.getValue("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        debug {
            // Firma debug por defecto de Android (solo desarrollo).
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")

    testImplementation("junit:junit:4.13.2")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("androidx.compose.ui:ui-tooling-preview")
}
