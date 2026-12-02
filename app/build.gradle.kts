import java.io.FileInputStream
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Load .env first, with env.properties kept as a backwards-compatible fallback.
val envFile = listOf(rootProject.file(".env"), rootProject.file("env.properties"))
    .firstOrNull { it.exists() }
val env = Properties().apply {
    if (envFile != null) load(FileInputStream(envFile))
}
fun envString(key: String, fallback: String = "") =
    "\"${(env[key] as? String)?.trim()?.takeIf { it.isNotEmpty() }?.replace("\\", "\\\\")?.replace("\"", "\\\"") ?: fallback}\""
fun envBoolean(key: String, fallback: String = "false") =
    (env[key] as? String)?.trim()?.lowercase()?.takeIf { it == "true" || it == "false" } ?: fallback

val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) load(FileInputStream(keystorePropsFile))
}

android {
    namespace = "com.splashcontroll.v2"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    signingConfigs {
        if (keystorePropsFile.exists()) {
            create("release") {
                storeFile = (keystoreProps["storeFile"] as? String)?.let { rootProject.file(it) }
                storePassword = keystoreProps["storePassword"] as? String ?: ""
                keyAlias = keystoreProps["keyAlias"] as? String ?: ""
                keyPassword = keystoreProps["keyPassword"] as? String ?: ""
            }
        }
    }

    defaultConfig {
        applicationId = "com.splashcontroll.app.v2"
        minSdk = 24
        targetSdk = 36
        versionCode = 3
        versionName = "2.1.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "API_BASE_URL", envString("API_BASE_URL", "https://api.example.com"))
        buildConfigField("String", "TEAM_SHARE_BASE_URL", envString("TEAM_SHARE_V2_BASE_URL", "https://splashcontroll-equipa-v2.splashcontroll-team-portal.workers.dev"))
        buildConfigField("String", "GITHUB_UPDATE_REPO", envString("GITHUB_UPDATE_REPO", "Vicboop/SplashControll-V2"))
        buildConfigField("boolean", "SHOW_DEMO_CODES", envBoolean("SHOW_DEMO_CODES", "false"))
        buildConfigField("String", "APP_ENV", envString("APP_ENV", "production"))
        buildConfigField("String", "APP_NAME", envString("APP_NAME", "SplashControll V2"))
        buildConfigField("String", "FIREBASE_API_KEY", envString("FIREBASE_API_KEY"))
        buildConfigField("String", "FIREBASE_APPLICATION_ID", envString("FIREBASE_APPLICATION_ID"))
        buildConfigField("String", "FIREBASE_PROJECT_ID", envString("FIREBASE_PROJECT_ID"))
        buildConfigField("String", "FIREBASE_STORAGE_BUCKET", envString("FIREBASE_STORAGE_BUCKET"))
        buildConfigField("String", "FIREBASE_GCM_SENDER_ID", envString("FIREBASE_GCM_SENDER_ID"))
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = if (keystorePropsFile.exists()) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.kotlinx.coroutines.play.services)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
