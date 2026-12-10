plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val releaseVersionCode = providers.gradleProperty("VERSION_CODE").orElse("2").get().toInt()
val releaseVersionName = providers.gradleProperty("VERSION_NAME").orElse("0.1.2").get()

android {
    namespace = "com.example.discordmacro"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.example.discordmacro"
        minSdk = 24
        targetSdk = 34
        versionCode = releaseVersionCode
        versionName = releaseVersionName
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.appcompat:appcompat:1.7.0")
}
