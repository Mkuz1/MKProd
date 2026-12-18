import java.io.File

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Version name comes from the repository's VERSION file; the build number from CI (or 1 locally).
val versionFile = rootProject.file("../VERSION")
val appVersionName = (System.getenv("APP_VERSION") ?: (if (versionFile.exists()) versionFile.readText().trim() else "1.0.0"))
val appVersionCode = (System.getenv("APP_VERSION_CODE") ?: "1").toInt()

android {
    namespace = "com.mkoussa.mkprod"
    compileSdk = 36
    buildToolsVersion = "36.0.0"   // what .github/workflows/android.yml installs

    defaultConfig {
        applicationId = "com.mkoussa.mkprod"
        minSdk = 26          // Android 8.0 and newer (java.util.Base64, modern Keystore)
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersionName
        resourceConfigurations += listOf("en")
    }

    // Release signing from environment variables (set by the GitHub workflow from repository
    // secrets, or by a developer locally). Without them the release build is unsigned.
    val ksPath = System.getenv("KEYSTORE_FILE")
    if (ksPath != null && File(ksPath).exists()) {
        signingConfigs {
            create("release") {
                storeFile = File(ksPath)
                storeType = "PKCS12"   // what keytool (JDK 9+) and `openssl pkcs12 -export` both produce
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (ksPath != null && File(ksPath).exists()) signingConfig = signingConfigs.getByName("release")
        }
    }

    buildFeatures {
        buildConfig = true   // BuildConfig.VERSION_NAME is used in the user agent
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true   // Robolectric screenshots
    }
}

dependencies {
    val bom = platform("androidx.compose:compose-bom:2025.05.00")
    implementation(bom)
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    // Screenshots on the JVM (no emulator): gradle :app:testDebugUnitTest -Pscreenshots
    testImplementation("org.robolectric:robolectric:4.16")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.46.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.46.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

// Screenshot tests render every main screen on phone and tablet; they are slow, so they run only
// when asked: gradle :app:testDebugUnitTest -Pscreenshots [-PshotsDir=/path] --tests '*Screenshots*'
tasks.withType<Test>().configureEach {
    if (project.hasProperty("screenshots")) {
        systemProperty("roborazzi.test.record", "true")
        systemProperty("mkprod.shots", (project.findProperty("shotsDir") as String?) ?: layout.buildDirectory.dir("screenshots").get().asFile.path)
        maxHeapSize = "3g"
        // Robolectric downloads its Android jars itself; -ProbolectricRepo=<maven url> picks a mirror.
        (project.findProperty("robolectricRepo") as String?)?.let { systemProperty("robolectric.dependency.repo.url", it) }
    } else {
        exclude("**/screenshots/**")
    }
}
