import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) {
        keystorePropsFile.inputStream().use { load(it) }
    }
}

val demoKeystoreFile = rootProject.file("signing/nuvora-release-demo.keystore")

android {
    namespace = "com.nuvora.boost"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.nuvora.boost"
        minSdk = 29
        targetSdk = 35
        versionCode = 3
        versionName = "1.0.2"

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        create("release") {
            val envStoreFile = System.getenv("NUVORA_KEYSTORE_PATH")
            val propStoreFile = keystoreProps.getProperty("storeFile")
            when {
                !envStoreFile.isNullOrBlank() && file(envStoreFile).exists() -> {
                    storeFile = file(envStoreFile)
                    storePassword = System.getenv("NUVORA_KEYSTORE_PASSWORD") ?: ""
                    keyAlias = System.getenv("NUVORA_KEY_ALIAS") ?: ""
                    keyPassword = System.getenv("NUVORA_KEY_PASSWORD") ?: ""
                }
                !propStoreFile.isNullOrBlank() && rootProject.file(propStoreFile).exists() -> {
                    storeFile = rootProject.file(propStoreFile)
                    storePassword = keystoreProps.getProperty("storePassword", "")
                    keyAlias = keystoreProps.getProperty("keyAlias", "")
                    keyPassword = keystoreProps.getProperty("keyPassword", "")
                }
                demoKeystoreFile.exists() -> {
                    storeFile = demoKeystoreFile
                    storePassword = "nuvoraRelease2026"
                    keyAlias = "nuvora_boost"
                    keyPassword = "nuvoraRelease2026"
                }
            }
            enableV1Signing = true
            enableV2Signing = true
            enableV3Signing = true
        }
    }

    buildTypes {
        debug {
            // Application ID stays com.nuvora.boost so the debug APK matches the target ID.
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            isCrunchPngs = false
            val relSigning = signingConfigs.getByName("release")
            if (relSigning.storeFile?.exists() == true) {
                signingConfig = relSigning
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(project(":core"))
    implementation(project(":domain"))
    implementation(project(":data"))
    implementation(project(":features:dashboard"))
    implementation(project(":features:ram"))
    implementation(project(":features:storage"))
    implementation(project(":features:battery"))
    implementation(project(":features:apps"))
    implementation(project(":features:gaming"))
    implementation(project(":features:analyzer"))
    implementation(project(":features:history"))
    implementation(project(":features:settings"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.navigation.compose)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
