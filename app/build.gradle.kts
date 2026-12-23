plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

fun env(name: String): String? = providers.environmentVariable(name).orNull?.ifEmpty { null }

/** Which build is installed, shown in Settings: "v1.2.0" if published, "PR #45 · 0ac8aea" from CI. */
fun buildLabel(): String {
    val version = providers.gradleProperty("jeevesVersionName").orNull
    if (version != null) return "v$version"
    val commit = env("JEEVES_COMMIT")?.take(7) ?: return "local"
    return env("JEEVES_PR")?.let { "PR #$it · $commit" } ?: commit
}

android {
    namespace = "io.github.rya112.jeeves"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "io.github.rya112.jeeves"
        minSdk = 26
        targetSdk = 37
        // The release workflow passes the tag's version (vX.Y.Z); elsewhere, a development version.
        versionCode = providers.gradleProperty("jeevesVersionCode").map(String::toInt).getOrElse(1)
        versionName = providers.gradleProperty("jeevesVersionName").getOrElse("0.0.0-dev")
        buildConfigField("String", "LABEL", "\"${buildLabel()}\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // The APK to try on the phone: the release build, not debuggable, with the test key.
            // Without the property the APK comes out unsigned, for scripts/sign-apk.sh.
            if (providers.gradleProperty("jeevesTestKey").isPresent) signingConfig = signingConfigs.getByName("debug")
        }
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    // The list of dependencies that goes encrypted into the APK, readable only by Google Play.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    lint {
        warningsAsErrors = true
        checkDependencies = true
        // Dependabot takes care of new versions.
        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion", "OldTargetApi")
    }
}

kotlin {
    compilerOptions {
        allWarningsAsErrors = true
    }
}

dependencies {
    implementation(project(":core"))
    implementation(platform(libs.compose.bom))
    implementation(libs.activity.compose)
    implementation(libs.compose.material3)
    implementation(libs.core.ktx)
    implementation(libs.core.splashscreen)
    implementation(libs.play.services.auth)
}
