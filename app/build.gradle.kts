// AGP 9 compiles Kotlin itself, so there is no separate Kotlin plugin here.
plugins {
    alias(libs.plugins.android.application)
}

// Release signing comes only from environment variables set by the release
// workflow (from GitHub secrets). Nothing secret is ever stored in this repo.
val releaseKeystorePath: String? = System.getenv("SIGNING_KEYSTORE_PATH")

android {
    namespace = "com.paulsidhu.thumbtext"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.paulsidhu.thumbtext"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
    }

    signingConfigs {
        if (releaseKeystorePath != null) {
            create("release") {
                storeFile = file(requireNotNull(releaseKeystorePath))
                storePassword = System.getenv("SIGNING_STORE_PASSWORD")
                keyAlias = System.getenv("SIGNING_KEY_ALIAS")
                keyPassword = System.getenv("SIGNING_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        getByName("release") {
            // Kept off on purpose: a tiny app, and easier for others to inspect.
            isMinifyEnabled = false
            if (releaseKeystorePath != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        // The release workflow builds with secrets; do not let lint block it.
        // CI runs lintDebug separately so problems still show up.
        checkReleaseBuilds = false
    }
}

dependencies {
    testImplementation(libs.junit)
    testImplementation(libs.org.json)
}
