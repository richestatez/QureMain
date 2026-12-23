plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val assistantBackendUrl = providers.gradleProperty("QURE_ASSISTANT_BACKEND_URL").orElse("").get()
require(assistantBackendUrl.isEmpty() || assistantBackendUrl.startsWith("https://")) {
    "QURE_ASSISTANT_BACKEND_URL must use HTTPS."
}
val escapedAssistantBackendUrl = assistantBackendUrl
    .replace("\\", "\\\\")
    .replace("\"", "\\\"")

// Apply Google Services only when the project owner supplies google-services.json.
if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}

android {
    namespace = "com.amdroid.qure"
    compileSdk = 35
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    defaultConfig {
        applicationId = "com.amdroid.qure"
        minSdk = 26
        targetSdk = 35
        versionCode = 3
        versionName = "1.3.0"
        buildConfigField("String", "QURE_ASSISTANT_BACKEND_URL", "\"$escapedAssistantBackendUrl\"")
    }
    buildFeatures { compose = true; buildConfig = true }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.mlkit:genai-prompt:1.0.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
