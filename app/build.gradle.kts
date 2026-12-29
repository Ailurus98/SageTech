plugins { alias(libs.plugins.android.application) }
android {
    namespace = "com.example.sagetech"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.example.sagetech"
        minSdk = 28
        targetSdk = 35
        versionCode = 4
        versionName = "2.2.0"
    }
}
