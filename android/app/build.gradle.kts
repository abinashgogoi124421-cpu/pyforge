import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.chaquo.python")
}

val keyProps = Properties().apply {
    val f = rootProject.file("key.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

fun secret(key: String, env: String): String? =
    keyProps.getProperty(key)?.takeIf { it.isNotBlank() }
        ?: System.getenv(env)?.takeIf { it.isNotBlank() }

val versionCodeArg = (project.findProperty("versionCode") as String?)?.toIntOrNull() ?: 1
val versionNameArg = (project.findProperty("versionName") as String?) ?: "0.1.0"

android {
    namespace = "com.abinashgogoi.pyforge"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.abinashgogoi.pyforge"
        minSdk = 24
        targetSdk = 35
        versionCode = versionCodeArg
        versionName = versionNameArg

        vectorDrawables {
            useSupportLibrary = true
        }

        ndk {
            // Python 3.12+ supports 64-bit ABIs only.
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }

    val storePath = secret("storeFile", "ANDROID_KEYSTORE_PATH")
    if (storePath != null) {
        signingConfigs {
            create("release") {
                storeFile = file(storePath)
                storePassword = secret("storePassword", "ANDROID_KEYSTORE_PASSWORD")
                keyAlias = secret("keyAlias", "ANDROID_KEY_ALIAS")
                keyPassword = secret("keyPassword", "ANDROID_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = signingConfigs.findByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            versionNameSuffix = "-debug"
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    packaging {
        resources {
            excludes += listOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/LICENSE*",
                "/META-INF/NOTICE*",
                "/META-INF/*.kotlin_module"
            )
        }
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

chaquopy {
    defaultConfig {
        version = "3.12"
        pip {
            // Bundled batteries. Everything here is available offline.
            // Add more build-time packages here if a package needs native code.
            // Heavy ML packages (for example pandas) are installed on demand from
            // the "ML extras" catalog so the base APK stays small and builds fast.
            install("numpy")
            install("pillow")
            install("requests")
            install("certifi")
            install("packaging")
            install("beautifulsoup4")
            install("markdown")
            install("pyyaml")
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.documentfile:documentfile:1.0.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
