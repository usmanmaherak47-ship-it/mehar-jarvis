plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

fun configuredValue(name: String): String? =
    providers.gradleProperty(name).orNull ?: providers.environmentVariable(name).orNull

fun buildConfigString(value: String): String =
    "\"${value.replace("\\", "\\\\").replace("\"", "\\\"")}\""

val releaseStorePath = configuredValue("MEHAR_RELEASE_STORE_FILE")
val releaseStorePassword = configuredValue("MEHAR_RELEASE_STORE_PASSWORD")
val releaseKeyAlias = configuredValue("MEHAR_RELEASE_KEY_ALIAS")
val releaseKeyPassword = configuredValue("MEHAR_RELEASE_KEY_PASSWORD")
val releaseCertSha256 = configuredValue("MEHAR_RELEASE_CERT_SHA256")?.replace(":", "")?.uppercase().orEmpty()
val releaseSigningReady = listOf(releaseStorePath, releaseStorePassword, releaseKeyAlias, releaseKeyPassword).all { !it.isNullOrBlank() }

android {
    namespace = "com.mehar.jarvis"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.mehar.jarvis"
        minSdk = 26
        targetSdk = 34
        versionCode = 100
        versionName = "9.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "PINNED_RELEASE_CERT_SHA256", buildConfigString(releaseCertSha256))
    }

    signingConfigs {
        create("release") {
            if (releaseSigningReady) {
                storeFile = file(releaseStorePath!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (releaseSigningReady) {
                signingConfig = signingConfigs.getByName("release")
            }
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

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    lint {
        disable += "NullSafeMutableLiveData"
    }
}

dependencies {
    implementation(project(":core"))
    implementation(project(":core-security"))
    implementation(project(":core-network"))
    implementation(project(":core-database"))
    implementation(project(":ai-gemini"))
    implementation(project(":voice-engine"))
    implementation(project(":speech-recognition"))
    implementation(project(":owner-memory"))
    implementation(project(":agent-engine"))
    implementation(project(":phone-automation"))
    implementation(project(":screen-vision"))
    implementation(project(":browser"))
    implementation(project(":dashboard"))
    implementation(project(":integrations"))
    implementation(project(":settings"))

    implementation(platform("androidx.compose:compose-bom:2024.09.03"))
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.fragment:fragment-ktx:1.8.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.navigation:navigation-compose:2.8.3")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")

    testImplementation("junit:junit:4.13.2")
}
