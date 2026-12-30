plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Release version: CI passes -PappVersion=1.2.3 (from the tag v1.2.3); local builds are "0.0.0-dev".
val appVersion = (findProperty("appVersion") as String?)?.removePrefix("v") ?: "0.0.0-dev"
val appVersionCode = Regex("""^(\d+)\.(\d+)\.(\d+)""").find(appVersion)?.destructured
    ?.let { (ma, mi, pa) -> ma.toInt() * 10000 + mi.toInt() * 100 + pa.toInt() }?.coerceAtLeast(1) ?: 1

// Signing from the environment (Gitea secrets in CI, secrets/release-keystore.env locally); never in the repo.
val keystoreFile = System.getenv("SCANWATCH_KEYSTORE")?.let { file(it) }?.takeIf { it.exists() }

android {
    namespace = "space.stecher.scanwatch"
    compileSdk = 37

    defaultConfig {
        applicationId = "space.stecher.scanwatch"
        minSdk = 31
        targetSdk = 37
        versionCode = appVersionCode
        versionName = appVersion
    }

    signingConfigs {
        if (keystoreFile != null) create("release") {
            storeFile = keystoreFile
            storePassword = System.getenv("SCANWATCH_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("SCANWATCH_KEY_ALIAS") ?: "scanwatch"
            keyPassword = System.getenv("SCANWATCH_KEY_PASSWORD") ?: System.getenv("SCANWATCH_KEYSTORE_PASSWORD")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
        }
        // Release code, debug key: measures real performance on a phone that runs a debug build (same data).
        create("profile") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
    // The WPP spec is generated from the Withings app analysis (tools/extract_ids.py).
    sourceSets["main"].assets.srcDirs("src/main/assets", "../../docs/generated")
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.08.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    testImplementation(platform("androidx.compose:compose-bom:2026.08.00"))
    testImplementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.activity:activity-compose:1.12.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.10.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("androidx.core:core-ktx:1.19.0")
    implementation("androidx.work:work-runtime-ktx:2.11.2")
    implementation("androidx.documentfile:documentfile:1.1.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
}
