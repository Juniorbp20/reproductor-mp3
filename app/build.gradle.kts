plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.juniorbp20.reproductor"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.juniorbp20.reproductor"
        minSdk = 26
        targetSdk = 35
        // En GitHub Actions el número de compilación se usa como versión, para que
        // la app pueda saber si hay una actualización (ver Updater.kt).
        val buildNumber = (project.findProperty("buildNumber") as String?)?.toIntOrNull() ?: 1
        versionCode = buildNumber
        versionName = "1.$buildNumber"
    }

    signingConfigs {
        // Clave de firma propia del proyecto: permite instalar actualizaciones
        // del APK encima de la versión anterior sin desinstalar.
        create("reproductor") {
            storeFile = rootProject.file("keystore/reproductor.jks")
            storePassword = "reproductor"
            keyAlias = "reproductor"
            keyPassword = "reproductor"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("reproductor")
        }
        debug {
            signingConfig = signingConfigs.getByName("reproductor")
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
        buildConfig = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")

    val media3 = "1.5.1"
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-session:$media3")

    implementation("io.coil-kt:coil-compose:2.7.0")
    // Arrastrar para reordenar la cola y las listas.
    implementation("sh.calvin.reorderable:reorderable:2.4.3")
    // Editar etiquetas (título, artista, álbum) dentro de los archivos de audio.
    implementation("net.jthink:jaudiotagger:3.0.1")
    implementation("com.google.guava:guava:33.3.1-android")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-guava:1.9.0")
}
