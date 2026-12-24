import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val releaseSigningFile = providers.gradleProperty("chadsPianoKitKeystoreProperties")
    .orElse(providers.environmentVariable("CHADSPIANOKIT_KEYSTORE_PROPERTIES"))
    .orNull
    ?.let { rootProject.file(it) }
val releaseSigning = releaseSigningFile?.let { file ->
    require(file.isFile) { "Release signing properties file not found: $file" }
    Properties().apply { file.inputStream().use { load(it) } }
}

android {
    namespace = "com.chad.pianokit"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.chad.pianokit"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "1.0.1"
    }

    signingConfigs {
        if (releaseSigning != null && releaseSigningFile != null) {
            fun required(key: String) = releaseSigning.getProperty(key)?.takeIf { it.isNotBlank() }
                ?: error("Missing '$key' in the release signing properties file")

            create("release") {
                storeFile = releaseSigningFile.parentFile.resolve(required("storeFile"))
                storeType = "JKS"
                storePassword = required("storePassword")
                keyAlias = required("keyAlias")
                keyPassword = required("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin { jvmToolchain(17) }

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.05.01"))
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
