# MdHabits — project adapter for the MdSuite pipeline

| Key | Value |
|---|---|
| App name | MdHabits |
| Package | `com.adamfoerster.mdhabits` |
| Modules | `:shared` (all logic + UI), `:androidApp`, `:desktopApp`, `iosApp/` (Xcode) |
| Desktop target / source sets | `desktop` → `desktopMain`, `desktopTest`; also `androidHostTest`, `iosTest` |
| Tests (fast) | `./gradlew :shared:desktopTest` |
| **Gate** | `./gradlew verify` (version agreement + `verifySigningHygiene`, `verifyReleaseConfig`, `verifyR8Output` — runs R8 on the release variant — + `:shared:testAndroidHostTest :shared:desktopTest :shared:assembleAndroidMain :desktopApp:compileKotlin`) |
| iOS checks | `:shared:compileKotlinIosSimulatorArm64`, `:shared:iosSimulatorArm64Test` — macOS only |
| Version lives in | `gradle.properties` (`app.version`; Android code and desktop derive from it) and `iosApp/iosApp.xcodeproj/project.pbxproj` (`MARKETING_VERSION`, `CURRENT_PROJECT_VERSION` = MAJOR*10000+MINOR*100+PATCH, Debug **and** Release) |
| CHANGELOG style | Keep a Changelog: `## [Unreleased]`, then `## [X.Y.Z] - YYYY-MM-DD` + `### Added/Changed/Fixed`, newest first |
| In-app release notes | `shared/src/commonMain/kotlin/com/adamfoerster/mdhabits/core/releasenotes/ReleaseNotes.kt` (`ReleaseNotes.all`, newest first, EN/PT/ES) |
| Strings | `core/i18n/Strings.kt` — per-feature groups (`strings.<group>.<key>`), each <= 60 params (`StringsShapeTest`) |
| Cache / writes | `core/data/storage/CachedVaultFileSystem` (memory + `NoteCacheStorage` snapshot, queued writes, `flush()`); `MarkdownWeekStore` owns `weeks/<weekId>.md`; `VaultWatcher` + `FolderStamps` |
| Test fakes | `core/data/repo/InMemory*` repositories; for background-scope writes use `advanceTimeBy` + `runCurrent()` |
| Presentation pattern | MVI everywhere (`*State`/`*Action`/`*Event`, `*Root` + `*Screen`, `ObserveAsEvents`) |
| Android release | `./gradlew :androidApp:bundleRelease :androidApp:assembleRelease` → `androidApp/build/outputs/` |
| Signing prefix | `mdhabits` — `androidApp` signs release from these properties; unsigned with an UNSIGNED warning when absent |
| Windows .exe | `./gradlew :desktopApp:windowsExe` → `desktopApp/build/windows/` (per-user install) |
| macOS .dmg | `./gradlew :desktopApp:packageDmg` (macOS only; major shifted to 1.x for 0.x) |
| Site page | `../obsidian/90. Assets/reinoeterno.online/MdHabits - novidades.md` |

## Convergence backlog (gaps vs MDSUITE.md) — fix with `/refactor G<n>`
- [x] **G1** Version in 3 hand-edited places → single `app.version` in `gradle.properties` +
      generated `AppVersion`, like MdBible/MdPrayer.
- [x] **G2** No `./gradlew verify` task → add one (tests + version/CHANGELOG/iOS agreement).
- [x] **G3** MVVM screens → State/Action/Event + Root/Screen split (one feature per refactor).
      Progress: Redeem, Theme, WeekReport, Review, Settings (+ Diagnostics), Onboarding, Register, Home done (pattern + `ObserveAsEvents` in `core/presentation`); all screens done; HealthPrivacy is a static page without a ViewModel.
- [x] **G4** Android release has no `signingConfig`/minify → read `mdhabits.*` Gradle properties.
- [x] **G5** Packages `ui/`, `storage/` → `feature/`, `core/data`, `core/designsystem` layout.
- [x] **G6** CHANGELOG → Keep-a-Changelog form with `[Unreleased]`.
- [x] **G7** `Strings` at the 255-parameter limit → split into nested groups. Done: 13 groups in `Strings.kt`, 19 unread strings removed.
- [x] **G8** `domain/` → `core/domain`, `platform/` → `core/platform` (android/ios/desktop); exception: the two reminder receivers keep `…mdhabits.platform` (alarm PendingIntents + manifest).
- [x] **G9** Features no longer import core/data (domain ports `VaultMigration`, `VaultInspection`, `PointsReportWriter`; `VaultPicker` moved to core/presentation; `MdPrayerSettings`/`HealthSettings`/`ReminderTexts` keep core/domain off i18n and settings); `LayeringTest` guards it. App.kt stays the composition root.
- [x] **G10** core/domain still imports core.datetime (WeekCalculator/WeekRange) and core.newId → move them into core/domain (or inject a Today port), per §2 "depends on NOTHING". → relocated to `core/domain/datetime` and `core/domain/Id.kt`; no port (both are pure); `LayeringTest` allows only kotlin/kotlinx
