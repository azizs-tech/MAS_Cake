plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val apiBaseUrl = providers.gradleProperty("MASCAKE_BASE_URL")
    .orElse(providers.environmentVariable("MASCAKE_BASE_URL"))
fun quotedUrl(value: String): String {
    require(value.startsWith("http://") || value.startsWith("https://")) { "MASCAKE_BASE_URL must be an HTTP(S) URL" }
    return "\"" + value.trimEnd('/').replace("\\", "\\\\").replace("\"", "\\\"") + "/\""
}

android {
    namespace = "com.example.mas_cake1"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.mas_cake1"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            buildConfigField("String", "BASE_URL", quotedUrl(apiBaseUrl.getOrElse("http://10.0.2.2:8080/")))
        }
        release {
            buildConfigField("String", "BASE_URL", quotedUrl(apiBaseUrl.getOrElse("https://localhost/")))
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.retrofit)
    implementation(libs.retrofit.gson)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.coroutines.android)

    // Icons
    implementation(libs.androidx.compose.material.icons.extended)

    // Coil (image loading)
    implementation(libs.coil.compose)

    // Lottie animations (splash + success screen)
    implementation(libs.lottie.compose)

    testImplementation(libs.junit)
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    testImplementation("org.json:json:20240303")
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
