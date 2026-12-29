plugins {
    id("com.android.application") version "9.0.1"
}

android {
    namespace = "app.scrollsilk.android"
    compileSdk = 37

    defaultConfig {
        applicationId = "app.scrollsilk.android"
        minSdk = 34
        targetSdk = 37
        versionCode = 10
        versionName = "0.2.0-preview"
    }
}

android.compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    implementation("androidx.core:core:1.18.0")
}
