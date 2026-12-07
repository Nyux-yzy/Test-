plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.nexora.touchengine"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.nexora.touchengine"
        minSdk = 23
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
    }
}

dependencies {
    implementation("dev.rikka.shizuku:api:13.1.5")
}
