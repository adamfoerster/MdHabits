# Changelog

All notable changes to MdHabits are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/). Newest first. The newest version heading must match `app.version`; `./gradlew verify` checks it.

Dates come from git: the day the version first appeared in a commit; versions committed together share a date.

The short, user-facing version of these notes is shown in the app (the "What's new" popup and
*Settings → About → Release notes*) and lives in `ReleaseNotes.kt`.

## [Unreleased]

## [0.32.1] - 2026-12-02

### Changed

- Weekly review is a single screen: the "week ahead" commitments step is removed, and submitting the review plans every active task (except finished ad-hoc ones) for the new week, as the pre-selected default did.

## [0.32.0] - 2026-12-02

_Weekly review and year stats_

### Added

- Weekly review lists everything done in the week with statistics (check-offs, active days, points earned/lost/spent, missed habit days and deadlines), asks for a one-line feeling and whether each theme objective progressed, stayed the same or regressed, and stores feeling, progress and the week's stats in the week note's frontmatter (`feeling`, `progress`, `stats`) for the year-end theme review.

### Changed

- When the previous week has records and no submitted review, Home shows the review until it is submitted (the other tabs stay reachable); the 1–5 proximity question and the review journal box are replaced by the feeling line and per-objective progress (existing journals are kept); week notes keep unknown frontmatter properties.

## [0.31.0] - 2026-12-01

_Collapsible Home groups_

### Added

- Home groups tasks into collapsible sections (Today, This week, This month, ad-hoc with a deadline, other ad-hoc, previous days), each with a pending count and an arrow to fold/unfold; ad-hoc tasks with a deadline get their own section ordered by due date. Other ad-hoc tasks and previous days start folded.

### Changed

- The *Show previous days* link became the collapsible *Previous days* group.
- CHANGELOG.md now follows Keep a Changelog: an [Unreleased] section and dated version headings.
- `Strings` is split into per-feature groups (`strings.home`, `strings.settings`, …); no displayed text changed.
- Domain layer moved to `core/domain` and platform implementations to `core/platform`; the Android reminder receivers keep their class names so already-scheduled reminders still fire. No behaviour change.
- Features no longer depend on the data layer: vault migration, vault inspection and the points report are reached through domain ports, the vault picker moved to core/presentation, and the domain no longer depends on i18n or app settings. No behaviour change.
- Week/date math and id generation moved into the domain layer, which now depends on nothing but Kotlin. No behaviour change.

### Removed

- 19 UI strings that no screen displayed (`add`, `next`, `finish`, `name`, `description`, `title`, `points`, `cost`, `giveName`, `theme`, `penalty`, `redeem`, `balance`, `frequency`, `comingSoon`, `language`, `systemDefault`, `vaultFolder`, `revWeekStartedTemplate`) in all three languages.

## [0.30.2] - 2026-11-30

_Smaller Android app_

- Android release builds are now shrunk and optimized with R8 (`isMinifyEnabled`, `isShrinkResources`, `androidApp/proguard-rules.pro`; the release APK went from 37.4 MiB to ~5.1 MiB: 5,309,415 B unsigned, ~5.3 MB signed) and sign themselves from the `mdhabits.*` Gradle properties (unsigned with a warning when absent). `./gradlew verify` gains `verifySigningHygiene`, `verifyReleaseConfig` and `verifyR8Output`.

## [0.30.1] - 2026-11-30

_One version number_

- The version now lives only in `gradle.properties` (`app.version`); Android `versionName`/`versionCode`, the desktop package and a generated `AppVersion` derive from it. `versionCode` switches to `MAJOR*10000+MINOR*100+PATCH` (41 -> 3001). New `./gradlew verify` gate: JVM tests, compile checks, and CHANGELOG / ReleaseNotes / iOS `MARKETING_VERSION` + `CURRENT_PROJECT_VERSION` agreement. Desktop Settings shows the version even when started without the packaging jvm argument.

## [0.30.0] - 2026-11-21

_Monthly tasks_

- New `MONTHLY` frequency: a task done once per calendar month, any day. Home lists it under "This
  month"; checking it off credits its points like a weekly task and stamps `Task.doneOn` with the day,
  and the task counts as done only while that day is in the current month (`Task.isDoneInMonthOf`), so
  it is due again on the 1st with no sweep. Unchecking clears the stamp. Added to the task form, the
  management filter, the frequency labels and the Gemini AppFunction. `observeCompletedTaskIds` still
  reports only ad-hoc tasks from `doneOn`. Not listed on the Android widget.

## [0.29.0] - 2026-11-21

_Tasks with a due date_

- An ad-hoc task can have a due date (a "Due date" card in the task form, a 📅 on the management
  list and the date on Home's row). It works like a habit's points in reverse: done on or before the
  date it earns its points as usual; once the date has passed undone, `PenalizeMissedHabitsUseCase`
  (the Home-open sweep) appends one `DEADLINE_MISS` ledger entry (refId `<taskId>@<dueDate>`, listed
  among the week report's slips) deducting them. The task keeps `due_missed` so the same deadline is
  never charged twice; editing the date makes it chargeable again. Doing it late still credits its
  points, so a late task nets out to zero. Stored as `due` / `due_missed` in the task note.

## [0.28.0] - 2026-11-21

_New-task button on the widget_

- The home-screen tasks widget has a "+" button in its header that opens the app straight on the
  new-task form (Register tab). Glance can't host a text field, so the form is the app's own.
  Implementation: the button starts `MainActivity` (now `singleTask`) with a `new_task` extra, which
  sets `NewTaskRequest.pending`; `MainScaffold` switches to the Register tab and `RegisterScreen`
  opens the form and clears the request.

## [0.27.0] - 2026-11-17

_Android home-screen widget and adding tasks through Gemini_

- On Android 16+, assistants such as Gemini can add a task to MdHabits ("add *buy bread* to
  MdHabits"): an AppFunction `createTask` takes a title plus, optionally, points (default 5), a
  frequency (default ad-hoc, or days-of-week when only days are given) and weekdays. It refuses a blank
  or over-long title, out-of-range points, unknown frequencies/days, and a second pending task with the
  same title, so a retried voice request doesn't add it twice. The note is written to the vault at once
  and the widget redraws. Gemini only calls third-party AppFunctions for apps registered in Google's
  Connected Apps preview, so until then it can be exercised with
  `adb shell cmd app_function execute-app-function`.

- New Android home-screen widget listing the tasks due today (daily, habits, and days-of-week tasks
  scheduled for today) and this week's weekly tasks; ad-hoc tasks stay in the app. Tapping a row
  checks it off or undoes it, crediting or reversing its points like Home does; tapping the title
  opens the app. Pending tasks come first, and the labels follow the app's language.
- The widget redraws after every tap, whenever the app goes to the background, and every 30 minutes
  (so a new day shows up). Before drawing it re-reads the notes changed on disk, so edits synced
  from another device or made in Obsidian appear too.
- Implementation: `WidgetTasksUseCase` / `widgetSnapshot` (shared, tested in `WidgetTasksTest`) build
  the rows and toggle through `CompleteTaskUseCase`; a toggle the widget doesn't list (ad-hoc, not due,
  deleted) is ignored. The Glance widget (`androidApp/.../widget/TasksWidget.kt`, new
  `androidx.glance:glance-appwidget` dependency) reaches the shared code through
  `platform/AndroidWidgetData`, which starts Koin when the widget runs without the activity and
  flushes the pending vault write after each toggle.
- Implementation (AppFunction): `CreateTaskUseCase` (shared, tested in `CreateTaskTest`) validates and saves;
  `appfunctions/BaseTaskAppFunctionService` declares it with `androidx.appfunctions` 1.0.0-rc01, whose KSP
  compiler generates `TaskAppFunctionService` and its schema XML (manifest service + `xml/app_metadata.xml`).
  Shared entry for components running without the activity moved to `platform/AndroidKoin`.
  Build: AGP 9.1.1 (from 9.0.1), Gradle 9.3.1 (from 9.1.0), compileSdk 37, and the KSP plugin 2.3.14.

## [0.26.0] - 2026-11-17

_Redesigned management screen_

- *Cadastros* was redesigned: the five item types are a segmented selector with an icon each, and a
  search field filters the list as you type, ignoring case and accents (tasks also match the names
  of their linked values and objectives).
- The task frequency filters show how many tasks each would list, and a "Showing X of Y" line sits
  next to a "New task / New objective / …" button named after the selected type.
- Rows have a colored icon plate per type and a chevron; objectives and values now show how many
  tasks are linked to them. An empty result offers to clear the search and filters.
- A new task now starts as ad-hoc (one-off) instead of weekly, on *Cadastros* and in onboarding
  (`NewTaskRecurrence` in `EntityFormSheet.kt`).
- The task filter chips can be dragged sideways with the mouse on Desktop (`Modifier.dragHorizontalScroll`
  in `Paper.kt`); on touch screens they already scrolled with a swipe.
- Implementation: the screen's strings moved into the nested `CadStrings` (`Strings.cad`), which
  replaced the unused `cadHeading*`, `newItem`, `metaObjectiveTemplate` and `metaValue` fields to stay
  under the 255-parameter limit. Search/count helpers live on `RegisterUiState` (`searchTasks`,
  `filterCounts`, `tasksLinkedTo*`) with `matchesSearch`/`foldForSearch`.

## [0.25.0] - 2026-11-17

_Faster, non-blocking vault access_

- The app keeps an in-memory copy of every note, saved app-private between launches
  (`note-cache.json`; never inside the vault). On launch only the files whose last-modified time
  changed since that copy are read again, which makes startup much faster on Android's Storage
  Access Framework. Files edited by another app while MdHabits runs are still picked up within
  ~3 s and replace the in-memory version.
- Changes are applied to memory first and queued as pending writes. A background writer then
  applies them to the real files, so the screen never waits on file I/O. Several writes to one note
  collapse into the last one. While a write is pending, the vault watcher doesn't re-read the
  stale file over it. Leaving the foreground and switching the vault folder flush the queue first.
- Implementation: `storage/CachedVaultFileSystem` wraps the platform `VaultFileSystem` (now bound
  under the `PlatformVault` qualifier), with a per-platform `NoteCacheStorage`. A provider that
  reports no modification time is always read from disk.

## [0.24.0] - 2026-11-17

_"What's new" message_

- After an update, the app shows a short "What's new" message once, listing new features and fixes.
  *Settings → About → Release notes* (next to the version) opens it again. Not shown after a fresh
  install. Available in English, Portuguese and Spanish.
- Project docs: `AGENTS.md` merged into `CLAUDE.md`; release notes moved from the README to this file.

## [0.23.3] - 2026-11-17

_Tooling for JDK 25_

- Build tooling now runs on JDK 25: the Gradle daemon JVM is pinned to Java 25 (auto-provisioned
  through the foojay toolchain resolver). No change to the apps.

## [0.23.2] - 2026-11-17

_Checked habits show only "+"_

- A habit that is checked off now shows its points with just "+"; the "±" stays only on habits
  still undone for the day.

## [0.23.1] - 2026-11-04

_Missed habit days stand out_

- In *Show previous days*, a habit left undone on an ended day is shown in terracotta with a
  single "−" (the points it cost) instead of "±".

## [0.23.0] - 2026-11-04

_Rewards redeemed today on Home_

- Home now lists the rewards redeemed today (name and points spent) in their own section (the same "Redeemed" label as the week report), in a
  clay colour distinct from penalties.

## [0.22.1] - 2026-11-04

_App icon on the Windows installer_

- The Windows .exe installer, the installed app and its shortcuts now use the MdHabits icon.

## [0.22.0] - 2026-11-04

_Penalties and finished ad-hoc tasks on Home_

- Home now lists the penalties applied this week in their own section, in the penalty colour.
- Ad-hoc tasks checked off this week stay in the list (struck through, after the pending ones)
  instead of disappearing; ones finished in an earlier week still stay off.

## [0.21.2] - 2026-10-28

_Points report says where it saved_

- The points report's confirmation now names the folder the vault really lives in (or says it is
  the app-private fallback when no folder was picked), and the report lists it too.

## [0.21.1] - 2026-10-28

_Points report checks its file_

- The points report now reads its file back after saving and says so if it didn't land in the
  vault, instead of always reporting success.

## [0.21.0] - 2026-10-28

_Points report_

- **Points report.** *Settings → About → Points report* saves a diagnostic note,
  `diagnostics/points-report-<date>-<device>.md`, in your vault. It lists the device, app version
  and date, the balance as displayed, every week's checkpoints (in memory and as stored in the
  file, flagging a closed week whose end doesn't match its own ledger), a fingerprint of each week
  note, sync-conflict copies, the tasks and the full ledger — so two devices that show different
  points over the same synced folder can be compared.

## [0.20.0] - 2026-10-22

_Catch up on previous days_

- **Previous days on Home.** A *Show previous days* link under the task list unfolds the days
  before today whose week is still open — yesterday back to the previous week's Monday — each with
  its daily, habit and days-of-week tasks, so a day you forgot to tick can still be checked off (or
  undone). A week that is already closed, its final balance written into its note, never shows up.
- **Late habits.** Checking off a habit day that was already charged as missed takes the charge
  back; unchecking an ended habit day charges it again right away.
- Undoing one day of a daily task no longer clears the task's completion for the other days of the
  week.

## [0.19.0] - 2026-10-22

_Task reminders and a calmer task form_

- **Reminders.** A daily task, habit or days-of-week task can now notify you at a time you choose
  (Android and iOS). Switch on *Reminder* in the task form and set the hour; it fires on the days
  the task is due. On Android, a task you already did today doesn't notify again until its next due
  day (iOS repeats weekly and can't skip today). Android asks for notification permission the first
  time you turn a reminder on. The time is saved in the task note as `reminder: "08:30"`, and the
  task list shows it next to the frequency.
- **New task form.** The wall of pills is gone: frequency is a short list with a hint for the chosen
  option, weekdays are round day toggles, health goal and the target comparison are segmented
  controls, and the health goal and value/objective links live in a collapsed *More options* card
  (checkable rows instead of pills) that summarises what is set.

## [0.18.0] - 2026-10-08

_Readable week notes that close themselves_

- **New week note format.** Task instances and health values moved out of the frontmatter into
  `## Health` and `## Instances` sections of the note body, next to `## Ledger`. Instances are
  checklist items and every instance and ledger entry links to its task, penalty, reward or theme
  note (`[[MdHabits/tasks/…|Orar]]`), so a week reads naturally in Obsidian. Ledger entries now
  carry the name of what they refer to instead of a sentence ("Orar" rather than "Concluída: Orar").
  Older notes are not read anymore: the vault was converted once.
- **Points checkpoints.** Each week records `pointsAtWeekStart`, kept up to date while the week is
  open. More than 7 days after a week ends, MdHabits closes it: it writes `pointsAtWeekEnd`, marks
  `closed: true`, and from then on reads only its frontmatter — the balance builds on that
  checkpoint instead of re-adding the whole history, and a closed week is never written again. The
  report of a past week still shows everything, reading the closed note on demand.
- Missed habit days are charged only in weeks that are still open, and a completed ad-hoc task is
  now stamped on the task itself (`done_on`), so it stays done after its week closes.

## [0.17.0] - 2026-10-08

_Live sync with your vault_

- **Changes from other devices show up while the app is open.** MdHabits now watches the vault
  folder while it is in the foreground and reloads any note that changed on disk — e.g. a task
  checked off on another device and synced by Syncthing, or a note edited in Obsidian. It keeps
  each note's last-modified time in memory and reloads a note whenever that time changes, so an
  edit to an old week is picked up too (even when the sync tool carries over an older timestamp).
  Notes deleted elsewhere disappear; a note left broken by a manual edit keeps its last good
  version until it is fixed.
- **Syncthing conflict copies are ignored.** When both devices changed the same note, Syncthing
  keeps the losing version beside it as `….sync-conflict-….md`; MdHabits used to read that copy as
  the same week and could show its stale state instead of the real note. Week notes are now only
  read from their own `<week>.md` file.

## [0.16.0] - 2026-10-02

_Delete tasks, task filters and a cleaner list_

- **Delete a task.** Open a task on the task management screen and tap "Delete task" (it asks to
  confirm). The task is removed for good; points it already earned stay in your history.
- **Frequency filters** on the task management screen: show only All, Ad-hoc, Weekly, Daily,
  Days of week, or Habit tasks. Days of week tasks get their own chip so they stay reachable.
- The **"+ New" button** on the task management screen is now a larger, filled button that is easier
  to see and tap.
- **Completed ad-hoc tasks are hidden** from the task management screen: once an ad-hoc task has been
  checked off it is done for good, so it no longer clutters the list.

## [0.14.0] - 2026-10-02

_Health Connect: tasks that check themselves off_

- **Health goals on tasks (Android).** A task can now carry a health goal — at least N steps, at
  least N hours of sleep, or at most N kg — and MdHabits checks it off by itself on the days
  Health Connect shows the goal was met. Turn it on in Settings → Health Connect (it asks for
  read access to steps, sleep, and weight), then pick the goal when creating or editing a task.
- The sync runs every time Home opens (and on demand via "Sync now"). Daily, weekday, and habit
  tasks are completed for today and yesterday, so a late walk still counts the next morning;
  weekly tasks once any day of the week met the goal; ad-hoc tasks once. It only ever checks
  tasks off, never unchecks them, and runs before missed habits are charged.
- Home shows today's value under each task with a goal (e.g. "Steps: 6240 · ≥ 8000").
- The daily values are written into the week's note (`weeks/<weekId>.md`, a `health` property),
  so they show up in Obsidian. Nothing is sent anywhere; the app never writes to Health Connect.
- Health goals are Android-only for now; iOS and Desktop hide them.
- **Fix:** the create/edit sheets now scroll, so the Save button stays reachable when the form is
  taller than the screen (e.g. a task with a health goal and several links, or with the keyboard open).

## [0.13.1] - 2026-09-30

_Ad-hoc tasks stay done_

- A **completed ad-hoc task no longer comes back** in later weeks. Until now its completion was only
  remembered for the week it was made in, so it reappeared on Home (and in the weekly review) after
  the week turned. Completion now counts from any week, finished ad-hoc tasks are left out of the
  review's planning list, and checking one off a second time can't credit its points twice.

## [0.13.0] - 2026-09-30

_Desktop app_

- MdHabits now runs on the **desktop** (Windows, macOS and Linux) with the same UI and features as
  the phone apps. Your vault is any folder you choose with the system folder dialog, and until you
  pick one notes are kept in `~/.mdhabits/vault`. Run it with `./gradlew :desktopApp:run`.

## [0.12.1] - 2026-09-25

_New app icon_

- MdHabits has its **own icon**: a check mark inside a circle, on the app's paper tones. On iOS it
  follows the Home Screen style: a dark version in dark mode and a tinted one when icons are tinted.
  On Android it is an adaptive icon, and on Android 13+ it also supports themed icons.

## [0.12.0] - 2026-09-14

_Reports of past weeks_

- Home's week badge now opens a **calendar of past weeks**. It shows one month at a time, a row per
  ISO week, and only the weeks your journal has records for can be opened — the rest are there for
  orientation. The month arrows stop at the current month and at your oldest recorded week.
- Picking a week opens its **report, read-only**: the week's stats, everything the ledger recorded
  (tasks completed, objectives, slips, redemptions) and the journal written in that week's review.
  A closed week is history — nothing on that screen can be edited.
- The report's **balance is now the one the week closed with** instead of today's balance, so a past
  week reads as it was. This also fixes the figure shown in the weekly review.

## [0.11.0] - 2026-09-13

_Habits: the task type you lose points for missing_

- New **habit** frequency for tasks. A habit is due every day and its points work the other way
  around: finishing it earns the points as usual, but a day that ends without it done *costs* them.
  Home shows a habit's points as `±N`, and the task form explains the trade when you pick it.
- On every app open MdHabits sweeps the **last four ISO weeks** (the current one included) and
  charges every day a habit went undone. Today is never charged — you have until the end of the
  day — and neither are days before the task became a habit, so adding one can't bill your past.
  Each missed day is charged only once, and the charges show up in the week's report as slips.
- Week notes now record **every day** a task was completed on (`dates` in each instance), not just
  the last one, which is what lets the sweep tell a missed day from a done one. Notes written by
  earlier versions keep working: their single completion stamp is read as that one day.

## [0.10.0] - 2026-09-09

_mdPrayer integration_

- Optional integration with mdPrayer in Settings: point it at the same folder mdPrayer
  stores its data in, link one habit to mdPrayer's daily prayer log, and MdHabits marks
  that habit done for the days mdPrayer recorded a fully-prayed day in the current week.
  Syncs automatically on app open and on demand via a "Sync now" button.
- The iOS folder picker is now fully implemented (it previously always canceled),
  using `UIDocumentPickerViewController` and a security-scoped bookmark — needed for
  the mdPrayer integration, and usable for the main data folder as well.

## [0.9.1] - 2026-09-09

_Ad-hoc tasks drop off once completed_

- Completing an ad-hoc (unscheduled) task now removes it from the Home task list right
  away instead of leaving it checked off in the Ad-hoc section. It still counts toward
  the week's points balance and the "done of" progress total.

## [0.9.0] - 2026-07-21

_Onboarding recognizes existing vaults_

- Picking a folder during onboarding that already contains an annual theme note
  (`theme/<year>.md`) now skips the setup steps (values, theme, tasks, rewards) and jumps
  straight to the final step: the folder is an existing vault, so its notes are used as-is
  and nothing is seeded over them. The folder card shows a hint when this happens.

## [0.8.0] - 2026-07-21

_App version in Settings_

- Settings has a new "About" section showing the installed app version. The value is
  read from the platform itself (Android `versionName` / iOS `CFBundleShortVersionString`),
  so it always matches the released build.

## [0.7.0] - 2026-07-21

_One note per week + review-driven week start_

- Each week now lives in a single Markdown note, `weeks/<weekId>.md` (e.g.
  `weeks/2026-W27.md`): planned/completed tasks in the frontmatter, the weekly-review
  journal as the note body, and the points ledger as bullet lines under a `## Ledger`
  heading. The separate `ledger/` and `reviews/` notes are gone — existing vaults are
  migrated automatically on the first launch (legacy files are folded into the week
  notes and removed).
- The weekly review now closes one week and opens the next: the report, journal, and
  objective ratings are written into the **previous** week's note, and committing tasks
  creates the **new** week's note.
- The weekly-review button on Home only appears while the current week's note doesn't
  exist yet — after the review (or anything else) creates it, the button disappears
  until the next week starts.

## [0.6.0] - 2026-07-21

_Edit everything in Manage_

- Tasks, objectives, values, penalties, and rewards can now be edited: tap any item in
  the Manage tab to open it in the form sheet, change its fields, and save. Tasks keep
  their completion history and links; an objective keeps its achieved state; descriptions
  written in Obsidian are preserved.

## [0.5.0] - 2026-07-21

_Task scheduling: daily, weekly, weekday, and ad-hoc tasks_

- Tasks now have four frequencies: **daily**, **weekly**, on **certain days of the week**
  (pick the weekdays in the task form), or **ad-hoc** (unscheduled, done whenever). The
  previous "one-off" frequency became ad-hoc; existing notes load unchanged.
- Home is organized into three sections: **Today** (daily tasks plus weekday tasks due
  today), **This week** (weekly tasks), and **Ad-hoc**. Weekday tasks only appear on
  their scheduled days.
- Daily and weekday tasks reset each day: checking one counts (and pays points) for that
  day only, while weekly and ad-hoc completions keep counting for the whole week.

## [0.4.1] - 2026-07-21

_Fix: onboarding data now reaches the vault_

- Fixed a bug where everything created during onboarding (annual theme with its
  objectives, tasks, penalties, values, and rewards) was written to the app-private
  fallback folder instead of the vault folder picked in the first step, so the Markdown
  notes never appeared in the vault and the data was gone on the next launch. The vault
  choice is now persisted before any note is written.
- Picking a (new) data folder in Settings now copies the existing notes into it, so data
  created before choosing a folder — or in a previously chosen one — is no longer left
  behind. Notes already present in the new folder are kept, never overwritten.

## [0.4.0] - 2026-07-21

_Multiline theme description_

- The annual-theme description in onboarding is now a multiline text area (like the
  weekly-review journal), so the theme's motivation can be written with line breaks.

## [0.3.0] - 2026-07-21

_Language selector_

- Choose the app language (English, Português, Español) directly in the app: a selector
  now sits on the first onboarding screen and in a new "Language" section in Settings.
  Languages are listed in their own names, the change applies instantly, and the choice
  persists across launches (before choosing, the app follows the system language).

## [0.2.0] - 2026-07-21

_Markdown storage_

Data now lives as Markdown notes in your vault instead of only in memory.

- Everything you create is saved as a Markdown note in the folder you picked during
  onboarding (Android; via the system folder picker) or in the app's `Documents/MdHabits`
  folder (iOS), and is loaded back on the next launch.
- Obsidian-friendly layout: one note per value, task, penalty, and reward (`<id>.md`),
  plus `theme/<year>.md`, `weeks/<week>.md` (planned/completed habits),
  `reviews/<week>.md` (journal as the note body), and an append-only points ledger in
  `ledger/<week>.md` — the balance is always derived from the ledger, never stored.
- Notes stay editable outside the app: frontmatter parsing is lenient, and a note the
  app can't understand is skipped instead of breaking the load.
- If no vault folder is chosen, data is stored in app-private storage so nothing is lost.

## [0.1.0] - 2026-07-03

_Paper journal design_

First tracked release. Implements the full "App Hábitos" design across every screen.

- **Onboarding** (6 steps): data folder, personal values, annual theme + three
  objectives, tasks & penalties, rewards, and a "done" confirmation.
- **Home**: notebook-margin layout with the rotated week badge, annual-theme header,
  penalty/redeem actions, recurring vs. one-off task sections with check-to-complete
  and a points toast, and the weekly-review call to action.
- **Redeem**: dark balance card plus reward cards with available / insufficient states.
- **Manage (Cadastros)**: category chips (tasks, objectives, values, penalties,
  rewards) with an "+ new" entity sheet.
- **Settings**: data folder, backup, week start, review reminder, and annual-theme link.
- **Annual theme**: theme title/description with three objective cards showing progress.
- **Weekly review** (2 steps): live week report, journal, proximity scale, and
  next-week task commitments.
- **Design system**: warm paper palette, Caveat/Karla/Lora typography, dashed borders,
  hard-offset buttons, hand-drawn icons, a custom paper tab bar, bottom sheets, and toasts.
- Localized in English, Portuguese, and Spanish.
- Unit tests cover the points ledger, week calculations, and the Home, Redeem, Manage,
  and weekly-review ViewModel logic (shared, run on both Android host and iOS simulator).
