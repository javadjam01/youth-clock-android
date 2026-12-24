plugins {
    id("com.android.application")
}

android {
    namespace = "io.github.javadjam01.youthclock"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.javadjam01.youthclock"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            vcsInfo {
                include = false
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

    packaging {
        resources {
            // Kotlin compiler/reflection metadata is unused at runtime.
            excludes += setOf(
                "kotlin/**",
                "META-INF/version-control-info.textproto",
            )
        }
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
