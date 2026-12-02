# CLAUDE.md

Guidance for AI agents (and humans) working in this repository. Read this fully before
making changes.

## What this project is

MdHabits is a Kotlin Multiplatform habit journal targeting **Android, iOS and Desktop (JVM)**, with a
shared Compose Multiplatform UI. Its concept: one year, one theme, three objectives;
completing habits earns points that are spent on rewards. Data is meant to live as
Markdown notes in a user-chosen folder, so the points balance is always **derived** from
an append-only ledger rather than stored — this keeps the app resilient to manual edits.

## Project structure

```
MdHabits/
├── androidApp/                  Android entry point (MainActivity, app Gradle module)
│   └── build.gradle.kts         ← versionCode / versionName derive from gradle.properties `app.version`
├── iosApp/                      iOS entry point (SwiftUI shell hosting Compose)
│   └── iosApp.xcodeproj/        ← iOS MARKETING_VERSION / CURRENT_PROJECT_VERSION live here
├── desktopApp/                  Desktop entry point (Compose Desktop `main`, packaging)
│   └── build.gradle.kts         ← Desktop `appVersion` derives from gradle.properties `app.version`
├── shared/                      All shared code (logic + Compose UI)
│   └── src/
│       ├── commonMain/kotlin/com/adamfoerster/mdhabits/
│       │   ├── core/
│       │   │   ├── data/        storage/ (VaultFileSystem, CachedVaultFileSystem), markdown/ (repositories, codecs, week store, watcher), repo/ (InMemory* for ViewModel tests)
│       │   │   ├── designsystem/ theme/ (Theme.kt — Paper palette + PaperFonts) and components/ (reusable widgets: Paper.kt, PaperIcons.kt, EntityFormSheet.kt, NumberCircle.kt)
│       │   │   ├── domain/      model/ (data classes), repository/ (interfaces), usecase/, datetime/ (WeekCalculator), Id.kt (newId)
│       │   │   └── …            i18n (Strings), platform (AppInfo; each platform source set's implementations live in core/platform), presentation (ObserveAsEvents, VaultPicker), settings, releasenotes
│       │   ├── di/              Koin modules (Modules.kt) + expect platformModule()
│       │   ├── feature/         health/ home/ onboarding/ redeem/ register/ report/ review/ settings/ theme/ (Screen + ViewModel each; features never import each other)
│       │   └── navigation/      Routes.kt (type-safe destinations), MainScaffold.kt (tab bar), NewTaskRequest.kt
│       ├── commonMain/composeResources/font/   Bundled TTFs (Caveat, Karla, Lora)
│       ├── androidMain/         Android actuals (platformModule, settings, locale) — implementations in `core/platform/`
│       ├── iosMain/             iOS actuals (MainViewController, platformModule, settings, locale) — implementations in `core/platform/`
│       ├── commonTest/          Shared unit tests (run on every target)
│       ├── desktopMain/         Desktop actuals (platformModule, Preferences settings, file vault, Swing picker) — implementations in `core/platform/`
│       ├── desktopTest/         Desktop-target tests (also runs commonTest on the JVM)
│       ├── androidHostTest/     JVM-hosted tests
│       └── iosTest/             iOS-target tests
├── gradle/libs.versions.toml    Version catalog (dependency + SDK versions)
├── README.md                    Public overview
└── CHANGELOG.md                 Full release notes (Keep a Changelog), newest first
```

### Architecture conventions

- **Layering:** `feature`/`navigation` → `core/domain` (usecases/repositories) ← `core/data`. Nothing above the
  repository interfaces knows about files or Markdown. Features never import `core/data`: they use domain ports (`VaultMigration`, `VaultInspection`, `PointsReportWriter`, …) bound in `di/Modules.kt`. `core/domain` imports nothing outside itself except Kotlin/kotlinx. `App.kt` and `di/` are the composition root. `LayeringTest` enforces this.
- **MVI:** every stateful screen is a `*Root` + `*Screen` pair over a Koin-injected `*ViewModel` (`koinViewModel()`) that exposes
  `state: StateFlow<*State>`, `events: Flow<*Event>` and `onAction(*Action)`. `*Root` holds the VM, collects the state, observes
  one-off events via `core/presentation/ObserveAsEvents` (toasts) and intercepts navigation actions; `*Screen` takes `state` + `onAction`
  and knows no VM or Koin. Purely visual flags (open sheets, expanders) stay as `remember` in the Screen. Redeem is the reference; Onboarding has no events, finishing navigates via `state.finished`. Events
  are a `MutableSharedFlow` with no replay, so one emitted while the screen is off is dropped, not delivered late (Home drops them too; Settings is the exception: its ViewModel waits for a collector before each emit, because its results follow an external activity; so does Diagnostics, whose report write can finish while the user is on another tab). Consequence: a sync/report toast that finished while the user was on another tab shows when they return to Settings.
- **Points are derived** from the ledger: sum the `PointsEvent.delta` entries of the open weeks on
  top of the last closed week's `pointsAtWeekEnd` checkpoint (see `weekPoints` in `MarkdownWeekStore.kt`).
- **Design system:** use the shared widgets and the `Paper`/`PaperFonts` tokens in
  `core/designsystem/theme/Theme.kt` and `core/designsystem/components/` — do not hardcode colors, fonts, or one-off
  paddings. The app is intentionally light-only.
- **i18n:** all user-facing strings go through `core/i18n/Strings.kt` in **all three
  languages** (English, Portuguese, Spanish), grouped per feature (`strings.home`, `strings.settings`, …).
  Never hardcode display text in a screen.
- **DI:** register new ViewModels/use cases/repositories in `di/Modules.kt`.

## Commits

Never commit, and never offer to commit. Leave the working tree prepared (tests green,
changelog, in-app release notes and versions updated) and finish by suggesting a commit
message. The user reviews the changes manually and makes the commit themselves.

## Required workflow for every change

Do all of the following, in order, for any change to app behavior:

1. **Add or update tests.** Put shared-logic tests in `shared/src/commonTest`. Cover the
   new behavior (a use case, a ViewModel state transition, a calculator, etc.). Prefer
   testing `core/domain`, `core/data` and ViewModel logic over UI.
2. **Make the tests pass.** Run and confirm green:
   - `./gradlew :shared:testAndroidHostTest`
   - `./gradlew :shared:desktopTest`
   - `./gradlew :shared:iosSimulatorArm64Test` (when touching shared or iOS code; needs macOS)
   Also confirm it still compiles for all platforms:
   - `./gradlew :shared:assembleAndroidMain`
   - `./gradlew :desktopApp:compileKotlin`
   - `./gradlew :shared:compileKotlinIosSimulatorArm64` (needs macOS)
   Do **not** mark work complete with failing or skipped tests.
3. **Update the changelog** in [CHANGELOG.md](./CHANGELOG.md). Changes that bump the version get a
   `## [X.Y.Z] - YYYY-MM-DD` section (today's date) directly under `## [Unreleased]`, with
   `### Added` / `### Changed` / `### Fixed` bullets, and absorb anything waiting in `[Unreleased]`.
   Changes without a bump (refactors, tooling) go under `## [Unreleased]`.
4. **Add the in-app release notes** for the version in
   `shared/src/commonMain/.../core/releasenotes/ReleaseNotes.kt` (`ReleaseNotes.all`, newest
   first). **Every new version must have an entry.** Keep it short and written for users: only
   announce new features and bug fixes, no implementation details, in all three languages
   (English, Portuguese, Spanish). The entry for the installed version is what the "What's new"
   popup shows once after an update, and what *Settings → About → Release notes* reopens.
   (A version without an entry shows no popup.)
5. **Bump the version**: `app.version` plus the iOS project (see below). `./gradlew verify` checks they agree.

### Versioning

The project uses [Semantic Versioning](https://semver.org/): `MAJOR.MINOR.PATCH`.
Bump the version with every released change (the examples below start from `0.1.0`):

- **PATCH** (`0.1.0` → `0.1.1`): bug fixes, no new user-facing feature.
- **MINOR** (`0.1.0` → `0.2.0`): new feature, backward compatible.
- **MAJOR** (`0.1.0` → `1.0.0`): breaking change / milestone.

The version lives in **one** place: `app.version` in `gradle.properties`. Android `versionName` /
`versionCode` (`MAJOR*10000 + MINOR*100 + PATCH`, e.g. 0.30.1 -> 3001), the desktop package version and the
generated `AppVersion` (`shared`) all derive from it. Xcode cannot read it, so update by hand, in **both**
the Debug and Release configurations of `iosApp/iosApp.xcodeproj/project.pbxproj`:

- `MARKETING_VERSION` -> the new semver string.
- `CURRENT_PROJECT_VERSION` -> the same `MAJOR*10000 + MINOR*100 + PATCH` code.

`./gradlew verify` fails when `app.version`, the newest `## [X.Y.Z]` CHANGELOG.md heading (`[Unreleased]` is skipped), the newest `ReleaseNotes.kt`
entry and the iOS project disagree.

## Build & run reference

| Task | Command |
| --- | --- |
| Android app | `./gradlew :androidApp:assembleDebug` |
| Shared framework (Android) | `./gradlew :shared:assembleAndroidMain` |
| Desktop app | `./gradlew :desktopApp:run` |
| Windows installer (.exe) | `./gradlew :desktopApp:windowsExe` → `desktopApp/build/windows/` |
| Signed, minified Android release | `./gradlew :androidApp:bundleRelease` (signs with `mdhabits.*` from `~/.gradle/gradle.properties`; unsigned otherwise) |
| Full gate (version check + tests + compile checks) | `./gradlew verify` (now runs R8: slower first run) |
| Desktop tests (JVM) | `./gradlew :shared:desktopTest` |
| iOS compile check | `./gradlew :shared:compileKotlinIosSimulatorArm64` |
| Shared tests (JVM host) | `./gradlew :shared:testAndroidHostTest` |
| iOS simulator tests | `./gradlew :shared:iosSimulatorArm64Test` |
| iOS app | open `iosApp/` in Xcode and run |

## Notes & gotchas

- `ReminderReceiver`/`ReminderBootReceiver` stay in package `com.adamfoerster.mdhabits.platform` (androidMain `platform/ReminderReceivers.kt`): scheduled alarms and the manifest name them; renaming drops users' reminders after an update.
- Release is minified with R8: anything instantiated by name (Glance `ActionCallback`, AppFunctions, nav routes) needs a rule in `androidApp/proguard-rules.pro`, and `verifyR8Output` must list it.
- `kotlinx-datetime` is pinned to `0.8.0-0.6.x-compat` in the version catalog because the
  standard 0.6.2 breaks iOS/native on Kotlin 2.4. Don't "upgrade" it blindly.
- `Strings` (`core/i18n/Strings.kt`) is a set of per-feature groups (`strings.common`, `.home`, `.settings`, …).
  Add a string to its group, in all three languages, and delete strings nothing reads. A data class fails at
  runtime (`ClassFormatError: Too many arguments in method signature`) past ~245 constructor params, so keep
  groups small (`StringsShapeTest` caps them at 60) and add a new group rather than growing one past that.
- Repositories are Markdown-backed (`core/data/markdown/Markdown*`): each entity is one note
  with YAML frontmatter (values written as JSON literals — valid YAML 1.2 — so parsing
  stays unambiguous while Obsidian shows them as properties). File access goes through
  the `core/data/storage/VaultFileSystem` interface (Android SAF tree / iOS NSFileManager, each
  with an app-private fallback when no vault is chosen). Keep new features behind the
  repository interfaces; the `core/data/repo/InMemory*` implementations remain for
  ViewModel tests.
- Markdown loading must stay lenient: a note the app can't decode is skipped, never
  fatal, so manual edits in Obsidian can't brick the app.
- All per-week data (task instances, weekly review, points ledger) lives in ONE note,
  `weeks/<weekId>.md`, owned by the shared `MarkdownWeekStore` singleton — the task,
  review, and ledger repositories must all go through it, never write that file
  directly. The store also migrates pre-0.7.0 vaults (separate `ledger/` and `reviews/`
  notes) on load. The Home weekly-review button shows only while the current week
  holds no planned or completed task (a habit charge alone doesn't count as starting a week);
  submitting the review writes the feeling, per-objective progress and the week's stats into the previous week's note and creates the new one.
  While the previous week has a record (`observeRecordedWeekIds`) and no submitted review (`ObserveWeeklyReviewDueUseCase`), `HomeRoot` renders the review (`reviewGate`, supplied by `MainScaffold`) instead of Home; other tabs stay reachable. The `stats` are a snapshot taken at submission, kept in the frontmatter so closed weeks still expose them for the year-end review.
- Week note format (`MarkdownCodecs.encodeWeekNote`): frontmatter holds `week` (plain scalar),
  `closed`, `pointsAtWeekStart`, `pointsAtWeekEnd` (closed weeks only) and the review fields
  (`feeling`, `progress`, `stats`, `planned`, `submittedAt`, plus legacy `ratings`); unknown frontmatter keys are preserved (`WeekNote.extraFields`). The body holds the journal, then `## Health`,
  `## Instances` (`- [x] <completedOn> | <planned> | [[<root>/tasks/<id>|<title>]] | <dates JSON>`)
  and `## Ledger` (`- <ts> | <SOURCE> | [[<root>/<dir>/<id>|<name>]][@<date>] | <delta> | <id>`; an
  objective links into its theme note with its id as the anchor, `[[<root>/theme/<year>#<id>|<name>]]`).
  `<root>` is `AppSettings.vaultDisplayName`. `PointsEvent.label` is just the entity's name; the
  report adds the day of a missed habit (`displayLabel`).
- **Closing weeks:** `MarkdownWeekStore` settles on load, after every write, and on every watcher
  poll: each open week's `pointsAtWeekStart` follows the weeks before it, and a week whose Sunday
  is more than 7 days past is closed with its `pointsAtWeekEnd`. A closed note is decoded from its
  frontmatter only (its body is read on demand via `fullNote`, for the week report), and
  `updateWeek` ignores it — writing it back would erase its history. Anything that needs history
  beyond the open weeks must not read week bodies: a completed ad-hoc task is stamped
  `Task.doneOn` (`done_on`) for that reason.
- The `HABIT` frequency is the one task type with negative points: `PenalizeMissedHabitsUseCase`
  sweeps the last four ISO weeks on every Home open — skipping closed weeks, so in practice the
  current and previous one — and appends a `HABIT_MISS` ledger entry
  (refId `<taskId>@<date>`, which is what makes it idempotent) for each day that ended undone.
  It relies on `TaskInstance.completedDates` — the per-day list in the week note — and never
  charges today or days before the task's `habitSince` stamp.
- Past weeks are read-only: Home's week badge opens a calendar (`WeekPickerSheet`, built from
  `WeekCalculator.monthGrid`) listing only weeks `PointsLedgerRepository.observeRecordedWeekIds`
  reports, and the week it opens (`WeekReportScreen`) only reads the ledger and that week's review.
  Editing stays on Home, which is always the current week — plus, in the collapsible *Previous days* group
  (`HomeState.pastDays`), the ended days of the weeks still open (`WeekCalculator.isPastClosing`
  and `isWeekClosed` both false), whose per-day tasks can be checked off late. Checking off an
  ended habit day reverses its `HABIT_MISS` charge, and unchecking one charges it right away
  (`CompleteTaskUseCase`).
- Health goals (`Task.healthGoal`) are filled by `SyncHealthUseCase`, which reads the platform's
  `HealthDataSource` (Health Connect on Android via `AndroidHealthConnectSource`; iOS/Desktop bind
  `UnsupportedHealthDataSource`, which hides every health UI). Like the mdPrayer sync it runs on
  Home open *before* `PenalizeMissedHabitsUseCase`, only ever completes, and is idempotent. It
  completes per-day tasks for today and yesterday only, and never a habit day already charged as
  missed. The values it reads go into the week note's `## Health` section through
  `MarkdownHealthLogRepository` (via `MarkdownWeekStore`, rewriting only when something changed);
  health data alone doesn't count as starting a week. Health Connect's permission launcher lives
  in `MainActivity` and reaches the source through `AndroidHealthBridge`.
- External edits (Syncthing, Obsidian) are picked up by `core/data/markdown/VaultWatcher`, which `App`
  runs while the lifecycle is STARTED: every 3 s it calls `refreshFromVault()` on the week store
  and the folder repositories. Each keeps a `FolderStamps` (file name → last-modified time from
  `VaultFileSystem.listModified`) and re-reads a note when its stamp *differs* (Syncthing keeps the
  source mtime, so "newer" isn't enough). `listModified` returns null when the folder can't be
  listed so an unreachable vault never wipes loaded data. Mutations hold the repository's `ioGuard`
  so a refresh never interleaves with a write, and must call `stamps.written/deleted` after
  writing/deleting a note. A new `<dir>/<id>.md` folder repository must be added to the watcher's
  list in `di/Modules.kt`. Syncthing conflict copies (`*.sync-conflict-*.md`) are filtered out in
  `FolderStamps`, and week notes are only accepted from the file named after their own weekId —
  otherwise a stale copy of the same week overrides the real note.
- Everything goes through `core/data/storage/CachedVaultFileSystem` (the `VaultFileSystem` Koin binding), which
  wraps the platform one (bound under the `PlatformVault` qualifier; inject that only to touch the
  real files directly). It serves unchanged notes from memory and from an app-private snapshot
  (`NoteCacheStorage`, so a launch only reads files whose stamp changed). Writes/deletes are queued and
  applied in the background: `write` returns before the file exists, and while a write is pending
  `listModified` reports it as `VaultFileSystem.PENDING_STAMP` (what `FolderStamps.written` records).
  Call `flush()` before anything that changes the root or needs the files on disk. In tests,
  `backgroundScope` work isn't run by `advanceUntilIdle`, so advance time and call `runCurrent()`.
- Android components that run without `MainActivity` — the home-screen widget (`androidApp/.../widget`)
  and the Gemini AppFunction (`androidApp/.../appfunctions`, Android 16+) — reach the shared code through
  `core/platform/AndroidKoin.ready` (sets the vault context, starts Koin, refreshes from the vault) and must
  `flush()` the `VaultFileSystem` after writing, since their process may die right after. The AppFunction's
  KDoc *is* its description for the assistant (`isDescribedByKDoc = true`); keep it accurate.
- `VaultFileSystem` implementations resolve the storage root from `AppSettings.vaultRef`
  on **every call**. Any flow that changes the vault (onboarding finish, Settings folder
  pick) must go through `VaultMigration` (`core/data/storage/VaultMigrator`) *before* writing notes — persisting the
  selection after writing silently sends the notes to the previous root (this was the
  0.4.1 data-loss bug).
- R8 full mode drops the no-arg constructor of a class kept by a members-less library rule (`-keep class * extends X`), which breaks anything created by reflection: WorkManager's `WorkDatabase_Impl` and `InputMerger`s (work-runtime 2.7.1 / room-runtime 2.2.5) would crash the app at launch (found by reading the APK, not seen on a device). `proguard-rules.pro` adds `{ <init>(); }` for them and `verifyR8Output` checks seeds.txt; after a dependency bump, look for removed `<init>` in `usage.txt`.
