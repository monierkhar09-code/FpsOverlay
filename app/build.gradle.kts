plugins { id("com.android.application") }

android {
    namespace = "com.fpsoverlay"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.fpsoverlay"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1.1"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
