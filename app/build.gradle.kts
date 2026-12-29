plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.gms.google-services")
}

// Release signing values live in C:\Users\<you>\.gradle\gradle.properties,
// outside this project, so the key and its passwords never enter the project folder.
val keystorePath = providers.gradleProperty("MEDTRACKER_KEYSTORE").orNull
val hasReleaseKey = keystorePath != null && file(keystorePath).exists()

android {
    namespace = "com.yuval.medtracker"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.yuval.medtracker"
        minSdk = 26
        targetSdk = 37
        versionCode = 39
        versionName = "3.26"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (hasReleaseKey) {
            create("release") {
                storeFile = file(keystorePath!!)
                storePassword = providers.gradleProperty("MEDTRACKER_KEYSTORE_PASSWORD").get()
                keyAlias = providers.gradleProperty("MEDTRACKER_KEY_ALIAS").get()
                keyPassword = providers.gradleProperty("MEDTRACKER_KEY_PASSWORD").get()
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (hasReleaseKey) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.09.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core:1.7.8")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.10.0")
    implementation("androidx.navigation:navigation-compose:2.10.2")

    implementation(platform("com.google.firebase:firebase-bom:35.1.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.11.0")

    implementation("androidx.credentials:credentials:1.6.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.6.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.2.1")

    // Home screen widget
    implementation("androidx.glance:glance-appwidget:1.2.0")
    implementation("androidx.work:work-runtime-ktx:2.12.0")

    testImplementation("junit:junit:4.13.2")
}

// After a release build, put a copy of the signed APK in the project folder, easy to find and send.
val copyReleaseApk by tasks.registering {
    val apk = layout.buildDirectory.file("outputs/apk/release/app-release.apk")
    val target = rootProject.layout.projectDirectory.file("MedTracker-release.apk")
    doLast { apk.get().asFile.copyTo(target.asFile, overwrite = true) }
}
tasks.matching { it.name == "assembleRelease" }.configureEach { finalizedBy(copyReleaseApk) }
