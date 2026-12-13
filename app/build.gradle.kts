import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.tobot.x"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.tobot.x"
        minSdk = 30
        targetSdk = 36
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionName = "0.4"
    }

    signingConfigs {
        create("personal") {
            val path = System.getenv("X_KEYSTORE_FILE")
            if (path != null) {
                storeFile = file(path)
                storeType = "PKCS12"
                storePassword = System.getenv("X_KEYSTORE_PASSWORD")
                keyAlias = "x"
                keyPassword = System.getenv("X_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("personal")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // Kişisel kullanım: lint uyarıları derlemeyi durdurmasın.
    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}
