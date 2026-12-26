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
    testOptions {
        // Robolectric reads the app's resources for the store screenshots.
        unitTests.isIncludeAndroidResources = true
    }
    androidResources {
        // Lists the languages with values-xx/ for the system's per-app language settings
        // (Android 13+); res/resources.properties names what plain values/ is in.
        generateLocaleConfig = true
    }
}

// The store listing's icon and screenshots (src/test/.../screenshots/) are drawn by Robolectric
// and written into fastlane/ by `mise run screenshots`, which passes -Pfindap.screenshots. Other
// test runs leave them out: they are slow, and Robolectric downloads an Android image for them.
val screenshots = providers.gradleProperty("findap.screenshots").isPresent

tasks.withType<Test>().configureEach {
    if (screenshots) {
        systemProperty("roborazzi.test.record", "true")
        // Draws elevation shadows as a device does.
        systemProperty("robolectric.pixelCopyRenderMode", "hardware")
    } else {
        exclude("**/screenshots/**")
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
    // The activity the screenshot tests draw in; debug builds only.
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    testImplementation(libs.junit)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
}
