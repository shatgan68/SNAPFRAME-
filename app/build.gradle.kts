plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.snapframe"
    compileSdk = 35
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    defaultConfig {
        applicationId = "com.snapframe"
        minSdk = 23
        targetSdk = 35
        versionCode = 9
        versionName = "1.1"
    }
}
dependencies {
    implementation("androidx.activity:activity-ktx:1.9.3")
}
