import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.google.services)
}

val publicConfigProps = Properties().apply {
    listOf(rootProject.file(".env.example"), rootProject.file(".env")).forEach { f ->
        if (f.exists()) {
            f.inputStream().use { load(it) }
        }
    }
}

fun publicBuildConfigLiteral(key: String, defaultValue: String = ""): String {
    val raw = (publicConfigProps.getProperty(key) ?: System.getenv(key) ?: defaultValue)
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
        versionCode = 4
        versionName = "4.0"

        // Only public, non-secret endpoint configuration is embedded in the APK.
        // Private credentials (Canvas Client Secret, Access Token, BigBlueButton Secret)
        // are stored exclusively on the Firebase Functions backend proxy.
        buildConfigField(
            "String",
            "BACKEND_PROXY_URL",
            publicBuildConfigLiteral(
                "BACKEND_PROXY_URL",
                "https://us-central1-civic-visitor-414923.cloudfunctions.net/api"
            )
        )
        buildConfigField("String", "CANVAS_BASE_URL", publicBuildConfigLiteral("CANVAS_BASE_URL"))
        buildConfigField("String", "PUBLIC_APP_URL", publicBuildConfigLiteral("PUBLIC_APP_URL"))
    }

    val releaseKeystoreProps = Properties().apply {
        val propsFile = rootProject.file("keystore.properties")
        if (propsFile.exists()) {
            propsFile.inputStream().use { load(it) }
        }
    }

    fun releaseSigningProp(envKey: String, propKey: String): String? =
        (System.getenv(envKey)
            ?: (project.findProperty(envKey) as? String)
            ?: releaseKeystoreProps.getProperty(propKey))
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

    signingConfigs {
        create("debugConfig") {
            storeFile = file("${rootDir}/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        create("release") {
            val relStorePath = releaseSigningProp("RELEASE_STORE_FILE", "storeFile") ?: "release.keystore"
            storeFile = if (relStorePath.startsWith("/")) file(relStorePath) else rootProject.file(relStorePath)
            storePassword = releaseSigningProp("RELEASE_STORE_PASSWORD", "storePassword") ?: ""
            keyAlias = releaseSigningProp("RELEASE_KEY_ALIAS", "keyAlias") ?: "upload"
            keyPassword = releaseSigningProp("RELEASE_KEY_PASSWORD", "keyPassword") ?: ""
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debugConfig")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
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

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.annotation)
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
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.coil.compose)

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.auth)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services)
    implementation(libs.googleid)

    debugImplementation(libs.androidx.ui.tooling)
}
