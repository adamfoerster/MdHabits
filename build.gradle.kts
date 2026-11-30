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

        val changelogText = changelog.orNull ?: error("CHANGELOG.md is missing.")
        check(Regex("""^## \[Unreleased]""", RegexOption.MULTILINE).containsMatchIn(changelogText)) {
            "CHANGELOG.md has no \"## [Unreleased]\" section."
        }
        check(Regex("""^### \d""", RegexOption.MULTILINE).find(changelogText) == null) {
            "CHANGELOG.md still has a legacy \"### 0.1.0 — Title\" heading; use \"## [0.1.0] - 2026-01-01\"."
        }
        val newest = Regex("""^## \[(\d+\.\d+\.\d+)] - \d{4}-\d{2}-\d{2}""", RegexOption.MULTILINE)
            .find(changelogText)?.groupValues?.get(1)
            ?: error("CHANGELOG.md has no heading like \"## [0.1.0] - 2026-01-01\".")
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

/**
 * The upload key must never enter the repo. Checks file names, key names and the build file's shape;
 * it never reads a mdhabits.* value.
 */
val verifySigningHygiene = tasks.register("verifySigningHygiene") {
    group = "verification"
    description = "Checks that no signing key or secret is in the repo and the build reads the mdhabits.* properties."

    val keyFiles = fileTree(layout.projectDirectory) {
        include("**/*.jks", "**/*.keystore", "**/*.p12", "**/*.pfx")
        exclude("**/build/**", "**/.gradle/**", "**/.kotlin/**", "**/.git/**", "**/.idea/**", "**/node_modules/**")
    }
    val rootProps = providers.fileContents(layout.projectDirectory.file("gradle.properties")).asText
    val appProps = providers.fileContents(layout.projectDirectory.file("androidApp/gradle.properties")).asText
    val buildFile = providers.fileContents(layout.projectDirectory.file("androidApp/build.gradle.kts")).asText

    doLast {
        val found = keyFiles.files.map { it.name }
        check(found.isEmpty()) { "Signing key file(s) in the project: $found. Keep keys outside the repo." }

        val keyLine = Regex("""^\s*mdhabits\.(keystore|key)""", RegexOption.MULTILINE)
        listOf("gradle.properties" to rootProps, "androidApp/gradle.properties" to appProps).forEach { (name, text) ->
            check(!keyLine.containsMatchIn(text.orNull ?: "")) {
                "$name defines a mdhabits.keystore*/mdhabits.key.* property. Put it in ~/.gradle/gradle.properties."
            }
        }

        val build = buildFile.orNull ?: error("androidApp/build.gradle.kts is missing.")
        check(!Regex("""(storePassword|keyPassword|keyAlias)\s*=\s*"""").containsMatchIn(build)) {
            "androidApp/build.gradle.kts assigns a literal signing secret."
        }
        listOf("mdhabits.keystore", "mdhabits.keystore.password", "mdhabits.key.alias", "mdhabits.key.password").forEach {
            check(build.contains("providers.gradleProperty(\"$it\")")) {
                "androidApp/build.gradle.kts does not read providers.gradleProperty(\"$it\")."
            }
        }
        check(build.contains("signingConfig = signingConfigs.findByName(\"release\")")) {
            "The release build type must set signingConfig = signingConfigs.findByName(\"release\")."
        }
    }
}

val verifyReleaseConfig = tasks.register("verifyReleaseConfig") {
    group = "verification"
    description = "Checks that the Android release is minified and proguard-rules.pro has the rules for code reached by name."

    val buildFile = providers.fileContents(layout.projectDirectory.file("androidApp/build.gradle.kts")).asText
    val rules = providers.fileContents(layout.projectDirectory.file("androidApp/proguard-rules.pro")).asText

    doLast {
        val build = buildFile.orNull ?: error("androidApp/build.gradle.kts is missing.")
        listOf(
            "isMinifyEnabled = true",
            "isShrinkResources = true",
            "proguardFiles(getDefaultProguardFile(\"proguard-android-optimize.txt\"), \"proguard-rules.pro\")",
        ).forEach { check(build.lines().any { l -> !l.trimStart().startsWith("//") && l.contains(it) }) { "androidApp/build.gradle.kts: \"$it\" missing." } }

        val text = rules.orNull ?: error("androidApp/proguard-rules.pro missing.")
        val active = text.lines().filterNot { it.trimStart().startsWith("#") }.map { it.trim() }.toSet()
        listOf(
            "-keep class * extends androidx.room.RoomDatabase { <init>(); }",
            "-keep class * extends androidx.work.InputMerger { <init>(); }",
            "-keepattributes SourceFile,LineNumberTable",
            "-renamesourcefileattribute SourceFile",
            "-keep class * implements androidx.glance.appwidget.action.ActionCallback { <init>(); }",
            "-keep class com.adamfoerster.mdhabits.appfunctions.** { *; }",
            "-keep @kotlinx.serialization.Serializable class com.adamfoerster.mdhabits.navigation.** { *; }",
            "-keep class com.adamfoerster.mdhabits.navigation.**\$Companion { *; }",
            "-keep class com.adamfoerster.mdhabits.navigation.**\$\$serializer { *; }",
        ).forEach { check(it in active) { "androidApp/proguard-rules.pro: rule \"$it\" missing." } }
    }
}

/**
 * R8 must leave everything reached by name alone. Runs the release shrinker, then reads its mapping.
 * The route list mirrors navigation/Routes.kt: when a route is added there, add it here.
 */
val verifyR8Output = tasks.register("verifyR8Output") {
    group = "verification"
    description = "Runs R8 on the release variant and checks that classes reached by name were kept unrenamed."
    // Under AGP 9, minifyReleaseWithR8 writes mapping.prt and seeds/usage/configuration; mapping.txt itself
    // (and the copy in outputs/mapping/release) comes from mergeReleaseComposeMapping, which runs after it.
    dependsOn(":androidApp:minifyReleaseWithR8", ":androidApp:mergeReleaseComposeMapping")

    // Files, not providers: they are written after configuration, so they must be read at execution.
    val outDir = layout.projectDirectory.dir("androidApp/build/outputs/mapping/release")
    val mapping = outDir.file("mapping.txt").asFile
    val seeds = outDir.file("seeds.txt").asFile
    val resources = outDir.file("resources.txt").asFile
    inputs.files(mapping, seeds, resources).optional()

    doLast {
        val base = "com.adamfoerster.mdhabits"
        val routes = listOf(
            "OnboardingGraph", "OnbFolder", "OnbValues", "OnbTheme", "OnbTasks", "OnbPenalties", "OnbRewards",
            "MainGraph", "HomeTab", "RedeemTab", "RegisterTab", "SettingsTab", "ThemeScreenRoute",
            "ReviewRoute", "WeekReportRoute",
        ).map { "$base.navigation.$it" }
        val kept = listOf(
            "$base.widget.ToggleTaskAction",
            "$base.widget.TasksWidgetReceiver",
            "$base.appfunctions.TaskAppFunctionService",
            "$base.appfunctions.\$BaseTaskAppFunctionService_AppFunctionInventory",
            "$base.appfunctions.CreatedTask",
            "$base.MainActivity",
            "$base.HealthRationaleActivity",
            "$base.platform.ReminderReceiver",
            "$base.platform.ReminderBootReceiver",
        ) + routes

        check(mapping.exists()) { "mapping.txt is missing: R8 did not run on the release variant." }
        val map = mapping.readText()
        val seedText = if (seeds.exists()) seeds.readText() else ""
        listOf(
            "androidx.work.impl.WorkDatabase_Impl: WorkDatabase_Impl()",
            "androidx.work.OverwritingInputMerger: OverwritingInputMerger()",
        ).forEach {
            check(seedText.contains(it)) { "R8 did not keep the constructor \"$it\" (seeds.txt): WorkManager would crash at launch." }
        }
        // Members and resources, not only class names: R8 once pruned the widget's whole update path
        // (SessionWorker.doWork, the Glance translators and layouts) while every class above survived.
        check(map.contains(" processEmittableTree(android.content.Context,androidx.glance.EmittableWithChildren")) {
            "R8 removed the Glance widget rendering path (AppWidgetSession.processEmittableTree is missing from mapping.txt)."
        }
        check(map.contains("androidx.work.CoroutineWorker\$startWork\$1.invokeSuspend")) {
            "R8 removed WorkManager's CoroutineWorker.startWork (the Glance session worker could never run)."
        }
        val res = if (resources.exists()) resources.readText() else ""
        listOf("layout:glance_text_", "layout:glance_check_box_", "layout:glance_list_", "layout:box_", "layout:row_", "layout:column_").forEach {
            check(res.contains(it)) { "Resource shrinking removed the Glance layouts \"$it*\" (resources.txt): the widget would render empty." }
        }
        kept.forEach {
            check(map.contains("$it -> $it:")) { "R8 removed or renamed $it (not mapped to itself in mapping.txt)." }
        }
        val seed = "$base.widget.ToggleTaskAction: ToggleTaskAction()"
        check((seeds.exists() && seeds.readText().contains(seed))) { "R8 did not keep the constructor of ToggleTaskAction() (seeds.txt)." }
    }
}

tasks.register("verify") {
    group = "verification"
    description = "The gate: version agreement, signing hygiene, R8 release checks, JVM tests and compile checks."
    dependsOn(
        verifyVersion,
        verifySigningHygiene,
        verifyReleaseConfig,
        verifyR8Output,
        ":shared:testAndroidHostTest",
        ":shared:desktopTest",
        ":shared:assembleAndroidMain",
        ":desktopApp:compileKotlin",
    )
}