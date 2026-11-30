# MdSuite — unified engineering standard

Shared by MdHabits, MdBible, MdPrayer and MdMoney. This file is **identical in all four
repositories**; what differs per app lives in `.claude/mdsuite/PROJECT.md`. When this file and a
repo's `CLAUDE.md` disagree, `CLAUDE.md` wins for that repo (it holds hard-won, app-specific
rules) — and the disagreement goes into the convergence backlog at the end of `PROJECT.md`.

The standard was derived from what the four apps already do most often. Where they diverge, the
pattern used by the majority (or the one that proved safer) is the target, and the others move
toward it through `/refactor`, one gap at a time.

---

## 1. Data principles (non-negotiable in every app)

1. **The Markdown vault is the source of truth.** Every fact the app knows is written in a note
   the user can open in Obsidian. The in-memory/SQLite/Room layer is a **cache**: dropping it and
   rebuilding from the vault must lose nothing.
2. **The one exception is the pending-write queue** (outbox / write-behind queue). It holds edits
   not yet on disk, so it is never dropped and is drained before anything that changes the vault
   root or needs the files on disk (`flush()`).
3. **Reading is forgiving, writing is canonical.** A note the app cannot decode is skipped, never
   fatal. Hand edits in Obsidian must not brick the app.
4. **Preserve what the app does not understand.** Unknown frontmatter keys and body prose round-trip
   byte-for-byte. Every format change has a round-trip test with an unknown key and prose in the
   fixture.
5. **Storage format is not display format.** Locale, separators, book names, currency formatting
   never reach a file.
6. **External edits are picked up.** Syncthing/Obsidian changes are detected by comparing stamps
   (mtime *differs*, not *is newer*), sync-conflict copies are ignored, and an unlistable folder
   never wipes loaded data.
7. **A vault format break is a MAJOR version.** Prefer staying compatible.
8. **Never touch the user's real vault when verifying.** Use a scratch copy and redirect the app's
   home (`-Duser.home=…`) or `--vault`.

## 2. Architecture target

```
<package>/
  App.kt                 root composable
  di/                    Koin modules; every ViewModel/repository registered here
  core/
    domain/              models, repository interfaces, use cases, Today — depends on NOTHING
    data/                codecs (frontmatter/body), file store (okio), repository impls,
                         cache/ (disposable), outbox/ or write queue, watcher
    designsystem/        theme tokens + shared components (no raw hex, no one-off paddings)
    i18n/                Strings interface + English / Português / Español in Kotlin
    presentation/        ObserveAsEvents, UiText, pickers (expect/actual)
  feature/<name>/        <Name>State, <Name>Action, <Name>Event, <Name>ViewModel,
                         <Name>Root (holds VM) + <Name>Screen (state + onAction only)
```

- Layering: `feature` → `core/domain` ← `core/data`. Features never import each other.
- `Screen` composables are previewable without Koin.
- ViewModels expose one `StateFlow<State>`, take `Action`s, emit one-off `Event`s through a
  `Channel`, never read `LocalStrings`, never call `Clock.System` (inject `Today`).
- Platform differences go behind `expect`/`actual` in `core`, with **three** actuals (android,
  ios, desktop). When a platform cannot do something: a `supports…` flag + an honest no-op.
- i18n in Kotlin (`Strings`), all three languages, real translations. No literals in screens.
- Module-light: one `composeApp` module, package boundaries carry the rules.

## 3. Version & release

- **One source of truth:** `app.version` in `gradle.properties`. Android `versionName`/`versionCode`
  (`MAJOR*10000 + MINOR*100 + PATCH`), desktop `packageVersion` and generated `AppVersion` derive
  from it. `AppVersion.kt` is generated — never edited.
- Desktop installers shift a `0.x.y` major to `1.x.y` (jpackage rejects major 0).
- iOS `MARKETING_VERSION` (Debug + Release) must match — Xcode cannot read `gradle.properties`.
- `CHANGELOG.md` in Keep-a-Changelog form: `## [Unreleased]` while working, `## [X.Y.Z] - YYYY-MM-DD`
  on release. Technical detail welcome here.
- **In-app release notes** for every version, in all three languages, written for users (what they
  can now do, what no longer breaks) — never implementation detail.
- `./gradlew verify` is the gate: unit tests on the JVM targets + version/changelog/iOS agreement.
- SemVer judged from the user's point of view: feature → MINOR, fix → PATCH, vault break → MAJOR.
  Pure refactors with no user-visible change do not bump.

## 4. Testing standard

- `kotlin.test` + `kotlinx-coroutines-test`, in `commonTest` (runs on Android-host and desktop JVM).
  `desktopTest`/`jvmTest` only for real-filesystem/Room things.
- Files: okio `FakeFileSystem`. Cache: an `InMemory…Cache` implementing the same interface in the
  same order of operations. Repositories for ViewModel tests: in-memory fakes.
- ViewModels: `Dispatchers.setMain` first; collect `stateIn(WhileSubscribed)` flows (unconfined
  collector in `backgroundScope`) before reading `state.value`. Background-scope work needs
  `advanceTimeBy` + `runCurrent()`.
- **Tests are written before the implementation** and must be seen failing for the right reason
  (assertion, not compilation error from a typo) before production code changes.
- Every bug fix has a regression test that fails without the fix.
- No tests that cannot fail: no `?: return`, no trivially true assertions, prefer hand-computed
  expected values over re-running the implementation's logic.
- Compose UI has no harness: keep logic out of composables; verify screens by running desktop.
- `iosMain` cannot be compiled on Windows — say so explicitly whenever it is touched.

## 5. Git

**Never commit, stage, push or offer to.** Leave the tree ready and end with a suggested
Conventional Commit message (`feat:`, `fix:`, `refactor:`, `build:` …). The owner reviews and
commits by hand. This holds for every agent, including the publisher, and for `reinoeterno`.

## 6. Orchestration (how the agents use this file)

| Command | Pipeline |
|---|---|
| `/feature` | planner → tester (red) → implementer (green + docs + bump MINOR) → reviewer ⟲ → publisher |
| `/fix` | planner (root cause) → tester (regression red) → implementer (bump PATCH) → reviewer ⟲ → publisher |
| `/refactor` | planner → tester (characterization, green on current code) → implementer (no bump) → reviewer ⟲ → publisher only with `--release` |

Hand-offs are files in `.claude/work/<slug>/` (`plan.md`, `tests.md`, `impl.md`, `review.md`,
`publish.md`), git-ignored. Each agent reads the previous ones and writes its own. The reviewer
loop runs at most **3** rounds; after that the orchestrator stops and reports.
