import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    // Needed for Block.kt / GideonWorkspaceManager.kt / etc — this is
    // the fix for the "Unresolved reference: serialization" errors.
    // No version here on purpose: it inherits from the root
    // build.gradle.kts, which is what keeps it locked to Kotlin 1.8.21.
    id("org.jetbrains.kotlin.plugin.serialization")
}

// Loads signing credentials from keystore.properties — a file that
// must be in .gitignore and NEVER committed. The actual password
// value used to live directly in this file in plaintext, which means
// it was exposed in git history (if this was ever committed) the
// whole time it sat here. If this app hasn't shipped to real users
// yet, this is the moment to actually change the password value in
// keystore.properties to something new — moving the SAME already-
// exposed password to a gitignored file stops future exposure, not
// past exposure.
val keystoreProps = Properties()
val keystorePropsFile = rootProject.file("keystore.properties")
if (keystorePropsFile.exists()) {
    keystoreProps.load(keystorePropsFile.inputStream())
}

val releaseStoreFilePath = keystoreProps.getProperty("storeFile")?.trim()?.takeIf { it.isNotEmpty() }
val releaseStorePassword = keystoreProps.getProperty("storePassword")?.trim()?.takeIf { it.isNotEmpty() }
val releaseKeyAlias = keystoreProps.getProperty("keyAlias")?.trim()?.takeIf { it.isNotEmpty() }
val releaseKeyPassword = keystoreProps.getProperty("keyPassword")?.trim()?.takeIf { it.isNotEmpty() }
val releaseKeystoreFile = releaseStoreFilePath?.let { file(it) }
val releaseSigningPropertiesComplete = listOf(
    releaseStoreFilePath,
    releaseStorePassword,
    releaseKeyAlias,
    releaseKeyPassword
).all { it != null }
val releaseSigningConfigurationAvailable =
    releaseSigningPropertiesComplete && releaseKeystoreFile?.isFile == true

android {
    namespace = "com.gideon.bridge"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.gideon.bridge"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        create("release") {
            if (releaseSigningConfigurationAvailable) {
                storeFile = releaseKeystoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        getByName("release") {
            signingConfig = if (releaseSigningConfigurationAvailable) {
                signingConfigs.getByName("release")
            } else {
                null
            }
            isMinifyEnabled = false
            isShrinkResources = false
            isDebuggable = false

            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }

        getByName("debug") {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    kotlinOptions {
        jvmTarget = "11"
    }

    buildFeatures {
        viewBinding = true

        // Needed for BuildConfig.DEBUG (used to gate the debug
        // workspace trigger) — AGP 8.0 stopped auto-generating
        // BuildConfig unless this is explicitly turned on.
        buildConfig = true
    }
}

// Validate credentials only on the release task path. This lets debug tasks
// configure with Android's default debug signing when no private keystore exists.
tasks.configureEach {
    if (name == "preReleaseBuild") {
        doFirst {
            val missingProperties = buildList {
                if (releaseStoreFilePath == null) add("storeFile")
                if (releaseStorePassword == null) add("storePassword")
                if (releaseKeyAlias == null) add("keyAlias")
                if (releaseKeyPassword == null) add("keyPassword")
            }
            if (missingProperties.isNotEmpty()) {
                throw GradleException(
                    "Release signing requires nonblank ${missingProperties.joinToString()} " +
                        "in keystore.properties. See keystore.properties.template; do not commit secrets."
                )
            }
            if (releaseKeystoreFile?.isFile != true) {
                throw GradleException(
                    "Release signing keystore does not exist: ${releaseStoreFilePath}. " +
                        "Check storeFile in keystore.properties."
                )
            }
        }
    }
}

dependencies {
    implementation("androidx.constraintlayout:constraintlayout:2.2.2")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.6.2")
    implementation("androidx.activity:activity-ktx:1.8.2")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")
    implementation("com.alphacephei:vosk-android:0.3.75")
    implementation("androidx.core:core-splashscreen:1.0.1")

    // Added for the workspace event system (GIDEON_EVENT_SCHEMA.md) —
    // Keep the serialization compiler plugin aligned with Kotlin 1.8.21.
    // The serialization runtime has its own version and remains pinned to
    // the stable 1.5.1 release used by this Kotlin generation.
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.5.1")

    // SceneView/Filament removed — confirmed dead from the reverted
    // 3D attempt (see MainActivityUI.kt history: SurfaceView
    // compositing issues). Was also the direct cause of the D8
    // OutOfMemoryError during dex merging on-device — Filament is a
    // large native+JVM library and this build runs on the phone
    // itself, not a desktop with real headroom. Removing it fixes
    // both the build and the exact same problem a real low-budget
    // user's phone would hit at runtime.
}
