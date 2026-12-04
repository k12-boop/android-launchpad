import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.secrets)
}

val envProps = Properties().apply {
    listOf(rootProject.file(".env.example"), rootProject.file(".env")).forEach { f ->
        if (f.exists()) {
            f.inputStream().use { load(it) }
        }
    }
}

fun envBuildConfigLiteral(key: String): String {
    val raw = (envProps.getProperty(key) ?: System.getenv(key) ?: "")
        .trim()
        .removeSurrounding("\"")
        .removeSurrounding("'")
    val escaped = raw.replace("\\", "\\\\").replace("\"", "\\\"")
    return "\"$escaped\""
}

android {
    namespace = "com.example"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.aistudio.canvaslaunchpad.vkmxqt"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        buildConfigField("String", "BBB_SECRET", envBuildConfigLiteral("BBB_SECRET"))
        buildConfigField("String", "BBB_URL", envBuildConfigLiteral("BBB_URL"))
        buildConfigField("String", "CANVAS_ACCESS_TOKEN", envBuildConfigLiteral("CANVAS_ACCESS_TOKEN"))
        buildConfigField("String", "CANVAS_BASE_URL", envBuildConfigLiteral("CANVAS_BASE_URL"))
        buildConfigField("String", "CANVAS_CLIENT_ID", envBuildConfigLiteral("CANVAS_CLIENT_ID"))
        buildConfigField("String", "CANVAS_CLIENT_SECRET", envBuildConfigLiteral("CANVAS_CLIENT_SECRET"))
        buildConfigField("String", "CANVAS_SCOPES", envBuildConfigLiteral("CANVAS_SCOPES"))
        buildConfigField("String", "PUBLIC_APP_URL", envBuildConfigLiteral("PUBLIC_APP_URL"))
    }

    signingConfigs {
        create("debugConfig") {
            storeFile = file("${rootDir}/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        create("release") {
            storeFile = file("${rootDir}/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debugConfig")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

secrets {
    propertiesFileName = ".env"
    defaultPropertiesFileName = ".env.example"
    ignoreList.add(".*")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.browser)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.coil.compose)
    debugImplementation(libs.androidx.ui.tooling)
}
