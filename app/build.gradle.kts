plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.pocketpad.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.tejas.pocketpadtest"
        minSdk = 28
        targetSdk = 35
        versionCode = 12
        versionName = "1.0.11"
    }

    buildFeatures {
        buildConfig = true
    }

    flavorDimensions += "controllerProtocol"
    productFlavors {
        create("generic") {
            dimension = "controllerProtocol"
            buildConfigField("boolean", "XINPUT_EXPERIMENTAL", "false")
            resValue("string", "app_name", "PocketPad Controller")
        }
        create("xinputExperimental") {
            dimension = "controllerProtocol"
            applicationIdSuffix = ".xinputtest"
            versionNameSuffix = "-xinput-experimental"
            buildConfigField("boolean", "XINPUT_EXPERIMENTAL", "true")
            resValue("string", "app_name", "PocketPad XInput Experiment")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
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

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
