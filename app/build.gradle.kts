plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.giuliohome.voltapagina"
    // Lo chiede Compose 1.13. Il comportamento sul telefono dipende da targetSdk.
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.giuliohome.voltapagina"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "1.0.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk {
            // Senza x86 a 32 bit: non c'è più un telefono che lo usi.
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // Come quella vera, ma con la firma di prova: si installa accanto all'altra.
        create("trial") {
            initWith(getByName("release"))
            matchingFallbacks += "release"
            applicationIdSuffix = ".prova"
            versionNameSuffix = "-prova4"
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        // Kotlin segue targetCompatibility.
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    androidResources {
        // La lingua dell'app si può scegliere nelle impostazioni di Android.
        generateLocaleConfig = true
        // Le librerie ne portano altre ottanta, e Android crederebbe che l'app le parli tutte.
        localeFilters += listOf("en", "it")
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        // Così una prova può guardare il manifesto finito.
        unitTests.isIncludeAndroidResources = true
        // Sul PC le classi di Android sono vuote. Così non rispondono niente, invece di fermare la prova.
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.activity.compose)
    implementation(libs.camera.camera2)
    implementation(libs.camera.compose)
    implementation(libs.camera.lifecycle)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    implementation(libs.core.ktx)
    implementation(libs.core.splashscreen)
    implementation(libs.coroutines.android)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.lifecycle.viewmodel.savedstate)
    implementation(libs.onnxruntime.android)
    implementation(libs.serialization.json)

    testImplementation(libs.coroutines.test)
    testImplementation(libs.junit)

    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
}
