# NOTIFY ME — COMPLETE SYSTEM AUDIT, IMPLEMENTATION HISTORY & PROJECT STATUS REPORT

**Audit date:** 2026-12-26  
**Project root:** `D:/MyAndroidProjects/NotifyMe`  
**Audit mode:** Strictly read-only (no application source, resource, schema, dependency, or Gradle file was modified; no APK was generated during this audit).

> **Executive Summary:** Notify Me is a well-structured, offline-first single-module Kotlin/Jetpack Compose Android app (`com.notifyme.app`, `minSdk 26`, `targetSdk 36`, Room DB v2). Its core CRUD, recurrence, scheduling, reconciliation, notification privacy, tone/personalization, EN/AM localization, and local profile subsystems are cleanly architected around a single repository (`SchedulingReminderRepository` over `RoomReminderRepository`) and a single scheduler (`ScheduleSynchronizer` over `AndroidAlarmGateway`). There are **no duplicate schedulers, no duplicate reminder models, no direct DB access from UI, and no network code/permissions**. All **174 JVM unit tests (21 suites)** were re-executed fresh during this audit using JDK 21 and **passed (0 failures, 0 errors, 0 skipped)**. However, **zero instrumented tests (22 written) and zero real-device notification/alarm/reboot/upgrade flows were verified** because no device or emulator is attached; **lint failed offline** due to an uncached artifact (`lint-gradle:31.12.2`); **two bottom-bar tabs (Calendar, History) remain placeholder screens**; several **schema/model capabilities have no UI** (snooze action, completion notes, reminder sound picker, history deletion, quick checklist toggle); and a handful of **low-to-medium defects** were confirmed (detailed in Section 8).

---

## 1. Project Overview

### 1.1 Identity & Configuration (verified from source)
- **App name:** `Notify Me` (EN & AM)
- **Package / applicationId / namespace:** `com.notifyme.app`
- **Version:** `versionCode = 1`, `versionName = "0.1.0"`
- **SDK levels:** `minSdk = 26`, `targetSdk = 36`, `compileSdk = 36`
- **JVM target:** Java/Kotlin `17`
- **Gradle / AGP / Kotlin / KSP / Compose / Room (from `gradle/libs.versions.toml`):**
  - Gradle wrapper: `8.14.3` (`gradle/wrapper/gradle-wrapper.jar` **is present** and functional)
  - AGP: `8.12.2`
  - Kotlin: `2.2.20` (with Compose compiler plugin `2.2.20`)
  - KSP: `2.2.20-2.0.3`
  - Compose BOM: `2025.09.00`
  - `activity-compose`: `1.11.0`
  - `navigation-compose`: `2.9.3`
  - `core-ktx`: `1.17.0`
  - `appcompat`: `1.7.1`
  - `datastore-preferences`: `1.1.7`
  - `lifecycle-viewmodel-compose` / `lifecycle-runtime-compose`: `2.9.3`
  - `room-runtime` / `room-ktx` / `room-compiler`: `2.7.2`
  - Test deps: `junit:4.13.2`, `kotlinx-coroutines-test:1.10.2`, `androidx.test.ext:junit:1.2.1`, `androidx.test:runner:1.6.2`, `androidx.test:core:1.6.1`
- **Release build config (`app/build.gradle.kts`):** `isMinifyEnabled = false`, no `signingConfig`, no `proguard-rules.pro`.
- **Version control:** `.git` directory does **not** exist in the project root (no commit history available).
- **Documentation drift:** `PROJECT_CONTEXT.md` records an incremental history across Stages 2–11 and "Release preparation", but its top **Status** block and **Planned stages** section contradict the later sections (e.g., still claiming `gradle-wrapper.jar` is missing and Stages 7–9 were never compiled, while the bottom section confirms the wrapper JAR was generated and builds succeeded).

### 1.2 Manifest & Components (`app/src/main/AndroidManifest.xml`)
- **Permissions declared (3 only, no `INTERNET`):**
  1. `android.permission.POST_NOTIFICATIONS`
  2. `android.permission.RECEIVE_BOOT_COMPLETED`
  3. `android.permission.SCHEDULE_EXACT_ALARM`
- **Application flags:** `android:name=".NotifyMeApplication"`, `android:allowBackup="false"`, `android:icon="@mipmap/ic_launcher"`, `android:localeConfig="@xml/locales_config"`, `android:supportsRtl="true"`, `android:theme="@style/Theme.NotifyMe"`.
- **Components:**
  - `MainActivity` — `exported="true"`, `launchMode="singleTop"`, launcher intent-filter. Extends `AppCompatActivity` (required for per-app locale switching).
  - `AlarmReceiver` — `exported="false"`. Receives fired `ACTION_ALERT` alarms.
  - `SystemEventReceiver` — `exported="false"`. Intent-filter for `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, `TIME_SET`, `TIMEZONE_CHANGED`, `SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED`.
  - `androidx.appcompat.app.AppLocalesMetadataHolderService` — `enabled="false"`, `exported="false"`, `autoStoreLocales="true"` (AppCompat API ≤ 32 locale persistence).

---

## 2. Actual Architecture & Directory Structure

The project follows a clean, manual-DI **MVVM + Repository + Domain/Ports + Platform Adapters** architecture inside a single Gradle module (`:app`). No Hilt/Dagger, no WorkManager, no JobScheduler, and no networking libraries exist.

### 2.1 Dependency Wiring (`NotifyMeApplication.kt` / `AppContainer`)
```
NotifyMeApplication
 └── AppContainer (lazy singletons)
      ├── settingsRepository: DataStoreSettingsRepository (user_settings DataStore)
      ├── languageManager: AppLanguageManager (AppCompatDelegate per-app locales)
      ├── database: NotifyMeDatabase (Room v2, "notifyme.db", MIGRATION_1_2, no destructive fallback)
      ├── roomReminderRepository: RoomReminderRepository (private; read by scheduling to avoid recursion)
      ├── notificationPoster: ReminderNotificationPoster (implements ReminderAlertNotifier & NotificationDismisser)
      ├── scheduleSynchronizer: ScheduleSynchronizer
      │     ├── loadActive = { roomReminderRepository.getAllActive() }
      │     ├── gateway = AndroidAlarmGateway(appContext)
      │     ├── registry = SharedPrefsScheduleRegistry(appContext)
      │     └── loadInactiveKeys = { database.advanceAlertDao().getInactiveAlertKeys()... }
      ├── reminderRepository: SchedulingReminderRepository (wraps roomReminderRepository + scheduleSynchronizer + notificationPoster)
      ├── alertDelivery: AlertDelivery (reads roomReminderRepository + settingsRepository; calls notificationPoster + scheduleSynchronizer)
      └── Use cases (all wired to SchedulingReminderRepository):
            CompleteReminder, ReopenReminder, ArchiveReminder, RestoreReminder, DeleteReminder
```

### 2.2 Directory Tree (source & key artifacts)
```text
D:/MyAndroidProjects/NotifyMe/
├── PROJECT_CONTEXT.md (392 lines)
├── build.gradle.kts, settings.gradle.kts, gradle.properties, gradlew, gradlew.bat
├── gradle/
│   ├── libs.versions.toml
│   └── wrapper/ (gradle-wrapper.jar, gradle-wrapper.properties)
├── tools/
│   └── static_checks.py
└── app/
    ├── build.gradle.kts
    ├── schemas/com.notifyme.app.data.local.db.NotifyMeDatabase/
    │   └── 2.json  (NOTE: 1.json is missing)
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml
        │   ├── java/com/notifyme/app/
        │   │   ├── NotifyMeApplication.kt
        │   │   ├── MainActivity.kt
        │   │   ├── data/
        │   │   │   ├── local/db/ (NotifyMeDatabase.kt, Converters.kt, entity/ReminderEntities.kt,
        │   │   │   │              dao/{ReminderDao,AdvanceAlertDao,CompletionDao,LegalChecklistDao}.kt)
        │   │   │   ├── local/prefs/SettingsDataStore.kt
        │   │   │   ├── mapper/ReminderMappers.kt
        │   │   │   └── repository/{ReminderRepository,SchedulingReminderRepository,SettingsRepository}.kt
        │   │   ├── domain/
        │   │   │   ├── model/{Reminder,ReminderEnums,ReminderStatus,DueTimeResolver,UserSettings}.kt
        │   │   │   ├── scheduling/{Ports,AlertPlanner,AlertDelivery,AlarmModePolicy,
        │   │   │   │               NotificationContent,RecurrenceCalculator,ScheduleSynchronizer}.kt
        │   │   │   └── usecase/{CompleteReminder,ReopenReminder,ManageReminder}.kt
        │   │   ├── platform/
        │   │   │   ├── locale/AppLanguageManager.kt
        │   │   │   ├── notification/{NotificationChannels,NotificationCapabilities,ReminderNotificationPoster}.kt
        │   │   │   └── scheduling/{AlarmReceiver,AndroidAlarmGateway,NotifyMeIntents,
        │   │   │                   SharedPrefsScheduleRegistry,SystemEventReceiver}.kt
        │   │   └── ui/
        │   │       ├── NotifyMeApp.kt, PlaceholderScreen.kt
        │   │       ├── theme/Theme.kt
        │   │       ├── common/{Formatting,ReminderLabels,ReminderActionMessage}.kt
        │   │       ├── components/{StatusChip,ConfirmCompleteDialog}.kt
        │   │       ├── home/{HomeState,HomeViewModel,HomeScreen,ReminderCard}.kt
        │   │       ├── details/{ReminderDetailsViewModel,ReminderDetailsScreen}.kt
        │   │       ├── form/{ReminderFormLogic,ReminderFormViewModel,ReminderFormScreen}.kt
        │   │       └── settings/{SettingsViewModel,SettingsScreen,ProfileScreen,
        │   │                     AboutDeveloperScreen,ReminderHealthSection}.kt
        │   └── res/
        │       ├── drawable/{ic_stat_notify.xml,ic_launcher_foreground.xml}
        │       ├── mipmap-anydpi-v26/ic_launcher.xml
        │       ├── values/{strings.xml (239 strings, 11 plurals),developer_info.xml (6 placeholders),themes.xml,colors.xml}
        │       ├── values-am/strings.xml (239 strings, 11 plurals — DRAFT)
        │       └── xml/locales_config.xml
        ├── test/java/com/notifyme/app/ (21 test classes + testutil/Fakes.kt = 174 @Test methods)
        └── androidTest/java/com/notifyme/app/ (5 test classes = 22 @Test methods; NEVER executed)
```

---

## 3. Feature Implementation Inventory

### A. Reminder Management
| Sub-feature | Files | Screen / Entry | ViewModel | Repo / Use Case | DB Tables | Real Data? | State | Tests (JVM / Device) | Integration Issues |
|---|---|---|---|---|---|---|---|---|---|
| Create reminder | `ReminderFormScreen.kt`, `ReminderFormViewModel.kt`, `ReminderFormLogic.kt` | FAB / Empty state → `add_reminder` | `ReminderFormViewModel(null)` | `SchedulingReminderRepository.save` | `reminders`, `advance_alerts`, `legal_details`, `checklist_items` | Yes | Complete (JVM-verified; UI unverified) | `ReminderFormLogicTest` (27), `ReminderFormViewModelTest` (9) / `RoomReminderRepositoryTest` (not run) | `zonePolicy` / `dueIsInPast` nuance (D-02, D-03); no unsaved-changes prompt |
| Edit reminder | Same as Create | Details → `reminder/{id}/edit` | `ReminderFormViewModel(id)` | `SchedulingReminderRepository.save` | Same | Yes | Partial (minor issues) | Same | D-02 (stale `zonePolicy`/`zoneId` on type change), D-04 (disabled alerts dropped on save); archived reminders cannot be edited (by design) |
| View details | `ReminderDetailsScreen.kt`, `ReminderDetailsViewModel.kt` | Home card / Notification tap → `reminder/{id}` | `ReminderDetailsViewModel(id)` | `observe(id)`, `observeHistoryForReminder(id)` | All 5 tables | Yes | Complete (UI unverified) | `ReminderDetailsViewModelTest` (3) / None | Duplicate back-stack entry possible on notification tap (D-01) |
| Delete reminder | `ReminderDetailsScreen.kt`, `ConfirmDeleteDialog`, `ManageReminder.kt` | Details → Delete button + confirm dialog | `ReminderDetailsViewModel.delete` | `DeleteReminder(keepHistory=true)` → `SchedulingReminderRepository.deleteReminder` | `reminders` (cascade child tables), `completion_records` (`SET NULL`) | Yes | Complete (keepHistory=true only) | `ManageReminderTest` (6), `ReminderDetailsViewModelTest` (3) / `RoomArchiveDeleteTest` (not run) | No UI option for `keepHistory = false` (D-11) |
| Complete reminder | `HomeScreen.kt`, `ReminderCard.kt`, `ReminderDetailsScreen.kt`, `CompleteReminder.kt` | Home card / Details → "Mark as completed" + confirm dialog | `HomeViewModel.completeReminder`, `ReminderDetailsViewModel.complete` | `CompleteReminder` → `recordCompletion(..., note = null)` | `reminders`, `completion_records` | Yes | Complete (no note input UI) | `CompleteReminderTest` (5), `HomeViewModelTest` (9) / `RoomReminderRepositoryTest` (not run) | Repeating reminders advance occurrence; **checklist `isDone` is not reset** (R-16); `note` always `null` (D-11) |
| Reopen completed | `ReminderDetailsScreen.kt`, `ReopenReminder.kt` | Details → Reopen + confirm dialog | `ReminderDetailsViewModel.reopen` | `ReopenReminder` → `reopen(id)` | `reminders` (`completion_records` untouched) | Yes | Complete (UI unverified) | `ReopenReminderTest` (2), `SchedulingReminderRepositoryTest` (8) / `RoomReminderRepositoryTest` (not run) | Reopening schedules future alerts again; past completion row stays in Completed count (R-17) |
| Archive reminder | `ReminderDetailsScreen.kt`, `ManageReminder.kt` | Details → Archive (no confirm dialog) | `ReminderDetailsViewModel.archive` | `ArchiveReminder` → `archive(id)` | `reminders` | Yes | Complete (UI unverified) | `ManageReminderTest`, `ReminderDetailsViewModelTest` / `RoomArchiveDeleteTest` (not run) | Cancels alarms + dismisses shown notifications |
| Restore archived | `ReminderCard.kt` (`ArchivedCard`), `ReminderDetailsScreen.kt`, `ManageReminder.kt` | Home > Archived / Details → Restore | `HomeViewModel.restoreReminder`, `ReminderDetailsViewModel.restore` | `RestoreReminder` → `unarchive(id)` | `reminders` | Yes | Complete (UI unverified) | `ManageReminderTest`, `ReminderDetailsViewModelTest` / `RoomArchiveDeleteTest` (not run) | `refreshDueTimes()` not run on restore (R-07); HomeVM shares `completing` guard (R-13) |
| List & filters | `HomeScreen.kt`, `HomeState.kt`, `HomeViewModel.kt`, `ReminderCard.kt` | `home` tab | `HomeViewModel` | `observeActive`, `observeHistory`, `observeArchived` | `reminders`, `completion_records`, child tables | Yes | Complete (UI unverified) | `HomeStateTest` (7), `HomeViewModelTest` (9) / None | Filters: All, Upcoming, Today, Overdue, Completed (history rows), Archived |
| Overdue / Upcoming | `ReminderStatus.kt`, `HomeState.kt` | Home summary cards & filter chips | `HomeViewModel` (60s tick) | Computed in memory via `ReminderStatusClassifier` | `reminders` | Yes | Complete | `ReminderStatusTest` (10), `HomeStateTest` (7) / None | `ReminderDao.observeOverdue`/`observeUpcoming` exist in DAO/Repo but are unused by UI (R-12) |
| Empty / loading / error states | `HomeScreen.kt`, `ReminderDetailsScreen.kt`, `ReminderFormScreen.kt`, `SettingsScreen.kt` | All active screens | Corresponding VMs | Flow `.catch` / try-catch | N/A | Yes | Complete (UI unverified) | `HomeViewModelTest`, `ReminderFormViewModelTest`, `ReminderDetailsViewModelTest` | Form `notFound` covers both missing & load-exception with same message |

### B. Reminder Categories
All categories map to `ReminderType`, `BillKind`, and `LegalKind` in `domain/model/ReminderEnums.kt`, stored by enum name in Room with safe fallback defaults in `Converters.kt`.
- **Bills (`BILL` + `BillKind`):** `WATER`, `ELECTRICITY`, `INTERNET`, `RENT`, `OTHER`. Supports optional `amount` + ISO 4217 currency (default `ETB`), recurrence, alerts, checklist. **Implemented** (verified by unit tests; parsing pitfall D-05 noted).
- **Subscriptions (`SUBSCRIPTION`):** Uses `usesAmount(type) == true`, supports monthly/quarterly (`MONTH × 3`)/annual (`YEAR × 1`)/custom recurrence. **Implemented**.
- **Recurring events (`PERSONAL_EVENT`, `COMMUNITY_MEETING`):** Full recurrence support, alerts, checklist, location. **Implemented**.
- **Monthly & annual duties (`DUTY`):** Same recurrence options. **Implemented**.
- **Court dates & client appointments (`LEGAL` + `LegalKind`):** `HEARING`, `CLIENT_APPOINTMENT`, `FILING_DEADLINE`, `PREPARATION_TASK`. Defaults to `ZonePolicy.FIXED`. Stores sensitive fields (`courtName`, `caseReference`, `clientName`, `notes`) in separate `legal_details` table; never shown on Home cards or notifications. **Implemented** (D-02 applies if changed from another type during edit).
- **General appointments (`APPOINTMENT`):** Defaults to `ZonePolicy.FIXED`. **Implemented**.

### C. Scheduling & Notifications
- **Multiple advance alerts:** `ALERT_PRESETS` (0 min, 1d, 3d, 7d) + preserves any non-preset offsets already stored (unless `enabled = false`, see D-04). Stored as `offsetMinutes` in `advance_alerts` with unique index `(reminderId, offsetMinutes)`. **Implemented** (`AlertPlannerTest`, `ScheduleSynchronizerTest`).
- **Exact alarm scheduling:** `AlarmModePolicy.choose` uses `EXACT` (`setExactAndAllowWhileIdle`) only when `offsetMinutes < 1440` AND exact alarms are allowed; otherwise `INEXACT` (`setAndAllowWhileIdle`). `SecurityException` falls back to inexact. **Implemented** (unverified on device).
- **Notification delivery:** `AlarmReceiver` → `goAsync()` → `AlertDelivery.deliver()` → re-checks Room (exists, active, alert enabled, trigger within ±60s tolerance, not >12h late) → `ReminderNotificationPoster.notify()` → `scheduleSynchronizer.sync()`. **Implemented** (unverified on device).
- **Recurring reminder scheduling:** On completion, `RoomReminderRepository.recordCompletion` computes next occurrence via `RecurrenceCalculator.nextAfter` (wall-clock, preserves `anchorDay` 1–31, skips missed occurrences when completed late, finishes series if past `endDate`), updates `dueLocal`/`dueAt`, clears `snoozedUntil`, then `SchedulingReminderRepository` calls `syncQuietly()`. **Implemented**.
- **Edit / replace / complete / archive / delete / reopen / restore alarm sync:** All mutations pass through `SchedulingReminderRepository`, which persists to Room first, dismisses shown notifications where applicable (complete/archive/delete), and calls `ScheduleSynchronizer.sync()`. `AlarmKey(reminderId, offsetMinutes)` gives a unique data URI (`notifyme://alert/{id}/{offset}`) so rescheduling replaces in place. **Implemented** (JVM-verified; device unverified).
- **Reboot / update / time / timezone / exact-alarm permission recovery:** `SystemEventReceiver` handles `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, `TIME_SET`, `TIMEZONE_CHANGED`, and `SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED`. `NotifyMeApplication.onCreate()` also calls `refreshDueTimes()` (which syncs alarms). **Implemented** (device unverified).
- **Permissions & channels:** `POST_NOTIFICATIONS` requested once via rationale dialog after first save with alerts (`NotifyMeApp.kt`). Two channels (`advance_alerts` = `IMPORTANCE_DEFAULT`, `due_alerts` = `IMPORTANCE_HIGH`, vibration enabled) created/refreshed in `NotificationChannels.ensure()`. Live status + system-settings deep links live in `ReminderHealthSection.kt`. **Implemented** (device unverified).
- **Scheduling failures & recovery:** Write-ahead `SharedPrefsScheduleRegistry` (`commit()` off main thread) + Room-derived `getInactiveAlertKeys()` safety net + failed keys retained in registry for retry + `AlertDelivery` re-validation on fire. **Implemented**, though failures are silently swallowed with no user warning (R-08).

### D. Database & Data Integrity
- See Section 4 for full schema breakdown. All 5 tables, FKs, indices, and `MIGRATION_1_2` match `2.json` and Kotlin entities.
- Persistence survives restart (Room SQLite + Preferences DataStore); no destructive migration fallback.
- Duplicate records guarded by unique index `(reminderId, offsetMinutes)`, atomic `isSaving` / `completing` double-tap guards, and Room transactions.
- **Gap:** `1.json` schema snapshot is absent, so Room's full `MigrationTestHelper` 1→2 verification does not exist.

### E. User Interface & Navigation
- Routes declared in `NotifyMeApp.kt`:
  - `home` → `HomeScreen` (real)
  - `calendar` → `PlaceholderScreen` (**placeholder!**)
  - `history` → `PlaceholderScreen` (**placeholder!**)
  - `settings` → `SettingsScreen` (real, includes `ReminderHealthSection`)
  - `add_reminder` → `ReminderFormDestination(null)` (real)
  - `reminder/{reminderId}` (`LongType`) → `ReminderDetailsScreen` (real)
  - `reminder/{reminderId}/edit` (`LongType`) → `ReminderFormDestination(id)` (real)
  - `profile` → `ProfileScreen` (real)
  - `about_developer` → `AboutDeveloperScreen` (real; reads placeholder XML values)
- Navigation arguments match destinations (`ARG_REMINDER_ID = "reminderId"` as `NavType.LongType`).
- Back navigation uses `TopAppBar` back arrow (`navController.popBackStack()`) and deletes pop back before snackbar.
- **Gap:** Notification tap navigation lacks `launchSingleTop` (D-01). No unsaved-changes confirmation when leaving `ReminderFormScreen` (R-11).

### F. Personalization & Language
- **English & Amharic:** Verified via PowerShell XML audit: **239 EN strings = 239 AM strings**, **11 EN plurals = 11 AM plurals**, **0 missing keys**, **0 format-argument mismatches**, **0 unused EN strings**. `locales_config.xml` registers `en` and `am`. `AppLanguageManager` delegates exclusively to `AppCompatDelegate` (not duplicated in DataStore). Amharic wording is marked **DRAFT** (not native-speaker reviewed).
- **Local profile:** `display_name` (max 40 chars) stored in `user_settings` DataStore. Greeting used on Home and notifications only when `personalizedMessages == true` and name is non-blank.
- **Message tones:** `FRIENDLY`, `CALM`, `PROFESSIONAL`, `LIGHTLY_PLAYFUL`, `OFF`. `OFF` omits notification greeting even when personalization is on.
- **Reminder sounds:** **Missing** in-app picker (0 sound-selection references in source); relies solely on OS notification channel defaults (`NotificationChannels.kt`).
- **Lock-screen privacy:** `hideDetailsOnLockScreen` defaults to **`true`**. When ON, `VISIBILITY_PRIVATE` + public version showing only `Notify Me` / `"You have a reminder"`. When OFF, `VISIBILITY_PUBLIC`.

---

## 4. Database Architecture (`NotifyMeDatabase`, version `2`)

- **File:** `notifyme.db` (plain unencrypted SQLite in private app storage).
- **Schema export:** `app/schemas/com.notifyme.app.data.local.db.NotifyMeDatabase/2.json` (`identityHash = 5c1f3466e4d755471be92fb457b8d6ca`). `1.json` is **missing**.
- **Destructive fallback:** **Disabled** (not called in `NotifyMeDatabase.create()`).
- **Migrations:** `MIGRATION_1_2` executes `ALTER TABLE reminders ADD COLUMN recurrenceAnchorDay INTEGER` and is registered in `Migrations.ALL`.

### 4.1 Tables, Foreign Keys & Indices (verified against `2.json`)
| Table | PK | Foreign Keys | Indices | Notes |
|---|---|---|---|---|
| `reminders` | `id` (auto) | None | `(isArchived, isCompleted, dueAt)` (non-unique); `(type)` (non-unique) | Embeds recurrence (`recurrenceUnit`, `recurrenceInterval`, `recurrenceEndDate`, `recurrenceAnchorDay`), `snoozedUntil`, `isCompleted`/`completedAt`, `isArchived`/`archivedAt`, `dueAt` (cached UTC ms), `dueLocal` (authoritative ISO-8601). |
| `advance_alerts` | `id` (auto) | `reminderId → reminders(id)` `ON DELETE CASCADE` | `(reminderId, offsetMinutes)` (**UNIQUE**) | Offsets in minutes before due (`0` = at due time). |
| `legal_details` | `reminderId` | `reminderId → reminders(id)` `ON DELETE CASCADE` | None extra | 0..1 per reminder; holds `legalKind`, `caseReference`, `courtName`, `clientName`, `notes`. |
| `checklist_items` | `id` (auto) | `reminderId → reminders(id)` `ON DELETE CASCADE` | `(reminderId, sortOrder)` (non-unique) | Replaced in full on every reminder save. |
| `completion_records` | `id` (auto) | `reminderId → reminders(id)` `ON DELETE SET NULL` | `(reminderId)`; `(completedAt)` | Stores snapshots (`titleSnapshot`, `typeSnapshot`, `occurrenceDueAt`, `amountMinorSnapshot`, `currencySnapshot`) so history survives hard delete. |

### 4.2 Unused DAO / Repository Surface
The following methods compile and exist in `ReminderDao` / `AdvanceAlertDao` / `ReminderRepository` but have **zero callers in `ui/` or `platform/`**:
- `observeActiveByType(type)`, `observeOverdue(now)`, `observeDueBetween(from, toExclusive)`, `observeUpcoming(from)`, `observeHistoryByType(type)`, `deleteHistoryRecord(recordId)`
- `AdvanceAlertDao.setEnabled(id, enabled)`, `AdvanceAlertDao.observeForReminder(reminderId)` (note `setEnabled` *is* called by `RoomReminderRepository.syncAlerts()`).

### 4.3 Converters & Mappers
- `Converters.kt`: ISO-8601 text for `LocalDateTime`/`LocalDate`; enum `name` strings with safe fallback defaults (unknown `ReminderType` → `PERSONAL_EVENT`, `BillKind` → `OTHER`, `LegalKind` → `PREPARATION_TASK`, `ZonePolicy` → `FIXED`, `Priority` → `NORMAL`, `RecurrenceUnit` → `MONTH`).
- `ReminderMappers.kt`: `toEntity()` does not copy lifecycle flags (`isCompleted`, `completedAt`, `isArchived`, `archivedAt`), **which is safe today** because `RoomReminderRepository.save()` explicitly copies them from the existing DB row inside the transaction.

---

## 5. Notification Architecture

- **Single scheduler & gateway:** `ScheduleSynchronizer` + `AndroidAlarmGateway` (`AlarmManager` appears *only* in `AndroidAlarmGateway.kt` and read-only `NotificationCapabilities.kt`).
- **Identity & idempotency:**
  - Alarm `PendingIntent`: `requestCode = 0`, `action = ACTION_ALERT`, `data = notifyme://alert/{reminderId}/{offsetMinutes}`, `FLAG_IMMUTABLE | FLAG_UPDATE_CURRENT` (create) or `FLAG_NO_CREATE` (cancel/check).
  - Notification tag: `"reminder-{reminderId}:{offsetMinutes}"`, notification ID: `0`.
  - Tap `PendingIntent`: `MainActivity`, `data = notifyme://reminder/{reminderId}`, `EXTRA_REMINDER_ID`, `NEW_TASK | CLEAR_TOP`, `FLAG_IMMUTABLE | FLAG_UPDATE_CURRENT`.
- **Channels:** `advance_alerts` (`IMPORTANCE_DEFAULT`) and `due_alerts` (`IMPORTANCE_HIGH`), both with vibration enabled. Localized names refreshed on `NotifyMeApplication.onCreate()`, `MainActivity.onCreate()`, and every `notify()`.
- **Delivery gating (`AlertDelivery.kt`):**
  1. Reminder exists (`REMINDER_MISSING`).
  2. Reminder is active & id > 0 (`REMINDER_INACTIVE`).
  3. Matching `offsetMinutes` alert still exists & `enabled == true` (`ALERT_REMOVED`).
  4. Expected trigger matches `firedTriggerAt` within `60s` (`SCHEDULE_CHANGED`).
  5. `now <= expected + 12h` (`TOO_LATE`).
  6. `NotificationManagerCompat.areNotificationsEnabled()` (`NOTIFICATIONS_DISABLED`).
  7. Always runs `synchronizer.sync()` afterward so the fired alert drops and later alerts remain scheduled.
- **Write-ahead registry:** `SharedPrefsScheduleRegistry` stores only `"{reminderId}:{offsetMinutes}"` strings (zero personal/sensitive data), written with synchronous `.commit()` *before* touching `AlarmManager`.

---

## 6. End-to-End Integration Traces

1. **Creating a reminder:** `ReminderFormScreen` (Save) → `ReminderFormViewModel.save()` (validates, atomic `isSaving`, builds domain `Reminder`) → `SchedulingReminderRepository.save()` → `RoomReminderRepository.save()` (validates again, computes `dueAt`, transactionally inserts `reminders` + `advance_alerts` + `legal_details` + `checklist_items`) → `syncQuietly()` → `ScheduleSynchronizer.sync()` (mutex, `AlertPlanner.plan`, write-ahead registry, cancel obsolete, schedule planned) → `AndroidAlarmGateway.schedule()` → `AlarmManager`. Then emits `FormEvent.Saved(updated=false, hasAlerts=...)` → `NavController.popBackStack()` + snackbar + one-time `POST_NOTIFICATIONS` rationale dialog (API 33+ if alerts set).
2. **Editing a reminder:** Same flow with `reminderId != null`. `ReminderFormViewModel.load()` blocks archived reminders (`notFound = true`). `RoomReminderRepository.save()` preserves `createdAt`, `isCompleted`, `completedAt`, `isArchived`, `archivedAt`, diffs `advance_alerts` by `offsetMinutes`, upserts/deletes `legal_details`, replaces `checklist_items`. `ScheduleSynchronizer.sync()` cancels removed offsets and replaces kept/changed offsets in `AlarmManager`. **Note D-02 & D-04.**
3. **Completing a reminder:** Home/Details confirm dialog → `HomeViewModel.completeReminder()` / `ReminderDetailsViewModel.complete()` (`completing` double-tap guard) → `CompleteReminder` (rejects archived/already-completed) → `SchedulingReminderRepository.recordCompletion()` → `RoomReminderRepository.recordCompletion()` (transaction: inserts `CompletionRecordEntity` snapshot; if non-repeating → `markCompleted`; if repeating → `RecurrenceCalculator.nextAfter` → `markCompleted` if past `endDate`, else updates `dueLocal`/`dueAt` and clears `snoozedUntil`) → `dismisser.dismiss(id)` → `syncQuietly()`. **Note R-16 (checklist not reset).**
4. **Reopening a reminder:** Details confirm dialog → `ReminderDetailsViewModel.reopen()` → `ReopenReminder` (must be completed & not archived) → `SchedulingReminderRepository.reopen()` → `RoomReminderRepository.reopen()` (`isCompleted=0, completedAt=NULL`, history untouched) → `syncQuietly()` (restores future alerts).
5. **Archiving a reminder:** Details "Archive" (no confirm dialog) → `ReminderDetailsViewModel.archive()` → `ArchiveReminder` → `SchedulingReminderRepository.archive()` → `RoomReminderRepository.archive()` (`isArchived=1, archivedAt=now`) → `dismisser.dismiss(id)` → `syncQuietly()` (cancels alarms via registry + `getInactiveAlertKeys()`).
6. **Restoring a reminder:** Home `ArchivedCard` or Details "Restore" → `RestoreReminder` → `SchedulingReminderRepository.unarchive()` → `RoomReminderRepository.unarchive()` (`isArchived=0, archivedAt=NULL`) → `syncQuietly()` (rebuilds future alarms). **Note R-07 (`dueAt` column not refreshed on restore).**
7. **Deleting a reminder:** Details "Delete" + `ConfirmDeleteDialog` → `ReminderDetailsViewModel.delete()` → `DeleteReminder(keepHistory=true)` → `SchedulingReminderRepository.deleteReminder()` → `RoomReminderRepository.deleteReminder()` (transaction: `deleteById` cascades alerts/legal/checklist; `completion_records.reminderId` becomes `NULL` with snapshots preserved) → `dismisser.dismiss(id)` → `syncQuietly()` → emits `DELETED` → `navController.popBackStack()` + snackbar.
8. **Delivering a notification:** `AlarmManager` fires `AlarmReceiver.onReceive()` → `goAsync()` → `applicationScope.launch` → `AlertDelivery.deliver()` → checks Room + settings → `ReminderNotificationPoster.notify()` (checks permission, ensures channels, builds localized title/greeting/body + privacy visibility/publicVersion, posts with tag `reminder-{id}:{offset}`) → `synchronizer.sync()`. Tapping notification opens `MainActivity` → `pendingReminderId` → `LaunchedEffect` → `navController.navigate("reminder/$id")`. **Note D-01 (no `launchSingleTop`).**
9. **Reboot / time / timezone / update recovery:** `SystemEventReceiver.onReceive()` → `goAsync()` → `applicationScope.launch`: for `TIMEZONE_CHANGED` / `TIME_SET` calls `reminderRepository.refreshDueTimes()` (recomputes `dueAt` for active reminders + `syncQuietly()`); for `BOOT_COMPLETED` / `MY_PACKAGE_REPLACED` / `SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED` calls `scheduleSynchronizer.sync()`. Also `NotifyMeApplication.onCreate()` calls `refreshDueTimes()`.
10. **Changing language:** `SettingsScreen` radio row → `SettingsViewModel.setLanguage()` → `AppLanguageManager.apply()` → `AppCompatDelegate.setApplicationLocales()` → system/AppCompat persists choice & recreates `MainActivity` → `NotificationChannels.ensure()` refreshes localized channel names; Compose UI and future notifications use new locale.
11. **Changing privacy settings:** `SettingsScreen` switch "Hide reminder details on the lock screen" → `SettingsViewModel.setHideDetailsOnLockScreen()` → `DataStoreSettingsRepository.setHideDetailsOnLockScreen()` → persisted in `user_settings`. Next time `AlertDelivery` runs, it reads latest `settingsRepository.settings.first()` and passes `hideDetailsOnLockScreen` to `ReminderNotificationPoster.notify()`. (Already-posted notifications keep their previous visibility.)

---

## 7. Implementation Status Matrix

Allowed statuses: `COMPLETE`, `IMPLEMENTED BUT UNVERIFIED`, `PARTIAL`, `BROKEN`, `MISSING`, `NOT APPLICABLE`.

| Feature | Implementation status | Files involved | Database integration | Notification integration | Test status | Findings |
|---|---|---|---|---|---|---|
| Create reminder | IMPLEMENTED BUT UNVERIFIED | `ReminderForm*`, `SchedulingReminderRepository` | COMPLETE | IMPLEMENTED BUT UNVERIFIED | JVM PASS (36 tests); Device NOT RUN | Works in JVM tests; device save/alarm unverified |
| Edit reminder | PARTIAL | `ReminderForm*`, `SchedulingReminderRepository` | COMPLETE | IMPLEMENTED BUT UNVERIFIED | JVM PASS; Device NOT RUN | D-02 (`zonePolicy` stale on type change), D-04 (disabled alerts dropped) |
| View reminder details | IMPLEMENTED BUT UNVERIFIED | `ReminderDetails*` | COMPLETE | NOT APPLICABLE | JVM PASS (3 tests); Device NOT RUN | D-01 on notification-tap navigation |
| Delete reminder | PARTIAL | `ReminderDetails*`, `ManageReminder.kt`, `RoomReminderRepository` | COMPLETE | IMPLEMENTED BUT UNVERIFIED | JVM PASS; Device NOT RUN | No UI option to also erase history (`keepHistory=false`) |
| Complete reminder (single & recurring) | PARTIAL | `CompleteReminder.kt`, `Home*`, `ReminderDetails*`, `RecurrenceCalculator.kt` | COMPLETE | IMPLEMENTED BUT UNVERIFIED | JVM PASS; Device NOT RUN | No note input UI; recurring checklist `isDone` not reset (R-16) |
| Reopen reminder | IMPLEMENTED BUT UNVERIFIED | `ReopenReminder.kt`, `ReminderDetails*` | COMPLETE | IMPLEMENTED BUT UNVERIFIED | JVM PASS (2 tests); Device NOT RUN | Keeps prior completion history |
| Archive & restore | IMPLEMENTED BUT UNVERIFIED | `ManageReminder.kt`, `Home*`, `ReminderDetails*` | COMPLETE | IMPLEMENTED BUT UNVERIFIED | JVM PASS; Device NOT RUN | Archive has no confirm dialog; `dueAt` not refreshed on restore (R-07) |
| Reminder list & filters (Home) | IMPLEMENTED BUT UNVERIFIED | `Home*`, `ReminderCard.kt`, `ReminderStatus.kt` | COMPLETE | NOT APPLICABLE | JVM PASS (26 tests); UI NOT RUN | Completed filter shows history rows, not completed reminders |
| Categories (Bills/Subs/Events/Duties/Appts/Legal) | IMPLEMENTED BUT UNVERIFIED | `ReminderEnums.kt`, `ReminderForm*`, `ReminderLabels.kt` | COMPLETE | IMPLEMENTED BUT UNVERIFIED | JVM PASS; Device NOT RUN | All categories & legal/bill sub-kinds wired; D-05 comma thousands pitfall |
| Multiple advance alerts & offsets | IMPLEMENTED BUT UNVERIFIED | `AlertPlanner.kt`, `ReminderFormScreen.kt`, `AdvanceAlertDao.kt` | COMPLETE | IMPLEMENTED BUT UNVERIFIED | JVM PASS (24+ tests); Device NOT RUN | Unique `(reminderId, offsetMinutes)` enforced |
| Exact / inexact alarm scheduling & recovery | IMPLEMENTED BUT UNVERIFIED | `AndroidAlarmGateway.kt`, `ScheduleSynchronizer.kt`, `SystemEventReceiver.kt` | COMPLETE | IMPLEMENTED BUT UNVERIFIED | JVM PASS; Device NOT RUN | Never verified on real device/OEM battery managers |
| Notification delivery & channels | IMPLEMENTED BUT UNVERIFIED | `AlarmReceiver.kt`, `AlertDelivery.kt`, `ReminderNotificationPoster.kt`, `NotificationChannels.kt` | COMPLETE | IMPLEMENTED BUT UNVERIFIED | JVM PASS; Device NOT RUN | `NotificationChannelsTest` & `AndroidAlarmGatewayTest` never run |
| Notification permissions & Health Check | IMPLEMENTED BUT UNVERIFIED | `NotifyMeApp.kt`, `ReminderHealthSection.kt`, `NotificationCapabilities.kt` | NOT APPLICABLE | IMPLEMENTED BUT UNVERIFIED | No tests | Rationale shown once on save with alerts; Health Check refreshes on resume |
| Snooze | MISSING | `snoozedUntil` field/check only | PARTIAL (column exists) | MISSING | Domain status test only | No UI, no ViewModel/repo action, no notification action |
| Calendar tab | MISSING | `NotifyMeApp.kt`, `PlaceholderScreen.kt` | NOT APPLICABLE | NOT APPLICABLE | None | Renders placeholder screen |
| History tab | MISSING | `NotifyMeApp.kt`, `PlaceholderScreen.kt` | COMPLETE (via Home/Details) | NOT APPLICABLE | None | Bottom-bar tab is placeholder; history reachable via Home > Completed |
| Completion notes UI | MISSING | `CompletionRecordEntity.note` | COMPLETE | NOT APPLICABLE | None | Always written as `null` from UI |
| In-app reminder sound picker | MISSING | None (`NotificationChannels` uses OS default) | MISSING | MISSING | None | Users must customize per channel in Android OS settings |
| Checklist quick-toggle on Details | MISSING | `ReminderDetailsScreen.kt` | COMPLETE | NOT APPLICABLE | None | Editable only inside Edit form |
| Local profile & message tones | IMPLEMENTED BUT UNVERIFIED | `ProfileScreen.kt`, `Settings*`, `UserSettings.kt`, `NotificationContent.kt` | COMPLETE (DataStore) | IMPLEMENTED BUT UNVERIFIED | JVM PASS (3 tests); Device NOT RUN | All 5 tones incl. `OFF` implemented |
| Lock-screen privacy | IMPLEMENTED BUT UNVERIFIED | `Settings*`, `ReminderNotificationPoster.kt` | COMPLETE (DataStore) | IMPLEMENTED BUT UNVERIFIED | No device test | Default ON (`VISIBILITY_PRIVATE` + generic public version) |
| EN / AM localization & switching | IMPLEMENTED BUT UNVERIFIED | `AppLanguageManager.kt`, `values*/strings.xml`, `locales_config.xml` | NOT APPLICABLE | IMPLEMENTED BUT UNVERIFIED | XML parity PASS; Device NOT RUN | 239/239 strings & 11/11 plurals match; Amharic is DRAFT |
| About Developer page | PARTIAL | `AboutDeveloperScreen.kt`, `developer_info.xml` | NOT APPLICABLE | NOT APPLICABLE | None | Still contains `[YOUR ...]` placeholders |
| Room migration 1 → 2 | IMPLEMENTED BUT UNVERIFIED | `NotifyMeDatabase.kt`, `MigrationSqlTest.kt` | IMPLEMENTED BUT UNVERIFIED | NOT APPLICABLE | NOT RUN | `1.json` missing; synthetic SQL test only |
| Release signing & shrinking | MISSING | `app/build.gradle.kts` | NOT APPLICABLE | NOT APPLICABLE | NOT APPLICABLE | `isMinifyEnabled = false`, no signing config/keystore |

---

## 8. Confirmed Defects

| ID | Severity | File & Function / Class | What Is Wrong | Evidence | Affected Features | Recommended Correction | Impact Category |
|---|---|---|---|---|---|---|---|
| **D-01** | Medium | `ui/NotifyMeApp.kt` — `LaunchedEffect(openReminderRequest)` (lines ~129–134) | Calls `navController.navigate(reminderDetailsRoute(openReminderRequest))` without `launchSingleTop = true`. | Read directly in `NotifyMeApp.kt`; repeated notification taps or tapping a notification for the currently open reminder push duplicate details entries onto the back stack. | Notification tap navigation, Back stack | Pass `{ launchSingleTop = true }` (or pop existing matching route) when navigating from notification tap. | Incorrect UI / navigation behavior |
| **D-02** | Medium | `ui/form/ReminderFormLogic.kt` — `buildReminder()` (lines ~199–200) | Preserves `original?.zonePolicy` and `original?.zoneId` even if the user changes `ReminderType` during editing (e.g., `BILL` [`FLOATING`] → `LEGAL` [`FIXED`], or vice versa). | `zoneId = original?.zoneId ?: deviceZone` and `zonePolicy = original?.zonePolicy ?: defaultZonePolicy(form.type)` ignore `form.type` when `original != null`. | Editing reminders, time-zone behavior for Legal/Appointments | Re-evaluate `zonePolicy` (and `zoneId` if switching `FLOATING → FIXED`) when `original.type != form.type` (or expose explicit zone-policy choice). | Incorrect reminders after timezone travel |
| **D-03** | Low | `ui/form/ReminderFormLogic.kt` — `dueIsInPast()`; `ReminderFormScreen.kt` (line ~264) | Always resolves due time with `ZonePolicy.FLOATING` and `ZoneId.systemDefault()`, ignoring `FIXED` zone / `original.zoneId`. | `DueTimeResolver.resolve(dueLocal, !timeEnabled, ZonePolicy.FLOATING, zone, zone)`. | Form "already passed" warning | Pass effective zone/policy from `original` (or `defaultZonePolicy(form.type)`) into `dueIsInPast()`. | Misleading UI warning |
| **D-04** | Low | `ui/form/ReminderFormLogic.kt` — `toFormState()` & `buildReminder()` | `toFormState()` filters `.filter { it.enabled }` and `buildReminder()` recreates all alerts with `enabled = true`. Any disabled alert row stored in Room is silently deleted on edit/save. | `ReminderFormLogic.kt` lines ~206 & ~245 vs `RoomReminderRepository.syncAlerts()` which deletes offsets absent from `wanted`. | Editing reminders with disabled alerts | Preserve disabled alert rows across edits (or add an enable/disable toggle per alert). | Silent data loss of disabled alert configs |
| **D-05** | Low | `ui/form/ReminderFormLogic.kt` — `parseAmountToMinor()` | `AMOUNT_REGEX = ^\d{1,12}([.,]\d+)?$` rejects `"1,250.50"` and silently treats `"1,25"` as `1.25` (decimal comma) while rejecting `"1,000"` for 2-decimal currencies. | Verified regex and `.replace(',', '.')` in `ReminderFormLogic.kt`. | Bills / Subscriptions amount input | Clarify/enforce locale-safe decimal parsing or show explicit helper text (`1250.50` without thousands commas). | User input friction / potential wrong amount |
| **D-06** | Medium | `ui/NotifyMeApp.kt` — `TopLevelDestination.CALENDAR`, `HISTORY` | Both bottom-bar tabs route to `PlaceholderScreen` instead of real screens. | `NotifyMeApp.kt` lines ~91–92 & ~237–246; `Calendar`/`HistoryScreen` have 0 matches in `src/main/java`. | Main navigation, Calendar, History | Implement History screen (reusing existing `observeHistory()`) and Calendar screen, or hide unfinished tabs before release. | Incomplete core navigation |
| **D-07** | Low | `res/values/developer_info.xml` | Contains literal `[YOUR NAME]`, `[YOUR BIOGRAPHY]`, `[YOUR SERVICES]`, `[YOUR PHONE]`, `[YOUR EMAIL]`, `[YOUR WEBSITE]` placeholders. | File read directly (lines 6–11). Intentional per project decision #9, but blocks public release. | About Developer screen | Owner to populate real developer details before release. | Release readiness |
| **D-08** | Low | `PROJECT_CONTEXT.md` | Top status & "Planned stages" sections contradict actual project state (wrapper JAR missing, Stages 7–9 never compiled, duplicate stage numbers 6–10). | Verified against actual files (`gradle-wrapper.jar` exists) and fresh Gradle test run. | Project tracking / handoff accuracy | Update `PROJECT_CONTEXT.md` after this audit. | Documentation drift |
| **D-09** | Low | Build environment / `gradlew.bat` | `lintDebug` fails offline (`com.android.tools.lint:lint-gradle:31.12.2` not cached). Android Studio's bundled JBR is OpenJDK `25.0.4.1`, which crashes Gradle `8.14.3` (`What went wrong: 25.0.4.1`). | Observed directly in `run_command` output this session. | CI / local Gradle & lint verification | Configure Gradle/Android Studio to use JDK 17/21 (`C:\Users\elson\.jdks\jbr-21.0.13.1`); run `lintDebug` once with network access. | Verification blocker |
| **D-10** | Low | `ui/NotifyMeApp.kt:86-87`, `ui/home/HomeViewModel.kt:62` | 3 Kotlin compiler warnings: KT-73255 `@StringRes` annotation target on enum constructor params, and `flatMapLatest` missing `@OptIn(ExperimentalCoroutinesApi::class)`. | Actual `compileDebugKotlin` output from this session. | Code cleanliness / future Kotlin compatibility | Add `@param:StringRes` and `@OptIn(ExperimentalCoroutinesApi::class)`. | Future compiler error/warning |
| **D-11** | Low | `domain/usecase/CompleteReminder.kt`, `ui/details/ReminderDetailsScreen.kt` | Several repository/entity features have zero UI wiring (see Section 12): Snooze, completion note input, reminder sound picker, history deletion, `keepHistory=false` delete option, Details checklist toggle. | Grep + full source inspection confirm zero UI callers. | Feature completeness | Prioritize which of these belong in v1.0 vs post-v1.0. | Missing functionality |
| **D-12** | Low | `app/schemas/.../1.json` & `MigrationSqlTest.kt` | Schema `1.json` is absent; `MigrationSqlTest` validates only the raw `ALTER TABLE` SQL on a synthetic 3-column table, not Room's full 1→2 entity/index schema verification. | Directory listing of `app/schemas/`; read `MigrationSqlTest.kt`. | Database upgrade confidence | Commit baseline schemas going forward; test real v1→v2 upgrade on device/emulator if v1 installs exist. | Database migration verification gap |

---

## 9. Potential Risks (NOT Confirmed Bugs)

- **R-01 — Unencrypted SQLite database:** Legal fields (`caseReference`, `courtName`, `clientName`, `notes`) are stored in plain SQLite inside private app storage (`allowBackup="false"`, no network). Safe from other apps on non-rooted devices, but readable on rooted devices or unlocked access without app lock/encryption.
- **R-02 — Sensitive user-typed titles:** Even when legal fields are hidden on Home cards and notifications, a sensitive string typed into the reminder `title` itself is visible on Home, in the unlocked notification shade, and on the lock screen if `hideDetailsOnLockScreen` is toggled off.
- **R-03 — 400-alarm cap:** `ScheduleSynchronizer.MAX_ALARMS = 400` prevents hitting Android's 500-alarm limit. Alerts beyond 400 are deferred until earlier alarms fire and trigger `sync()`.
- **R-04 — Silent drop of >12h late alarms:** `AlertDelivery.MAX_LATE = 12h` avoids noisy replay, but if a device is off/deep-dozing >12h past a critical court/bill alert, no missed-alert banner is shown (the reminder simply appears Overdue on Home).
- **R-05 — Unverified `AlarmManager` & notification delivery on real OEM ROMs:** Especially aggressive battery managers (HiOS/MIUI/EMUI/Samsung). `AndroidAlarmGatewayTest` and `NotificationChannelsTest` have never been executed.
- **R-06 — Unverified `BOOT_COMPLETED` / `TIMEZONE_CHANGED` / `TIME_SET` / `MY_PACKAGE_REPLACED` broadcasts** with `exported="false"` on real devices across Android API 26–36.
- **R-07 — Stale `dueAt` for archived floating-zone reminders:** `refreshDueTimes()` updates only active reminders; `unarchive()` calls `syncQuietly()` without `refreshDueTimes()`. UI & `AlertPlanner` use live `DueTimeResolver`, so no visible/alarm bug occurs today, only a stale cached DB column until next restart/timezone event.
- **R-08 — Silent swallowing of scheduling exceptions:** `SchedulingReminderRepository.syncQuietly()` and `NotifyMeApplication.onCreate()` catch `Exception` without surfacing any diagnostic indicator or health warning in Settings that the last sync failed.
- **R-09 — No VCS (`.git`), no release signing config, no R8/ProGuard rules.** Any future refactor risks unrecoverable edits without git.
- **R-10 — Amharic translations are DRAFT** (not native-speaker reviewed) and date display is Gregorian-only (no Ethiopian calendar option).
- **R-11 — No unsaved-changes discard warning** when pressing Back/Cancel on `ReminderFormScreen`.
- **R-12 — Unused DAO/repository methods** (`observeActiveByType`, `observeOverdue`, `observeDueBetween`, `observeUpcoming`, `observeHistoryByType`, `deleteHistoryRecord`, `AdvanceAlertDao.observeForReminder`) add unused API surface.
- **R-13 — Shared `completing` guard in `HomeViewModel`** gates both `completeReminder()` and `restoreReminder()` (harmless mutex, slightly misleading name).
- **R-14 — All 5 instrumented test classes (22 tests) are unexecuted** on any device/emulator.
- **R-15 — Zero Compose UI / Navigation / E2E tests** exist.
- **R-16 — `checklist` items' `isDone` state is NOT reset** when a repeating reminder advances to its next occurrence in `RoomReminderRepository.recordCompletion()`.
- **R-17 — `HomeCounts.completed` counts history rows, not distinct completed reminders.** Repeating reminders increment Completed on every cycle; reopened reminders still contribute past rows; deleted reminders with kept history remain in the count. (Documented design, but potentially confusing UX.)
- **R-18 — `ReminderHealthSection` checks only `IMPORTANCE_NONE`** for channels, not muted sound/vibration or disabled Do-Not-Disturb bypass.
- **R-19 — Pre-existing APK artifacts in `app/build/outputs/apk/`** (`app-debug.apk`, `app-debug-androidTest.apk`, `app-release-unsigned.apk`, timestamps 2026-12-26 15:59–16:15) existed before this audit began and were left untouched.

---

## 10. Build and Test Execution Results

### Environment Observed
- **JDK:** Android Studio bundled JBR (`C:\Program Files\Android\Android Studio\jbr`) is **OpenJDK 25.0.4.1** (incompatible with Gradle 8.14.3). Separate **JDK 21** exists at `C:\Users\elson\.jdks\jbr-21.0.13.1` and works.
- **Android SDK:** `D:\AndroidStudioProjects` (via `local.properties`); `adb.exe` exists.
- **Devices/emulators:** **None attached** (`adb devices -l` returned empty list).
- **Python:** Not on `PATH` (`tools/static_checks.py` could not be invoked directly; EN/AM XML parity & unused-string checks were performed equivalently via PowerShell).
- **APK generation:** **NOT executed** (honoring the strict rule *"DO NOT generate an APK as part of this investigation"* — `assembleDebug`/`assembleRelease` were intentionally skipped).

### Commands Executed During This Audit
1. `JAVA_HOME=C:\Users\elson\.jdks\jbr-21.0.13.1 .\gradlew.bat --offline testDebugUnitTest --rerun-tasks --console=plain` → **`BUILD SUCCESSFUL` in 26s** (`24 actionable tasks: 24 executed`, 3 Kotlin compiler warnings listed in D-10).
   - Verified XML results across **21 suites: 174 tests, 0 failures, 0 errors, 0 skipped**.
2. `JAVA_HOME=C:\Users\elson\.jdks\jbr-21.0.13.1 .\gradlew.bat --offline lintDebug --console=plain` → **`BUILD FAILED`** (`:app:lintAnalyzeDebug`: `com.android.tools.lint:lint-gradle:31.12.2` not cached offline).
3. `JAVA_HOME=C:\Program Files\Android\Android Studio\jbr .\gradlew.bat --offline testDebugUnitTest` → **`BUILD FAILED`** (`25.0.4.1` unsupported by Gradle 8.14.3).
4. PowerShell XML audit of `values/strings.xml`, `values-am/strings.xml`, `values/developer_info.xml`, `AndroidManifest.xml`, and `app/schemas/.../2.json` → **PASS** (239/239 EN/AM strings, 11/11 EN/AM plurals, 0 format arg mismatches, 0 unused EN strings).

### Categorized Test Status
1. **Tests successfully executed (174 JVM unit tests, 21 suites, 0 failures):**
   - `ConvertersTest` (4), `DueTimeResolverTest` (3), `ReminderStatusTest` (10), `ReminderValidationTest` (9), `ReminderFormLogicTest` (27), `ReminderFormViewModelTest` (9), `AlertDeliveryTest` (9), `AlertPlannerTest` (14), `DeliveryAndDateEdgeCaseTest` (14), `NotificationContentTest` (3), `RecurrenceCalculatorTest` (10), `ScheduleReconciliationTest` (10), `ScheduleSynchronizerTest` (10), `SchedulingReminderRepositoryTest` (8), `FormattingTest` (2), `HomeStateTest` (7), `HomeViewModelTest` (9), `ReminderDetailsViewModelTest` (3), `CompleteReminderTest` (5), `ManageReminderTest` (6), `ReopenReminderTest` (2).
2. **Tests executed and failed:** None (only `lintDebug` failed offline due to uncached dependency).
3. **Tests written but NEVER executed (22 instrumented tests, 5 suites; no `androidTest-results/` exists):**
   - `MigrationSqlTest` (2), `RoomArchiveDeleteTest` (4), `RoomReminderRepositoryTest` (11), `AndroidAlarmGatewayTest` (4), `NotificationChannelsTest` (1).
4. **Tests that do not exist:**
   - Full Room `MigrationTestHelper` 1→2 test (no `1.json`).
   - `SettingsViewModel` / `DataStoreSettingsRepository` / `AppLanguageManager` unit or instrumented tests.
   - `ReminderNotificationPoster` / `AlarmReceiver` / `SystemEventReceiver` Robolectric or instrumented tests.
   - Compose UI tests, Navigation tests, and end-to-end integration tests.
   - `ReminderFormScreen` / `HomeScreen` / `ReminderDetailsScreen` / `SettingsScreen` UI tests.
5. **Manual device tests still required:**
   - Real alarm firing (advance + due-time, exact & inexact fallback).
   - Reboot recovery (`BOOT_COMPLETED` after unlock), app update (`MY_PACKAGE_REPLACED`), `TIME_SET`, `TIMEZONE_CHANGED`, exact-alarm permission toggle.
   - OEM battery-saver behavior & notification channel blocking warning.
   - Lock-screen privacy ON (`VISIBILITY_PRIVATE`) vs OFF (`VISIBILITY_PUBLIC`).
   - Notification tone `OFF` vs Friendly/Calm/Professional/Lightly Playful with & without display name.
   - Language switch EN ↔ አማርኛ (UI, recreated activity, refreshed channel names, fired notifications).
   - Notification tap opening details (cold start & `singleTop` warm start & repeated taps).
   - Archive/restore/delete while a notification is currently shown (verify dismissal).
   - Upgrade from an existing v1 database on a real device (if applicable).

---

## 11. Data Safety & Privacy Findings

- **Permissions:** Minimal and justified (`POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`, `SCHEDULE_EXACT_ALARM`). No `INTERNET`, no contacts, no storage, no location, no foreground service.
- **Network access:** Zero network libraries, zero URLs (except XML namespaces), zero telemetry/analytics.
- **Backup:** `android:allowBackup="false"` explicitly prevents cloud/ADB backups of sensitive legal data.
- **Hardcoded secrets:** None found across Kotlin, XML, Gradle, and properties files (no API keys, tokens, passwords, keystores, or signing configs).
- **Logging:** Zero `Log.*` or `println()` calls in `app/src/main/java`. Validation error messages omit user content.
- **Sensitive data exposure:** Legal sub-fields stay in `legal_details`, omitted from Home cards, registry (`SharedPrefsScheduleRegistry` stores only `id:offset`), and notifications. Lock-screen hiding defaults to `true`.
- **Accidental deletion risk:** Hard delete requires confirmation dialog and keeps completion history by default (`SET NULL` FK with snapshots). Archive is reversible (no confirm dialog).
- **Database safety:** Destructive migration fallback is disabled; `MIGRATION_1_2` adds a nullable column without rewriting rows. **Plain unencrypted SQLite** remains a risk for rooted/physical compromise (R-01).

---

## 12. Missing Functionality (derived from code & requirements)

1. **Calendar screen** (`calendar` bottom-bar tab is a placeholder).
2. **History screen** (`history` bottom-bar tab is a placeholder; history is currently only under Home > Completed and per-reminder Details).
3. **Snooze workflow** (DB column + status classifier exist; no UI, action, or rescheduling logic).
4. **Completion notes input** (`CompletionRecordEntity.note` exists; UI always passes `null`).
5. **In-app reminder sound selection** (only OS channel defaults exist).
6. **Checklist quick-toggle on Details screen** (currently requires opening Edit).
7. **History management UI** (`deleteHistoryRecord` and `keepHistory = false` option exist in repo/use-case only).
8. **Real developer details** in `res/values/developer_info.xml`.
9. **Native-speaker Amharic review** (and optional Ethiopian calendar display if desired).
10. **Release signing config, ProGuard/R8 shrinking, and Git version control.**

---

## 13. Prioritized Repair Roadmap

*(No new features invented; ordered strictly by dependencies and risk.)*

1. **Critical Repairs & Foundations**
   - Initialize Git (`.git`) and commit the current baseline before making any edits (no dependency; protects all later work).
   - Fix JDK mismatch for Gradle/Android Studio (point Gradle JDK to JDK 21) and run `lintDebug` once online to capture any real lint issues (unlocks reliable automated checks).
2. **Integration Repairs (small, targeted fixes)**
   - Fix **D-01**: add `launchSingleTop = true` for notification-tap navigation in `NotifyMeApp.kt`.
   - Fix **D-02**: recompute `zonePolicy` (and `zoneId` if moving `FLOATING → FIXED`) when `ReminderType` changes during editing in `ReminderFormLogic.kt`.
   - Fix **D-03**: pass effective zone/policy into `dueIsInPast()`.
   - Fix **D-04**: preserve disabled (`enabled = false`) advance alerts across edits in `ReminderFormLogic.kt`.
   - Fix **D-05**: improve decimal/thousands-separator validation or guidance in `parseAmountToMinor()` / money field helper.
   - Fix **D-10**: clean up the 3 Kotlin compiler warnings (`@param:StringRes`, `@OptIn(ExperimentalCoroutinesApi::class)`).
   - Consider **R-07** (`refreshDueTimes()` on `unarchive()`) and **R-16** (optionally reset checklist items when a repeating reminder advances).
   - Update **D-08** (`PROJECT_CONTEXT.md`) to remove contradictory stage status notes.
3. **Missing Functionality (scope decision needed before coding)**
   - **History tab** (low effort: reuse existing `observeHistory()` and `CompletedCard`, add optional delete-history-entry UI). Depends on nothing else.
   - **Calendar tab** (medium effort: group active reminders by `dueLocal.toLocalDate()`, reuse `observeActive()`).
   - **Snooze action** (medium effort: add `snooze(id, until)` to repo + `ScheduleSynchronizer` alarm + UI/notification action). Depends on verifying current alarm delivery on device first.
   - **Completion note input** in `ConfirmCompleteDialog` & **checklist quick-toggle** on `ReminderDetailsScreen` (small effort).
4. **Testing & Verification**
   - Run all 5 existing instrumented suites (`connectedDebugAndroidTest`, 22 tests) on an emulator or spare test device (do **not** run on a phone holding personal reminder data).
   - Execute the full manual device checklist from Section 10 (alarms, reboot, timezone, permissions, privacy, tones, EN/AM, tap navigation, archive/delete dismissal).
   - Add missing automated tests: `SettingsViewModel` / `DataStoreSettingsRepository`, `NotificationPoster` / `AlarmReceiver` (Robolectric or instrumented), and basic Compose UI/navigation tests.
   - Run online `lintDebug` and `lintRelease` and address any reported errors.
5. **Final Release Preparation**
   - Replace placeholders in `res/values/developer_info.xml` (D-07).
   - Native-speaker review of `values-am/strings.xml`.
   - Create release keystore (outside repo), configure `signingConfig`, enable R8 (`isMinifyEnabled = true`) with proper ProGuard/Room rules, and verify release APK/AAB manually.
6. **Optional Future Enhancements**
   - Encrypted local database (SQLCipher) / biometric app lock if threat model requires protection against rooted/unlocked access.
   - Local encrypted backup/export (revisiting `allowBackup="false"`).
   - Ethiopian calendar display toggle.
   - In-app reminder sound picker (requires channel/UX design since Android 8+ locks sound per channel after creation).
   - Unsaved-changes confirmation dialog in `ReminderFormScreen` (R-11).

---

## 14. Final Project Completion Assessment

- **Architecture & Code Quality:** **Strong (~85–90%)** — clean separation of concerns, single source of truth, single scheduler, defensive concurrency & write-ahead tracking, privacy-by-default design, clean EN/AM resource parity.
- **Feature Completeness (vs. full target spec):** **~70–75%** — core reminder lifecycle, categories, legal privacy, multiple alerts, recurrence, notifications, health check, tones, profile, and EN/AM are built; **Calendar tab, History tab, Snooze UI, Completion Notes UI, custom sound picker, and real developer info** remain unfinished.
- **Verification & Release Readiness:** **~40–50%** — 174/174 JVM unit tests pass, but **0/22 instrumented tests executed, 0 real-device alarm/reboot verifications, lint unrun (offline), no git repo, no signing config, no R8, draft Amharic, placeholder developer info**.
- **Bottom line:** Notify Me is **not broken** and does **not** need a rewrite. It needs targeted integration fixes (D-01 through D-05, D-10), device/instrumented verification of scheduling and Room, completion of the two placeholder bottom-bar tabs (and a scope call on Snooze/notes/sound), Amharic review, developer info, and release signing.

---

## 15. Files or Areas That Could Not Be Inspected or Executed

- **Runtime / Device behavior:** No Android device or emulator was attached (`adb devices -l` was empty), so **no** instrumented test (`connectedDebugAndroidTest`), UI rendering, real `AlarmManager` firing, `BOOT_COMPLETED`/timezone receiver delivery, or lock-screen notification appearance could be inspected at runtime.
- **Gradle Lint:** `lintDebug` could not complete offline due to missing cached `com.android.tools.lint:lint-gradle:31.12.2`.
- **`tools/static_checks.py`:** `python` is not installed on `PATH`; equivalent EN/AM parity, format-arg, unused-string, and manifest checks were run via PowerShell instead.
- **APK generation:** Intentionally not run (`assembleDebug`/`assembleRelease` skipped per strict rules).
- **Schema v1 baseline (`1.json`):** File does not exist in `app/schemas/`.
- **Git history:** `.git` does not exist, so prior stage-by-stage diffs cannot be independently reconstructed beyond `PROJECT_CONTEXT.md`.
- **Test files read only by count/signature (not line-by-line):** `ReminderFormLogicTest.kt` (27), `ReminderFormViewModelTest.kt` (9), `AlertPlannerTest.kt` (14), `AlertDeliveryTest.kt` (9), `RecurrenceCalculatorTest.kt` (10), `ScheduleSynchronizerTest.kt` (10), `HomeStateTest.kt` (7), plus lines 121–221 of `Fakes.kt` and lines 121–466 of `2.json` (parsed programmatically via `ConvertFrom-Json` instead).
- **Binary/IDE files:** `gradle-wrapper.jar`, `.idea/caches/deviceStreaming.xml`, and pre-existing `.apk`/`.dm` artifacts were not disassembled.
- **Shell tool note:** `mcp_ide-tools_studio_run_shell_command` timed out twice after 3m0s, so read-only shell checks and Gradle commands were executed via PowerShell (`run_command`).
