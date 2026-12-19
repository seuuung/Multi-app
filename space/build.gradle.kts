plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.multiclone.space"
    compileSdk = 35
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    defaultConfig {
        minSdk = 30
        targetSdk = 35
        versionCode = 2
        versionName = "2"
    }
}
