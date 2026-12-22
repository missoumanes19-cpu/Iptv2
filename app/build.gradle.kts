plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.anes.tv"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.anes.tv"
        minSdk = 24
        targetSdk = 35
        versionCode = (project.findProperty("appVersionCode") as String?)?.toIntOrNull() ?: 2
        versionName = (project.findProperty("appVersionName") as String?) ?: "2.0.0"

        // FFmpeg LGPL AAR currently publishes 64-bit Android ABIs.
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }

    buildTypes {
        debug { applicationIdSuffix = ".debug" }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Signed with ~/.android/debug.keystore, which the CI workflow replaces with your
            // fixed key (ANDROID_KEYSTORE_BASE64 secret) so new APKs update the installed app.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    buildFeatures { compose = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
        // LibVLC and FFmpegKit both ship the C++ runtime; the APK can hold only one copy.
        jniLibs.pickFirsts += "lib/*/libc++_shared.so"
    }
    lint { abortOnError = false }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.11.00"))
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.fragment:fragment:1.8.5")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.videolan.android:libvlc-all:3.6.0")
    // LGPL-3.0 build only; deliberately do not use any *-gpl artifact.
    implementation("dev.ffmpegkit-maintained:ffmpeg-kit-full:8.1.7")
    // FFmpegKit calls this at runtime but does not pull it in.
    implementation("com.arthenica:smart-exception-java:0.2.1")
    implementation("io.coil-kt:coil-compose:2.7.0")

    val media3 = "1.5.0"
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-exoplayer-hls:$media3")
    implementation("androidx.media3:media3-ui:$media3")
    implementation("androidx.media3:media3-transformer:$media3")
    implementation("androidx.media3:media3-datasource-okhttp:$media3")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
