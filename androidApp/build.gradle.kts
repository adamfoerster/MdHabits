import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.ksp)
}

// From app.version in gradle.properties; 0.30.2 becomes 3002 (MAJOR*10000 + MINOR*100 + PATCH).
val appVersionName: String = providers.gradleProperty("app.version").get()
val appVersionCode: Int = appVersionName.split(".").let { (major, minor, patch) ->
    major.toInt() * 10_000 + minor.toInt() * 100 + patch.toInt()
}

// Release signing: the four mdhabits.* properties from ~/.gradle/gradle.properties (values are never read by checks or printed).
val keystorePath = providers.gradleProperty("mdhabits.keystore").orNull?.takeIf { it.isNotBlank() }
val storePasswordValue = providers.gradleProperty("mdhabits.keystore.password").orNull?.takeIf { it.isNotBlank() }
val keyAliasValue = providers.gradleProperty("mdhabits.key.alias").orNull?.takeIf { it.isNotBlank() }
val keyPasswordValue = providers.gradleProperty("mdhabits.key.password").orNull?.takeIf { it.isNotBlank() }
val keystoreFile = keystorePath?.let(::file)
val canSign = keystoreFile != null && keystoreFile.exists() &&
    storePasswordValue != null && keyAliasValue != null && keyPasswordValue != null

if (!canSign) {
    tasks.matching { it.name == "assembleRelease" || it.name == "bundleRelease" }.configureEach {
        doLast {
            logger.warn(
                "UNSIGNED release: set mdhabits.keystore, mdhabits.keystore.password, " +
                    "mdhabits.key.alias and mdhabits.key.password in ~/.gradle/gradle.properties " +
                    "(and make sure the keystore file exists) to sign.",
            )
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_11
    }
}
dependencies {
    implementation(projects.shared)

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.health.connect)
    implementation(libs.androidx.glance.appwidget)
    // Lets Gemini add tasks by voice (Android 16+): see appfunctions/TaskAppFunctionService.kt.
    implementation(libs.androidx.appfunctions)
    ksp(libs.androidx.appfunctions.compiler)

    implementation(libs.compose.uiToolingPreview)
    debugImplementation(libs.compose.uiTooling)
}

android {
    namespace = "com.adamfoerster.mdhabits"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.adamfoerster.mdhabits"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = appVersionCode
        versionName = appVersionName
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    // The upload key never enters the repo: the four properties come from ~/.gradle/gradle.properties.
    // Without them (or without the keystore file) the release builds unsigned and says so.
    signingConfigs {
        if (canSign) {
            create("release") {
                storeFile = keystoreFile
                storePassword = storePasswordValue
                keyAlias = keyAliasValue
                keyPassword = keyPasswordValue
            }
        }
    }
    buildTypes {
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}