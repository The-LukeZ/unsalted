import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.room)
}

// Release version from -PreleaseVersion=1.2.3 (leading v stripped). Absent: 1 / "1.0".
// versionCode = major * 10000 + minor * 100 + patch.
val releaseVersionRule = Regex("""^(\d+)\.(\d+)\.(\d+)(-[0-9A-Za-z.]+)?$""")
val releaseVersion = providers.gradleProperty("releaseVersion").orNull?.removePrefix("v")
val releaseVersionMatch = releaseVersion?.let { value ->
    releaseVersionRule.matchEntire(value)
        ?.takeIf { it.groupValues[2].toInt() <= 99 && it.groupValues[3].toInt() <= 99 }
        ?: throw GradleException(
            "releaseVersion '$value' is invalid: use MAJOR.MINOR.PATCH or MAJOR.MINOR.PATCH-suffix " +
                "(for example 1.2.3 or 1.2.3-test), with minor and patch at most 99.",
        )
}
val appVersionName = releaseVersion ?: "1.0"
val appVersionCode = releaseVersionMatch?.let {
    val (major, minor, patch) = it.destructured
    major.toInt() * 10000 + minor.toInt() * 100 + patch.toInt()
} ?: 1

// Signing inputs: keystore.properties in the project root first, then the environment.
val keystoreProps = Properties().apply {
    providers.fileContents(rootProject.layout.projectDirectory.file("keystore.properties"))
        .asText.orNull?.let { load(it.reader()) }
}
fun signingInput(property: String, env: String): String? =
    keystoreProps.getProperty(property)?.takeIf { it.isNotBlank() }
        ?: providers.environmentVariable(env).orNull?.takeIf { it.isNotBlank() }
val signingStoreFile = signingInput("storeFile", "KEYSTORE_FILE")
val signingStorePassword = signingInput("storePassword", "KEYSTORE_PASSWORD")
val signingKeyAlias = signingInput("keyAlias", "KEY_ALIAS")
val signingKeyPassword = signingInput("keyPassword", "KEY_PASSWORD")
val hasReleaseSigning = listOf(
    signingStoreFile, signingStorePassword, signingKeyAlias, signingKeyPassword,
).all { it != null }

android {
    namespace = "com.thelukez.unsalted"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.thelukez.unsalted"
        minSdk = 33
        targetSdk = 37
        versionCode = appVersionCode
        versionName = appVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = rootProject.file(signingStoreFile!!)
                storePassword = signingStorePassword
                keyAlias = signingKeyAlias
                keyPassword = signingKeyPassword
            }
        }
    }

    buildTypes {
        release {
            if (hasReleaseSigning) signingConfig = signingConfigs.getByName("release")
            optimization {
                enable = true
                keepRules {
                    files.add(file("proguard-rules.pro"))
                }
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    androidResources {
        generateLocaleConfig = true
    }
    lint {
        baseline = file("lint-baseline.xml")
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all { test ->
                // Silence JDK warnings from third-party test deps (Robolectric native
                // loader, DataStore protobuf Unsafe). Flag exists on JDK 23+ only.
                test.jvmArgs("--enable-native-access=ALL-UNNAMED")
                if (JavaVersion.current() >= JavaVersion.VERSION_23) {
                    test.jvmArgs("--sun-misc-unsafe-memory-access=allow")
                }
            }
        }
    }
}

room3 {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    // Hilt 2.61 bundles kotlin-metadata-jvm 2.4, which cannot read Kotlin 2.5 metadata.
    ksp(libs.kotlin.metadata.jvm)
    annotationProcessor(libs.kotlin.metadata.jvm)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    implementation(libs.room.runtime)
    ksp(libs.room.compiler)
    implementation(libs.sqlite.bundled)
    implementation(libs.datastore.preferences)
    implementation(libs.coil.compose)
    implementation(libs.androidx.palette.ktx)
    implementation(libs.reorderable)
    implementation(libs.navigation3.runtime)
    implementation(libs.navigation3.ui)
    implementation(libs.kotlinx.serialization.core)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.session)
    implementation(libs.kotlinx.coroutines.guava)
    implementation(libs.jaudiotagger)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.media3.test.utils)
    testImplementation(libs.media3.test.utils.robolectric)
    testImplementation(libs.androidx.test.core.ktx)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        variant.outputs.forEach { output ->
            output.outputFileName.set("unsalted-$appVersionName.apk")
        }
    }
}
