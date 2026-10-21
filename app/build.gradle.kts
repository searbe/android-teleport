plugins {
    id("com.android.application") version "9.4.1"
}

android {
    namespace = "dev.teleport.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "dev.teleport.app"
        minSdk = 34
        targetSdk = 37
        versionCode = 1
        versionName = "0.1"
    }

    buildFeatures {
        buildConfig = true
    }
}
