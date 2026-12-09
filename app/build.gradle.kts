plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.markbencze.apktoolkit"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.markbencze.apktoolkit"
        minSdk = 29
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"

        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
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
        jniLibs {
            // Ensures native executables packaged as lib*.so are extracted to nativeLibraryDir with +x permissions
            useLegacyPackaging = true
        }
        resources {
            excludes += listOf(
                "META-INF/INDEX.LIST",
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE*",
                "META-INF/NOTICE*",
                "META-INF/*.SF",
                "META-INF/*.DSA",
                "META-INF/*.RSA",
                "META-INF/versions/**",
                "META-INF/OSGI-INF/**",
                // Exclude desktop aapt2 binaries bundled inside apktool-lib JAR to save ~60MB and avoid conflicts
                "prebuilt/linux/**",
                "prebuilt/macosx/**",
                "prebuilt/windows/**"
            )
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.foundation)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.coroutines.android)

    // Core APKTool 3.0.3 engine (uses aapt2 exclusively + automatic baksmali API detection)
    implementation(libs.apktool.lib) {
        exclude(group = "xmlpull", module = "xmlpull")
        exclude(group = "xpp3", module = "xpp3")
    }

    // Official Google apksig library for V1/V2/V3 APK signing & signature verification
    implementation(libs.android.apksig)

    // BouncyCastle for generating self-signed X.509 signing certificates on-device
    implementation(libs.bouncycastle.bcpkix)

    // JSON persistence for framework profiles and project metadata
    implementation(libs.google.gson)

    // Stub javax.imageio.ImageIO & java.awt.image.BufferedImage for Android ART runtime
    implementation(files("libs/imageio-stub.jar"))

    debugImplementation(libs.androidx.ui.tooling)
}
