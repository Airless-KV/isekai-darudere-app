import java.util.Properties

plugins {
    id("com.android.application")
}

// Optional Gemini API key for CloudAIAdapter fallback, read from local.properties
// (not committed to git).
val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}
val geminiApiKey = localProps.getProperty("isekai.geminiApiKey",
    localProps.getProperty("campussync.geminiApiKey", ""))

android {
    namespace = "com.airlesskv.isekaidarudere"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.airlesskv.isekaidarudere"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        buildConfigField("String", "GEMINI_API_KEY", "\"$geminiApiKey\"")
    }

    buildFeatures {
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("androidx.room:room-runtime:2.7.2")
    annotationProcessor("androidx.room:room-compiler:2.7.2")
    implementation("androidx.work:work-runtime:2.10.2")
    implementation("androidx.core:core:1.13.1")
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
    implementation("com.github.bumptech.glide:glide:4.16.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
