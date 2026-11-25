plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

// Debug preview: set TALLY_USE_MOCK_DATA=true; omit it or set false to use the normal data store.
val useMockData = providers.environmentVariable("TALLY_USE_MOCK_DATA")
    .orNull
    ?.equals("true", ignoreCase = true) == true

val testing = providers.environmentVariable("TALLY_TESTING").orNull?.equals("true", ignoreCase = true) == true

android {
    namespace = "com.jp.freedom"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.jp.freedom"
        minSdk = 26
        targetSdk = 36
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    buildTypes {
        getByName("debug") {
            buildConfigField("boolean", "TESTING", testing.toString())
            buildConfigField("boolean", "USE_MOCK_DATA", useMockData.toString())
        }
        getByName("release") {
            buildConfigField("boolean", "TESTING", "false")
            buildConfigField("boolean", "USE_MOCK_DATA", "false")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.activity.compose)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.json)
    androidTestImplementation(libs.junit)
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test:core:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}

