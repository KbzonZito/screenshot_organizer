plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.baselineprofile)
}

val appVersion = providers.gradleProperty("appVersion").get()
// "-dev.123" en CI desde main, "-test.abc123" en APK locales; vacío en releases
val versionSuffix = providers.environmentVariable("VERSION_SUFFIX").getOrElse("")

/** 1.2.3 → 1020399 y 1.2.3-rc.4 → 1020304: la versión final siempre es mayor que sus pruebas (y que las de antes, 0.6.0 = 600). */
fun codeOf(version: String): Int {
    val (major, minor, patch) = version.substringBefore('-').split(".").map { it.toInt() }
    val candidate = version.substringAfter('-', "").substringAfterLast('.').toIntOrNull() ?: 99
    return (major * 10_000 + minor * 100 + patch) * 100 + candidate
}

android {
    namespace = "dev.martinvergara.capturas"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "dev.martinvergara.capturas"
        minSdk = 31 // MANAGE_MEDIA (papelera sin diálogo) existe desde Android 12
        targetSdk = 37
        versionCode = codeOf(appVersion)
        versionName = appVersion + versionSuffix
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // Firma de release: la misma clave que Bookloft (secretos de GitHub o ~/.config/biblioteca).
    // Sin ella usa la clave de debug, y ese APK no se instala encima de la app.
    val keystorePath = System.getenv("KEYSTORE_PATH")
    signingConfigs {
        create("release") {
            if (keystorePath != null) {
                storeFile = file(keystorePath)
                storeType = "pkcs12"
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            // Convive con la versión instalada desde GitHub
            applicationIdSuffix = ".debug"
            resValue("string", "app_name", "Shoebox Dev")
        }
        release {
            signingConfig = signingConfigs.getByName(if (keystorePath != null) "release" else "debug")
            isMinifyEnabled = true
            // The ML Kit models carry native code for every processor: phones with Android 12 or newer use this one
            ndk { abiFilters += "arm64-v8a" }
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            resValue("string", "app_name", "Shoebox")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        resValues = true
        buildConfig = true
    }

    androidResources {
        generateLocaleConfig = true
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
    // Migration tests (Robolectric) read the exported schemas as assets of the build they test;
    // only the debug build carries them
    sourceSets.getByName("debug").assets.srcDir("$projectDir/schemas")
}

ksp {
    // Exported schemas: every Room migration is checked against them
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.datastore.preferences)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.icons.extended)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.room.paging)
    implementation(libs.paging.compose)
    implementation(libs.work.runtime)
    implementation(libs.coil.compose)
    implementation(libs.mlkit.text)
    implementation(libs.mlkit.labels)
    implementation(libs.mlkit.barcode)
    implementation(libs.coroutines.play)
    implementation(libs.documentfile)
    implementation(libs.profileinstaller)
    baselineProfile(project(":baselineprofile"))
    debugImplementation(libs.compose.ui.tooling)
    testImplementation(libs.junit)
    testImplementation(libs.room.testing)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test)
    debugImplementation(libs.compose.ui.test.manifest)
}

tasks.withType<Test>().configureEach {
    testLogging { events("failed") }
    // Clases de prueba a la vez, cada una en su proceso: la mitad de la espera
    maxParallelForks = 3
}
