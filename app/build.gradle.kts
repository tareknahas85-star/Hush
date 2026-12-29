plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.tarek.blocknumber"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.tarek.blocknumber"
        minSdk = 29
        targetSdk = 35
        versionCode = 5
        versionName = "3.0.1"
    }

    buildFeatures {
        viewBinding = true
    }

    // One fixed signing key for every build. CI points HUSH_KEYSTORE at the key
    // from the DEBUG_KEYSTORE_B64 secret; without it each CI run signed with a
    // fresh random key and Android refused to install the update over the old
    // app. Local builds fall back to the machine's default debug key.
    signingConfigs {
        getByName("debug") {
            val ks = System.getenv("HUSH_KEYSTORE")
            if (!ks.isNullOrBlank() && file(ks).exists()) {
                storeFile = file(ks)
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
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
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    testImplementation("junit:junit:4.13.2")
}
