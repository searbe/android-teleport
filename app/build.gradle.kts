plugins {
    id("com.android.application") version "9.4.1"
}

android {
    namespace = "dev.teleport.app"
    compileSdk = 37

    defaultConfig {
        // -Pteleport.appId and -Pteleport.versionCode build a stand-in app to push in tests.
        applicationId = (findProperty("teleport.appId") as String?) ?: "dev.teleport.app"
        minSdk = 34
        targetSdk = 37
        versionCode = (findProperty("teleport.versionCode") as String?)?.toInt() ?: 10
        versionName = "0.1"
    }

    buildFeatures {
        buildConfig = true
    }
}
