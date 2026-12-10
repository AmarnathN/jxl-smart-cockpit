plugins {
    id("com.android.application")
    // The Flutter Gradle Plugin must be applied after the Android and Kotlin Gradle plugins.
    id("dev.flutter.flutter-gradle-plugin")
}

val spotifyId = providers.gradleProperty("spotifyClientId").orElse(providers.environmentVariable("SPOTIFY_CLIENT_ID")).getOrElse("")
val spotifyEnabled = spotifyId.isNotEmpty()
val spotifyAar = file("libs/spotify-app-remote.aar")
if (spotifyEnabled) {
    require(spotifyId.matches(Regex("[A-Fa-f0-9]{32}"))) { "Invalid Spotify client ID" }
    require(spotifyAar.isFile) { "Place the official App Remote AAR in android/app/libs/spotify-app-remote.aar" }
}
android {
    buildFeatures { buildConfig = true }
    sourceSets["main"].java.srcDir(if (spotifyEnabled) "../../platform/spotify/enabled" else "../../platform/spotify/disabled")

    namespace = "dev.jxl.smart_cockpit"
    compileSdk = flutter.compileSdkVersion
    ndkVersion = flutter.ndkVersion

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    defaultConfig {
        buildConfigField("String", "SPOTIFY_CLIENT_ID", "\"$spotifyId\"")
        // TODO: Specify your own unique Application ID (https://developer.android.com/studio/build/application-id.html).
        applicationId = "dev.jxl.smart_cockpit"
        // You can update the following values to match your application needs.
        // For more information, see: https://flutter.dev/to/review-gradle-config.
        minSdk = flutter.minSdkVersion
        targetSdk = flutter.targetSdkVersion
        // Uses the version code from pubspec.yaml. When using split APKs, 1000 * ABI_VERSION
        // is added automatically by Flutter. (https://developer.android.com/studio/build/configure-apk-splits#configure-APK-versions)
        // You can force using the value of versionCode by specifying the `-P force-version-code-ignoring-abi=true`
        // flag during build.
        versionCode = flutter.versionCode
        versionName = flutter.versionName
    }

    buildTypes {
        release {
            // TODO: Add your own signing config for the release build.
            // Signing with the debug keys for now, so `flutter run --release` works.
            signingConfig = signingConfigs.getByName("debug")
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
}

flutter {
    source = "../.."
}

dependencies {
    if (spotifyEnabled) {
        implementation(files(spotifyAar))
        implementation("com.google.code.gson:gson:2.10.1")
    }
}
