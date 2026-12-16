plugins {
    id("com.android.application")
}

android {
    namespace = "app.strand.dns"
    compileSdk = 35

    buildFeatures {
        buildConfig = true
    }

    defaultConfig {
        applicationId = "app.strand.dns"
        minSdk = 24
        targetSdk = 34
        versionCode = 2
        versionName = "1.0.1"
        buildConfigField("String", "BITDRIFT_SDK_KEY", "\"${System.getenv("BITDRIFT_SDK_KEY") ?: ""}\"")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }
}

dependencies {
    implementation("io.bitdrift:capture:0.52.1")
}
