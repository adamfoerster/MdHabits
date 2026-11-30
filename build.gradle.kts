plugins {
    // this is necessary to avoid the plugins to be loaded multiple times
    // in each subproject's classloader
    alias(libs.plugins.androidApplication) apply false
    alias(libs.plugins.androidMultiplatformLibrary) apply false
    alias(libs.plugins.composeMultiplatform) apply false
    alias(libs.plugins.composeCompiler) apply false
    alias(libs.plugins.kotlinJvm) apply false
    alias(libs.plugins.kotlinMultiplatform) apply false
    alias(libs.plugins.ksp) apply false
}

/**
 * The version, the changelog, the release notes and the iOS project are one statement that drifts
 * apart when nothing checks it. Inputs are read into providers first so the action is
 * configuration-cache safe.
 */
val verifyVersion = tasks.register("verifyVersion") {
    group = "verification"
    description = "Checks that CHANGELOG.md, ReleaseNotes.kt and the iOS project match app.version."

    val declared = providers.gradleProperty("app.version")
    val changelog = providers.fileContents(layout.projectDirectory.file("CHANGELOG.md")).asText
    val pbxproj = providers.fileContents(
        layout.projectDirectory.file("iosApp/iosApp.xcodeproj/project.pbxproj"),
    ).asText
    val notes = providers.fileContents(
        layout.projectDirectory.file(
            "shared/src/commonMain/kotlin/com/adamfoerster/mdhabits/core/releasenotes/ReleaseNotes.kt",
        ),
    ).asText

    doLast {
        val version = declared.orNull ?: error("app.version is missing from gradle.properties.")
        val code = version.split(".").let { (ma, mi, pa) -> ma.toInt() * 10_000 + mi.toInt() * 100 + pa.toInt() }
        val project = pbxproj.orNull ?: error("iosApp/iosApp.xcodeproj/project.pbxproj is missing.")

        val newest = Regex("""^### (\d+\.\d+\.\d+)""", RegexOption.MULTILINE)
            .find(changelog.orNull ?: error("CHANGELOG.md is missing."))?.groupValues?.get(1)
            ?: error("CHANGELOG.md has no heading like \"### 0.1.0 — Title\".")
        check(newest == version) {
            "app.version is $version but CHANGELOG.md's newest entry is $newest."
        }

        val noted = Regex("""version = "(\d+\.\d+\.\d+)"""")
            .find(notes.orNull ?: error("ReleaseNotes.kt is missing."))?.groupValues?.get(1)
            ?: error("ReleaseNotes.kt has no version entry.")
        check(noted == version) {
            "app.version is $version but the newest ReleaseNotes.kt entry is $noted."
        }

        val marketing = Regex("""MARKETING_VERSION = (\d+\.\d+\.\d+);""")
            .findAll(project).map { it.groupValues[1] }.toList()
        check(marketing.size == 2) {
            "Expected MARKETING_VERSION in both iOS build configurations, found ${marketing.size}."
        }
        check(marketing.all { it == version }) {
            "app.version is $version but the iOS MARKETING_VERSION says ${marketing.distinct()}."
        }

        val codes = Regex("""CURRENT_PROJECT_VERSION = (\d+);""")
            .findAll(project).map { it.groupValues[1].toInt() }.toList()
        check(codes.size == 2) {
            "Expected CURRENT_PROJECT_VERSION in both iOS build configurations, found ${codes.size}."
        }
        check(codes.all { it == code }) {
            "app.version $version implies versionCode $code but the iOS CURRENT_PROJECT_VERSION says ${codes.distinct()}."
        }
    }
}

tasks.register("verify") {
    group = "verification"
    description = "The gate: version agreement, JVM tests and compile checks."
    dependsOn(
        verifyVersion,
        ":shared:testAndroidHostTest",
        ":shared:desktopTest",
        ":shared:assembleAndroidMain",
        ":desktopApp:compileKotlin",
    )
}