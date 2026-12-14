plugins { id("com.android.application") }
android {
    namespace = "com.tehnologydd.spaceduel"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.tehnologydd.spaceduel"
        minSdk = 26
        targetSdk = 34
        versionCode = 3
        versionName = "0.1.2"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
dependencies { testImplementation("junit:junit:4.13.2") }
