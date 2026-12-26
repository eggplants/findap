plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.aboutlibraries)
}

// The version comes from the latest `v<versionName>-<versionCode>` tag: v1.2.3-1 builds as
// versionName 1.2.3 and versionCode 1. Commits past the tag keep its versionCode and get git
// describe's suffix in the name (1.2.3-4-gabcdef0, -dirty with uncommitted changes); no tag at
// all is 0.0.0 and 1. Android refuses to update to a lower versionCode, so bump it on every tag.
// F-Droid edits the checkout before it builds, so a recipe would pass -Pfindap.noDirty to keep
// the name equal to the tag's.
val dirtyFlag = if (providers.gradleProperty("findap.noDirty").isPresent) null else "--dirty"

val gitDescribe: String = runCatching {
    providers
        .exec {
            commandLine(
                listOfNotNull("git", "describe", "--tags", "--match", "v[0-9]*-[0-9]*", dirtyFlag),
            )
            isIgnoreExitValue = true
        }
        .standardOutput
        .asText
        .get()
        .trim()
}
    .getOrDefault("")

val gitVersion = Regex("""^v(\d+\.\d+\.\d+)-(\d+)(.*)$""").find(gitDescribe)?.destructured

val gitVersionName: String = gitVersion?.let { (name, _, rest) -> name + rest } ?: "0.0.0"

val gitVersionCode: Int =
    gitVersion?.let { (_, code, _) ->
        // Android requires a versionCode of at least 1.
        code.toInt().also { require(it >= 1) { "versionCode must be 1 or more: $gitDescribe" } }
    } ?: 1

android {
    namespace = "io.github.eggplants.findap"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "io.github.eggplants.findap"
        minSdk = 26
        targetSdk = 37
        versionCode = gitVersionCode
        versionName = gitVersionName
    }

    // The release key comes from the environment (the release workflow decodes it from secrets).
    // Without it the release APK is left unsigned.
    val releaseKeystore = providers.environmentVariable("FINDAP_KEYSTORE_FILE").orNull
    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = providers.environmentVariable("FINDAP_KEYSTORE_PASSWORD").get()
                keyAlias = providers.environmentVariable("FINDAP_KEY_ALIAS").get()
                keyPassword = providers.environmentVariable("FINDAP_KEY_PASSWORD").get()
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            optimization {
                enable = true
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    androidResources {
        // Lists the languages with values-xx/ for the system's per-app language settings
        // (Android 13+); res/resources.properties names what plain values/ is in.
        generateLocaleConfig = true
    }
}

// The license list of the Maven dependencies, for the about screen. Offline, so that the build
// reads nothing but the POMs and gives the same list every time.
aboutLibraries {
    offlineMode = true
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.datastore.preferences)
    // The license screen for the Maven dependencies.
    implementation(libs.aboutlibraries.compose.m3)
    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
}
