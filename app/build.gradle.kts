import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val appVersion = "0.3.3"
val appCode = appVersion.split(".").let { it[0].toInt() * 10000 + it[1].toInt() * 100 + it[2].toInt() }

android {
    namespace = "app.rondo.drive"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.rondo.drive"
        minSdk = 26
        targetSdk = 35
        versionCode = appCode
        versionName = appVersion
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        // Fester Schlüssel im Repo, damit In-App-Updates immer zusammenpassen. Reiner Verteil-/Testschlüssel, nicht für den Play Store.
        // Für einen eigenen Schlüssel (z. B. Play-Upload) RP_KEYSTORE und RP_KEYSTORE_PW als Secrets setzen.
        create("release") {
            storeFile = file(System.getenv("RP_KEYSTORE") ?: "$rootDir/signing/rondo.jks")
            storePassword = System.getenv("RP_KEYSTORE_PW") ?: "rondodrive"
            keyAlias = System.getenv("RP_KEY_ALIAS") ?: "rondo"
            keyPassword = System.getenv("RP_KEYSTORE_PW") ?: "rondodrive"
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            ndk { abiFilters += setOf("arm64-v8a", "armeabi-v7a") }
            signingConfig = signingConfigs.getByName("release")
        }
    }
    // github: Updates in der App – play: Updates über den Play Store
    flavorDimensions += "store"
    productFlavors {
        create("github") { dimension = "store"; buildConfigField("boolean", "SELF_UPDATE", "true") }
        create("play") { dimension = "store"; buildConfigField("boolean", "SELF_UPDATE", "false") }
    }
    buildFeatures { buildConfig = true }
    lint { abortOnError = false; checkReleaseBuilds = false }
    testOptions { unitTests { isIncludeAndroidResources = true; isReturnDefaultValues = true } }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

dependencies {
    implementation("androidx.car.app:app:1.7.0")
    implementation("androidx.car.app:app-projected:1.7.0")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.maplibre.gl:android-sdk:11.13.5")
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-session:1.5.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("androidx.car.app:app-testing:1.7.0")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:rules:1.6.1")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}
