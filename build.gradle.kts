plugins {
    id("com.android.application") version "9.5.1" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
    id("com.google.gms.google-services") version "4.4.4" apply false
}

// Build output lives outside OneDrive (which locks files while it syncs them):
// %LOCALAPPDATA%\MedTrackerBuild\<module>. The signed release APK is also copied to the
// project folder as MedTracker-release.apk (see app/build.gradle.kts).
val buildRoot = File(System.getenv("LOCALAPPDATA") ?: System.getProperty("java.io.tmpdir"), "MedTrackerBuild")
allprojects {
    layout.buildDirectory.set(File(buildRoot, name))
}
