# PROJECT_CONTEXT.md — Notify Me

## Status
- Current stage: **Release preparation (after Stage 11) - debug APK built and verified; wrapper JAR generated; launcher icon added; `assembleDebug` and `testDebugUnitTest` pass (174 tests, 0 failures); `assembleRelease` passes except the offline-uncached lint task. No device/emulator test was run.** Schema still VERSION 2. See "Release preparation" at the end of this file.
- Why: the Stage 10 environment had a JDK only: no Gradle, no Android SDK, no Kotlin compiler, no network. Details and the exact list of what was and was not checked are in "Stage 10 actual state" below. Do not read "no defect found" as "it builds".
- Schema: still **VERSION 2**, no schema change, no new migration, no new dependency, permission, receiver or string.
- Gradle wrapper: `gradlew` / `gradlew.bat` are present but `gradle/wrapper/gradle-wrapper.jar` is **still missing** (binary; cannot be created offline and must not be faked). See "Gradle wrapper" in the Stage 10 section for the exact steps.
- Versions pinned (unchanged, conservative): AGP 8.12.2, Gradle 8.14.3, Kotlin 2.2.20, KSP 2.2.20-2.0.3, Compose BOM 2025.09.00, Room 2.7.2. compileSdk/targetSdk 36, minSdk 26, JVM 17.
- First thing to do on your machine: open in Android Studio, create the wrapper (Stage 10 section), then `./gradlew assembleDebug testDebugUnitTest`, then `./gradlew connectedDebugAndroidTest`, then the MANUAL CHECKLISTS (Stage 7 and Stage 9 sections).
- Stages 4-6 were reported by the project owner as built and working; Stages 7, 8, 9 (and this audit) have never been compiled.

## Confirmed decisions
1. App name: Notify Me
2. applicationId/package: `com.notifyme.app` (unless an existing project with another ID is supplied)
3. minSdk 26; explain before changing
4. Legal workflow = a reminder type inside the same app; its fields are sensitive; notification previews generic by default
5. English + Amharic across UI and notifications. Amharic is DRAFT, not native-speaker reviewed
6. Offline-first. Room for reminders/history, DataStore for profile/preferences. No account/server needed
7. Kotlin, Compose, MVVM, Repository, testable domain logic. Scheduling/notification code stays outside the UI layer
8. Message tones: Friendly, Calm, Professional, Lightly Playful, Off. Display name used only if personalization is on
9. Developer page placeholders: [YOUR NAME], [YOUR BIOGRAPHY], [YOUR SERVICES], [YOUR PHONE], [YOUR EMAIL], [YOUR WEBSITE]. Never invent values
10. Multiple advance alerts per reminder; store alert OFFSETS (recompute when due date changes); keep completion history for recurring reminders
- Architecture rule: Room is the source of truth; scheduled alarms are rebuildable derived state.

## Stage 2 actual state
- Versions pinned (conservative, coherent set; NOT the newest): AGP 8.12.2, Gradle 8.14.3, Kotlin 2.2.20, Compose BOM 2025.09.00, activity-compose 1.11.0, navigation-compose 2.9.3, core-ktx 1.17.0. compileSdk/targetSdk 36, minSdk 26, JVM 17.
- Newer releases exist (Android docs list Kotlin 2.3.21 and Compose BOM 2026.08.00). Not adopted because AGP/compileSdk compatibility could not be verified here. Upgrade later via Android Studio's AGP Upgrade Assistant, as its own small task.
- Stage 2 dependencies: core-ktx, activity-compose, navigation-compose, Compose UI, Material3, material-icons-core.
- Navigation: bottom bar (Home, Calendar, History, Settings) + extended FAB "Add reminder" -> labeled placeholder screen with back arrow. All destinations are placeholders.
- Language resources: `values/` (English) and `values-am/` (Amharic draft); `locales_config.xml` registers en/am. (In-app picker added in Stage 3.)
- `allowBackup="false"` set deliberately (future sensitive data); revisit with the backup/export feature.
- App name stays "Notify Me" in both languages.
- Not done on purpose: Room, forms, alarms, notifications, receivers, recurrence, legal fields, tests, launcher icon (system default icon is used).

## Stage 3 actual state
- Added deps (versions: appcompat 1.7.1, datastore-preferences 1.1.7, lifecycle viewmodel-compose + runtime-compose 2.9.3): needed for in-app language switching, DataStore, ViewModel in Compose, lifecycle-aware state collection. No other changes to Gradle/tool versions.
- Preferences DataStore (`user_settings`): display_name, personalized_messages (default true), hide_details_on_lock_screen (default TRUE), message_tone (default FRIENDLY). Read errors (IOException) fall back to defaults; write errors show a "could not save" snackbar. Nothing is logged.
- Language: **AppCompat per-app locales** is the single source of truth (System default / English / አማርኛ). Persisted by the system on Android 13+ and by AppCompat's `AppLocalesMetadataHolderService` (manifest) on older versions; NOT duplicated in DataStore. Changing it recreates the activity. Trade-off accepted: `MainActivity` is now an `AppCompatActivity` and `Theme.NotifyMe` now derives from `Theme.AppCompat.DayNight.NoActionBar`. Compose code is unaffected.
- DI: `NotifyMeApplication` + `AppContainer` (manual). One `SettingsViewModel` (activity-scoped) shared by Settings, Profile, About Developer.
- Screens: Settings (profile card, language, personalized-messages switch, tone, lock-screen privacy switch, About app text, About developer button), Profile (edit name, live "Hello, X!" / "ሰላም፣ X!" preview, save + snackbar), About Developer (placeholders).
- Tone and "hide details" are SAVED ONLY; they have no effect until the notification stage. "Personalized messages" controls only whether the name is used (tone remains selectable either way).
- Display name: trimmed, max 40 chars, may be empty. Local-only; not authentication; no network permission.
- Developer placeholders live in ONE file to edit: `app/src/main/res/values/developer_info.xml` (not translatable).
- Amharic strings are DRAFTS needing native review, especially: tone_lightly_playful (ቀለል ያለ ተጫዋች), tone_calm (ረጋ ያለ), language_system (የስልኩ ነባሪ ቋንቋ), settings_hide_details_title/desc, about_app_body, profile_name_supporting, dev_label_bio (አጭር የሕይወት ታሪክ).
- Known limitations: no unit/UI tests yet (no test deps added); language switching and DataStore persistence are unverified on a device; Settings tab is not highlighted while on Profile/About screens (bottom bar is hidden there by design); developer phone/email/website are plain text, not tappable.

## Stage 4 actual state (database schema VERSION 1)
- Added deps: Room 2.7.2 (runtime, ktx, compiler via KSP 2.2.20-2.0.3), JUnit 4.13.2 (tests). Schema export on (`room.schemaLocation` = `app/schemas`). No other tool versions changed.
- Tables: `reminders`, `advance_alerts`, `legal_details`, `checklist_items`, `completion_records`. DB file `notifyme.db`, opened lazily via `AppContainer.reminderRepository`. No UI changes, no sample data, no new strings, no permissions.
- Reminder types: BILL (kind: ELECTRICITY/WATER/INTERNET/RENT/OTHER), SUBSCRIPTION, PERSONAL_EVENT, COMMUNITY_MEETING, DUTY, APPOINTMENT, LEGAL (kind: HEARING/CLIENT_APPOINTMENT/FILING_DEADLINE/PREPARATION_TASK).
- Recurrence is EMBEDDED in `reminders` (unit DAY/WEEK/MONTH/YEAR or null = none, interval >= 1, optional end date). Quarterly = MONTH x 3, annual = YEAR x 1. Decision: embedded rather than a separate entity (strictly 0..1, no joins). Revisit only if occurrences must be pre-generated.
- Amount: minor units (Long) + ISO 4217 code; no floating point money.
- Time-zone strategy: wall-clock `dueLocal` + `zoneId` + `zonePolicy` (FLOATING = device zone, FIXED = stored zone) are authoritative. `dueAt` (UTC epoch ms) is derived and cached for queries; it MUST be recomputed on device time-zone/clock change (recovery stage). All-day: `dueLocal` = date at 00:00, `dueAt` = last millisecond of that local day. DST gap/overlap follow java.time defaults. See `DueTimeResolver`.
- Alerts: `advance_alerts.offsetMinutes` = minutes BEFORE due (0 = at due, 1440 = 1 day, 10080 = 7 days) + `enabled`; unique per (reminderId, offset); FK CASCADE. save() diffs by offset so alert row ids stay stable. Alert times for all-day reminders are decided in the scheduling stage. No alarms are scheduled.
- Legal: `legal_details` (case reference, court, client name, notes, legal kind), 0..1 per reminder, FK CASCADE; kept separate so it can be excluded from previews/exports. Checklist: `checklist_items` (sortOrder), CASCADE.
- History: `completion_records` = one row per completed occurrence, with a SNAPSHOT (title, type, amount) and `reminderId` FK **SET NULL**. Normal removal = soft ARCHIVE (row kept). Hard delete requires an explicit `keepHistory` flag: true keeps detached history, false erases it too. Recording completion marks a non-repeating reminder completed; for repeating ones only history is written (advancing to the next occurrence is the recurrence stage).
- save(): validates (blank title, bill/legal consistency, currency, recurrence, negative/duplicate offsets), one transaction for reminder + alerts + legal + checklist; completion/archive state and createdAt are preserved from storage on update. Validation messages never include user content.
- Converters: enums stored by name with safe fallbacks for unknown values (no crash after a downgrade); LocalDateTime/LocalDate as ISO-8601 text; instants as epoch millis Longs.
- Migrations: none yet (v1). `Migrations.ALL` is empty; destructive migration is NEVER enabled. Any schema change must bump the version, add a Migration, and commit the new schema JSON.
- Privacy: database is plain SQLite, NOT encrypted (private app storage only; `allowBackup=false`). No logging of any reminder data.
- Queries: active (not archived, not completed), by type, overdue (past deadline, not snoozed), due-between [from,to), upcoming, archived, by id, one-shot getAllActive (for later scheduling/recovery), history (all / per reminder / by type). Flows re-emit on data change, not as the clock advances.
- Tests written (JVM, unverified): `DueTimeResolverTest`, `ReminderValidationTest`, `ConvertersTest`.
- Known limitations: nothing compiled or run; no DAO/migration instrumented tests yet (Room DAOs, relations, FK cascade and SET NULL behaviour are untested); snooze is stored and honoured only by the overdue query (status logic comes later); no UI uses the repository yet; recurrence next-occurrence calculation not implemented.

## Stage 5 actual state (no schema change; Room/DAO/repository code untouched)
- Reused as-is: `ReminderRepository.observeActive()`, `observeHistory()`, `observe(id)`, `observeHistoryForReminder(id)`, `get(id)`, `recordCompletion(...)`; `SettingsRepository.settings`; `DueTimeResolver`; domain models.
- Home (`ui/home`): "Notify Me" title, greeting from the local profile name (only when personalization is ON; otherwise "Welcome"), 4 summary cards (Overdue / Due today / Upcoming / Completed) that also act as filter shortcuts, filter chips (All, Upcoming, Today, Overdue, Completed), reminder cards, empty / loading / error(+retry) states. The existing extended "Add reminder" FAB stays; the empty state adds an Add button. Settings and About Developer stay reachable via the existing Settings tab.
- Status is COMPUTED, never stored (`ReminderStatusClassifier`): COMPLETED > SNOOZED (future snooze) > OVERDUE (deadline passed) > DUE_TODAY > UPCOMING, in the CURRENT device zone via `DueTimeResolver`. A timed reminder earlier today that has passed is OVERDUE, not "today". Snoozed counts under Upcoming. Each status = icon + text label + Material theme color (never color alone).
- Data flow: `HomeViewModel` combines Room flows (active + history) + settings + filter + a 60-second clock tick -> pure `buildHomeState()`. Errors -> error state with retry (`retry()` resubscribes). ViewModels created from `AppContainer` factories (same pattern as Settings); `AppContainer.completeReminder` added.
- "All" = every PENDING reminder (not completed/archived). "Completed" shows completion-HISTORY entries (repository has no "all completed reminders" query; no repository change was made). Count on the Completed card = number of history entries.
- Privacy: Home cards show title, type, kind (e.g. "Legal · Court hearing"), due time, recurrence, alert count, checklist progress. They NEVER show case reference, client or court name. Those appear only on the in-app details screen. Note: the user-typed title itself is shown and can be sensitive. The lock-screen preference is still saved-only (notification stage).
- Details (`ui/details`, route `reminder/{id}`): simple read-only screen (all fields, alerts, checklist, legal details, completion history, Mark as completed). No editing yet.
- Completing: confirmation dialog -> `CompleteReminder` use case -> existing `recordCompletion` (history row + completed flag for non-repeating). Repeating reminders are NOT completable in this stage (button hidden, explanatory note) to avoid duplicate history and stuck-overdue items; resolved in the recurrence stage. Double taps are ignored while running; already-completed returns "Already completed". Nothing is deleted.
- "Add reminder" still opens the labeled placeholder screen. No reminder can be created from the UI yet, so a fresh install correctly shows the empty state; no sample data was added.
- Localization: all new text in values/ and values-am/ (draft Amharic, NOT native-reviewed; least certain: status_due_today, status_snoozed, filter_overdue/upcoming, type_subscription, type_duty, legal_filing_deadline, recurrence/alert plurals, action_mark_done, dialog texts, details_* labels).
- Dependency added: `kotlinx-coroutines-test` 1.10.2 (test only, needed for ViewModel tests). No other Gradle/tool changes.
- Tests (JVM, unverified): `ReminderStatusTest`, `HomeStateTest`, `HomeViewModelTest`, `CompleteReminderTest`, `FormattingTest` + fakes in `testutil/Fakes.kt`; Stage 4 tests untouched.
- Known limitations: nothing compiled or run; tests use in-memory fakes, so real Room behaviour (relations, FK cascade/SET NULL, completion rule) is still untested and needs instrumented tests; date text uses the Gregorian calendar (Ethiopian calendar is a later candidate); no Settings-tab highlight on sub-screens; archived reminders have no list yet.

## Stage 6 actual state (database schema still VERSION 1: NO schema change, no migration)
- Form (`ui/form`): one screen for create and edit. Routes: `add_reminder` (now the real form) and `reminder/{id}/edit`. Fields: category chips (the 7 existing ReminderType values; "Duty" relabelled "Duty or other task" as the closest existing "other"), bill kind (bills), legal kind (court hearing / client appointment / filing deadline / preparation task), title (required, max 120), description, due date (required, Material date picker), optional specific time (Material time picker; off = all-day), priority, location, amount + currency (bills and subscriptions), legal fields (court/office, case or client reference, client name, private notes), advance-alert chips, repeat options, checklist editor, Save / Cancel.
- Category mapping: Bills=BILL, Subscriptions=SUBSCRIPTION, Meetings/personal events=PERSONAL_EVENT/COMMUNITY_MEETING, Court dates=LEGAL+HEARING, Client appointments=LEGAL+CLIENT_APPOINTMENT (APPOINTMENT type also available), Other=DUTY. No new categories/entities.
- Dates/time: wall-clock date+time are stored exactly as entered; NO time-zone conversion. The date picker's UTC-midnight millis are converted with UTC-based helpers (no off-by-one day). New reminders store the device zone; LEGAL/APPOINTMENT default to ZonePolicy.FIXED, others FLOATING. When editing, the original zone, policy and snooze are preserved. Past dates are allowed (overdue bills/court dates) with a non-blocking notice.
- Advance alerts: chips for At due time, 1 day, 3 days, 7 days (minutes before due: 0, 1440, 4320, 10080), multi-select. Alert offsets already on a reminder that are not presets are shown and kept. Unchecked = removed. The form says alerts are saved now and work in a later update. NOTHING is scheduled.
- Recurrence: None, Weekly, Monthly, Quarterly (MONTH x 3), Yearly, and Custom (every N days/weeks/months/years, N 1-999), plus an optional end date. Existing rules map back to the same choice, so none are discarded. The form says automatic repeating starts later; no recurrence behavior was added.
- Amount: typed as plain decimal ("125.50"; "," accepted as decimal mark), stored in minor units using the currency's decimals; invalid/ambiguous input rejected. Default currency ETB (editable assumption for an Ethiopia-based user).
- Validation (pure `validateForm`): required title/date, title length, amount/currency, custom interval, recurrence end >= due date. Errors appear after the first Save attempt and stay live while fixing.
- Saving: `ReminderFormViewModel` uses the existing `repository.save()` (ids, createdAt, completion state and history preserved by it). Duplicate submissions are blocked by an atomic isSaving guard that stays on after success. Failure keeps the user's input and shows "Could not save" with retry. Cancel/back writes nothing. Success returns to the previous screen with a snackbar; Home/Details update reactively through Room flows.
- Details screen now has Edit, Mark as completed (existing rules) and Reopen. Reopen is the ONLY repository change: `ReminderRepository.reopen()` + `ReminderDao.markReopened()` (additive query, no schema change). Reopen clears the completed flag and keeps all history; completing again adds a new history entry. Use case `ReopenReminder`.
- Still true: repeating reminders cannot be marked completed yet (button hidden with a note) until the recurrence stage; now reachable because repeating reminders can be created. Nothing is deleted anywhere.
- Privacy: legal details are saved locally, shown only on the in-app details screen, and never on Home cards. The form says so.
- New deps (test only): androidx.test core 1.6.1, ext-junit 1.2.1, runner 1.6.2; `testInstrumentationRunner` set.
- Tests (all unverified): JVM: `ReminderFormLogicTest`, `ReminderFormViewModelTest`, `ReopenReminderTest` (+ Stage 4/5 tests; fake repository now implements save/reopen). Instrumented: `androidTest/.../RoomReminderRepositoryTest` (real in-memory Room: round trip, edit keeps id/createdAt/history/completed state, alert row ids stable, reopen, invalid save).
- Amharic: all new text is a DRAFT, not native-reviewed. Least certain: form_past_notice, form_alerts_help, form_legal_privacy_note, form_recurrence_note, recurrence_quarterly (በየሦስት ወሩ), form_custom_every, form_court, form_case_reference, error_* messages, type_duty (ተግባር ወይም ሌላ).
- Known limitations: nothing compiled or run; no custom-offset entry (presets + existing offsets only); no discard-changes confirmation on Cancel; no delete/archive UI; changing the category on edit keeps the original zone policy; amount/legal fields are cleared when switching to a category that does not use them; Gregorian calendar only; legal reminders created before this stage do not exist, so nothing needed migrating.

## Stage 7 actual state

### Database: schema VERSION 2 (one additive column, real migration)
- `reminders.recurrenceAnchorDay INTEGER` (nullable): intended day of month for MONTH/YEAR rules. Needed because the model keeps ONE row holding the current occurrence and advancing it would otherwise lose "the 31st" (Jan 31 -> Feb 28 -> Mar 31). Migration 1->2 is `ALTER TABLE reminders ADD COLUMN recurrenceAnchorDay INTEGER` (`Migrations.MIGRATION_1_2`); existing rows keep all values and get NULL; destructive fallback is NOT enabled. Rows with NULL use the current due day (documented: the day then cannot "spring back").
- Not tested here: a full Room 1->2 upgrade (needs the exported 1.json). Manual check: install Stage 6 build, create reminders, install Stage 7 over it, confirm everything is still there.

### Recurrence semantics (the existing model was ambiguous; decisions made and documented)
- One row = the CURRENT occurrence (Stage 4 design). Completing a repeating reminder now writes a history entry for that occurrence and moves the row to the next occurrence; it stays active. When the next occurrence would fall after the end date, the reminder is marked completed (series finished).
- Next occurrence = first occurrence strictly after BOTH the current due and the completion time (late completion skips missed occurrences instead of creating stale overdue chains; this is an assumption, easy to change in `RecurrenceCalculator.nextAfter`).
- Computed in wall-clock time (time of day stays 09:00 across DST); MONTH/YEAR clamp to short months (Feb 28/29), YEAR keeps Feb 29 -> Feb 28 in common years -> Feb 29 in leap years. Quarterly = MONTH x 3.
- Stage 5/6 rule "repeating reminders cannot be completed" is REMOVED (use case, UI message and details note).

### Scheduling architecture (Room = source of truth; alarms are derived, rebuildable state)
- `domain/scheduling`: `AlertPlanner` (pure: alert times), `ScheduleSynchronizer` (idempotent reconcile: plan from Room -> cancel obsolete -> (re)schedule all; mutex; one failure never blocks others; max 400 alarms, later ones are scheduled as earlier ones fire), `AlertDelivery` (re-validates against Room when an alarm fires), `RecurrenceCalculator`, `AlarmModePolicy`, `NotificationContent` (title kinds, greeting tone), ports (`AlarmGateway`, `ScheduleRegistry`, `NotificationDismisser`, `ReminderAlertNotifier`).
- `data/repository/SchedulingReminderRepository`: decorator around the Room repository. EVERY create/edit/complete/reopen/archive/unarchive/delete/refresh persists FIRST, then syncs alarms (and dismisses shown notifications on complete/archive/delete). A sync failure never fails or corrupts the save; the next reconcile repairs it. No screen or ViewModel contains scheduling code. `AppContainer.reminderRepository` is this decorator; scheduling itself reads from the plain Room repository (no recursion).
- Alarm identity: PendingIntent identified by data URI `notifyme://alert/{reminderId}/{offsetMinutes}` => re-scheduling REPLACES (no duplicates), cancelling is exact. `SharedPrefsScheduleRegistry` stores only keys ("id:offset") to cancel obsolete alarms; losing it is harmless.
- Alert time = due wall-clock time minus offset, resolved in the effective zone (FLOATING = device zone, FIXED = stored zone). "N days before" keeps the same wall-clock time across DST. All-day reminders alert at 09:00 on the due date (constant `AlertPlanner.ALL_DAY_ALERT_TIME`; decided here, was open since Stage 4). Past/equal triggers are skipped: overdue reminders produce NO alarms; nothing is replayed. Completed/archived/unsaved/disabled alerts never schedule. Snooze is stored but ignored (no snooze UI yet).
- Triggers: after every change; on every process start (`NotifyMeApplication.onCreate` -> `refreshDueTimes()` + sync); BOOT_COMPLETED; MY_PACKAGE_REPLACED; TIME_SET; TIMEZONE_CHANGED (cached `dueAt` re-derived first); SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED; after each fired alarm (schedules the next).
- When an alarm fires (`AlarmReceiver`, goAsync + coroutine): ignored if the reminder is missing/completed/archived, the alert was removed or disabled, the schedule changed (trigger differs by >60 s, e.g. edited just before), or it is >12 h late; otherwise the notification is shown. No notification permission => nothing shown, no crash.
- Default for NEW reminders: alert "at due time" is pre-selected (untick for none). Existing reminders are unchanged.

### Notifications
- Channels: `advance_alerts` (IMPORTANCE_DEFAULT) and `due_alerts` (IMPORTANCE_HIGH), vibration on, default system sound; names refreshed on app start/language change. Users control sound/vibration/importance in Android's settings; volume, Do Not Disturb and channel blocking always apply.
- Content: title by reminder type/legal kind and soon-vs-now (20 localized titles, e.g. "Court date reminder", "Bill due soon", "Subscription renewal approaching"); body "{title} — due in 3 days / due now"; greeting with the saved name ONLY when personalization is on and a name exists, shaped by the saved tone (greeting only; tone is not applied elsewhere). Tap opens the reminder's details (deep link via singleTop MainActivity; handled once, not again after rotation).
- Privacy: case reference, client and court are NEVER used. With "hide details on the lock screen" ON (default) the lock screen shows only "Notify Me — You have a reminder" (public version, VISIBILITY_PRIVATE); OFF = full text on the lock screen. The reminder TITLE appears in the unlocked notification shade and can itself be sensitive.

### Permissions and Android limits (targetSdk 36, minSdk 26)
- Declared: POST_NOTIFICATIONS, RECEIVE_BOOT_COMPLETED, SCHEDULE_EXACT_ALARM. No foreground service, no network.
- Notification permission (Android 13+): after saving a reminder with alerts, once, a rationale dialog explains why, then the system prompt. Either choice sets `notificationPromptShown` (DataStore) so the user is never asked twice. If denied, the app works; Settings > "Reminder notifications" shows the live state with a link to system notification settings. Below Android 13 no prompt (notifications can still be blocked in system settings; same status row).
- Exact alarms: used only for alerts < 1 day before the deadline (incl. at due time) AND only if `canScheduleExactAlarms()`; day-or-more alerts always use inexact `setAndAllowWhileIdle`. If exact access is missing/revoked (Android 14 denies it by default to new installs), everything falls back to inexact (may arrive a few minutes late); Settings shows this with a button to the system screen; the app reschedules when the permission state changes. Play policy: USE_EXACT_ALARM was deliberately NOT used (reserved for alarm-clock/calendar apps).
- NOT possible: delivery while the phone is off; after reboot alarms return only once the user has unlocked the phone (BOOT_COMPLETED); alerts that came due while the phone was off or the app force-stopped are NOT replayed (documented decision); a force-stopped app gets no alarms or boot events until opened again; some manufacturers' battery managers delay or block alarms (Settings text points users to battery settings); Doze can delay inexact alarms.

### Tests (all unverified: nothing was run)
- JVM (`testDebugUnitTest`): RecurrenceCalculatorTest (31st/short months/leap years/quarterly/yearly Feb 29/late completion/end date), AlertPlannerTest (multi-alert times, past skipped, overdue none, completed/archived/disabled/duplicates, all-day 09:00, zones, DST wall-clock + spring-forward gap, unique keys, exact-vs-inexact policy incl. permission denied), ScheduleSynchronizerTest (idempotent, no duplicates, edit/complete/reopen/delete, failure isolation, alarm cap, lost registry), AlertDeliveryTest (delivered; missing/completed/removed/stale-after-edit/too-late ignored; notifications disabled), SchedulingReminderRepositoryTest (persist-then-schedule, edit, complete incl. repeating, reopen, archive/delete, failed save, scheduling failure keeps data), NotificationContentTest; updated Stage 5/6 tests. Fakes mirror the real repository; real Room behaviour is covered only by the instrumented tests.
- Instrumented (`connectedDebugAndroidTest`, emulator/device): AndroidAlarmGatewayTest (real AlarmManager/PendingIntent: one alarm per alert, exact cancel), NotificationChannelsTest, MigrationSqlTest (migration SQL on a real SQLite DB with an existing row), RoomReminderRepositoryTest (+ repeating completion keeps the 31st, series end, time-zone refresh).
- NOT covered by any automated test: an alarm actually firing and a notification appearing; BOOT_COMPLETED / TIMEZONE_CHANGED receivers; permission dialogs; lock-screen privacy appearance; full Room 1->2 upgrade; OEM battery behaviour.

### MANUAL CHECKLIST (required before trusting notifications)
1. Create a reminder due in ~3 minutes with alerts "at due time" (and a 1-hour/1-day one): confirm the permission rationale appears once, then the system prompt; allow; confirm the notification arrives at the due time, tap opens its details.
2. Create another, immediately edit its date; confirm the old time does NOT notify and the new one does. Complete one before its time: no notification.
3. Reopen a completed reminder with a future due date: alert returns.
4. `adb shell dumpsys alarm | grep -i notifyme` to see scheduled alarms; reboot (`adb reboot`), unlock, check again.
5. Change the device time zone / clock; check alarms and Home "Due today" update.
6. Turn off notifications in system settings: Settings shows the warning; nothing crashes. Revoke exact alarms: same-day alerts still arrive (possibly late) and Settings explains.
7. Lock the phone: with the privacy switch ON the lock screen shows only the generic text; OFF shows the title.
8. Switch to አማርኛ: titles/body/channel names localized.
9. Force-stop the app: confirm no alerts until it is opened again (expected).

### Known limitations / untested
- Nothing compiled or run; Amharic notification text is a DRAFT (no native review). Least certain: all `notif_title_*`, `notif_due_*`, greetings, `health_*`, `rationale_*`.
- Missed alerts are never replayed (see above); no catch-up notification.
- No daily WorkManager safety-net: reconcile runs at app start, after each change and on system events, so a never-opened app with a lost alarm (e.g. aggressive OEM cleanup) is not repaired until the next start/boot.
- No snooze, no "mark done" button on the notification, no per-reminder channels; tone affects only the greeting.
- With >400 future alerts only the earliest 400 are scheduled; the rest are added as earlier ones fire or on any later sync.
- Completing a repeating reminder skips missed occurrences by design (assumption above).

## Stage 8 actual state (audit + fixes; schema VERSION 2 unchanged)

### Audit result per area (read from source; nothing was executed)
- Scheduling identity/duplicates (PendingIntent data URI `notifyme://alert/{id}/{offset}`, unique per reminder+offset): no defect found.
- Edit / complete / reopen / delete / archive all persist first, then reconcile (SchedulingReminderRepository): no defect found.
- Stale or invalid alarms when firing (AlertDelivery re-validates against Room): no defect found, except the failure path below.
- Recurrence (31st, Feb 29, quarterly, end date, late completion) and anchor-day persistence (form -> Room -> completion): no defect found; tests added for more edge cases. Rules were NOT changed.
- Receivers/manifest (BOOT_COMPLETED, MY_PACKAGE_REPLACED, TIME_SET, TIMEZONE_CHANGED, exact-alarm state change): present and correct; no change.
- Notification permission flow (rationale once, then system prompt, never repeated) and exact-alarm fallback: no defect found.

### Confirmed defects fixed (each from reading the code; none reproduced on a device)
1. Registry bookkeeping lost track of alarms (`ScheduleSynchronizer`): after a failed cancel, or a failed re-schedule of an alarm that already existed, the key was dropped from the registry, so a later reconcile could never cancel it. Also the registry was only written at the end, so a crash mid-sync could leave alarms untracked. Fix: write-ahead (registry saved with old+planned keys before alarms change) and keys whose cancel/schedule failed stay tracked until a later reconcile succeeds.
2. Cancel relied only on the SharedPreferences registry. Fix: new optional `loadInactiveKeys` (Room query `AdvanceAlertDao.getInactiveAlertKeys()` = alerts of completed/archived reminders) is also cancelled on every reconcile. A planned alert is never cancelled by it. Additive query, no schema change.
3. `AlertDelivery.deliver` skipped the follow-up reconcile if the notifier/DB threw. Fix: exceptions become `DeliveryOutcome.FAILED` and the reconcile still runs. The receiver already swallowed exceptions.
4. Registry write used `apply()` (asynchronous, can be lost if the process dies). Fix: `commit()`; the reconciler now runs on `Dispatchers.Default`, not the caller's (possibly main) thread.
5. Settings said "Notifications are on" even when the user had switched off one of the two notification channels in Android settings (Android then silently drops those alerts). Fix: `NotificationCapabilities.anyChannelBlocked()` + a warning row and a link to system settings (`health_channel_blocked`, EN + draft AM). The app does NOT change or re-enable channels.

### Changed files
- `domain/scheduling/ScheduleSynchronizer.kt`, `domain/scheduling/AlertDelivery.kt`
- `data/local/db/dao/AdvanceAlertDao.kt` (+`StoredAlertKey`), `NotifyMeApplication.kt` (wiring)
- `platform/scheduling/SharedPrefsScheduleRegistry.kt`, `platform/notification/NotificationCapabilities.kt`, `ui/settings/ReminderHealthSection.kt`
- `res/values/strings.xml`, `res/values-am/strings.xml` (+1 string each; Amharic is a DRAFT)
- Tests: `testutil/Fakes.kt` (fake cancel/notify failures, registry save log), NEW `scheduling/ScheduleReconciliationTest.kt`, NEW `scheduling/DeliveryAndDateEdgeCaseTest.kt`, `androidTest/.../RoomReminderRepositoryTest.kt` (+1 test)

### Tests (all UNRUN)
- JVM (`testDebugUnitTest`, fixed clocks): failed-cancel retention, failed-reschedule retention, write-ahead, Room-derived cancel with lost registry, reboot rebuild, completed/past not recreated, time-zone move, notifier failure still reconciles, midnight, DST fall-back, FIXED vs FLOATING zones, clock forward/back, same-time alerts, Feb 29 yearly, end date, late completion, next-occurrence alerts.
- Device (`connectedDebugAndroidTest`): inactive-alert-key query on real Room. Existing Stage 7 device tests unchanged.
- Still NOT covered by any automated test: an alarm actually firing; BOOT/TIME/TIMEZONE receivers on a real device; permission dialogs; lock-screen privacy; Room 1->2 upgrade; OEM battery behaviour.

### Android limits (unchanged, stated plainly)
- No notification can be delivered while the phone is powered off. After reboot, alarms are restored only once the user unlocks the phone. A force-stopped app receives no alarms or system events until opened again. Alerts that came due while off/stopped are not replayed (Stage 7 decision kept).
- When the user REVOKES exact-alarm access Android removes the app's exact alarms; this app cannot react until its process next starts (app open, or a later system event), and no safety-net worker exists. Not verified on a device.
- There is no broadcast for notification-permission changes; the app checks when Settings is shown and when an alert fires.
- Manufacturer battery managers can still delay or block alarms.

### Known limitations / not done
- Nothing compiled or run. Possible compile issues in new code are unknown (e.g. Room POJO mapping of `StoredAlertKey`, KSP).
- No WorkManager daily safety net (deliberately not added: new dependency/background work).
- `ReminderDao.kt` has one `[` in a KDoc comment (pre-existing, harmless).


### Stage 8 follow-up (stage8-fixed)
- Defect fixed: in `ScheduleSynchronizer`, a newly planned alarm whose `schedule()` threw was only kept in the registry if it was already registered. If the OS had accepted the alarm before the call failed (partial success), it could never be cancelled later. Now ANY failed key stays tracked until a later reconcile cancels it. Regression test: `ScheduleReconciliationTest.aNewAlarmThatPartiallySucceedsIsStillCleanedUpWhenTheReminderBecomesInactive` (+ `FakeAlarmGateway.partialFailFor`); `oneFailingAlarmDoesNotBlockTheOthers` updated to the new expectation. UNRUN.
- Gradle wrapper: `gradlew` and `gradlew.bat` added (simple launchers). `gradle/wrapper/gradle-wrapper.jar` is **NOT included**: it is a binary that could not be produced offline. Generate it once with `gradle wrapper --gradle-version 8.14.3` or by opening the project in Android Studio. The scripts print this instruction if the jar is missing.

## Stage 9 actual state (schema VERSION 2 unchanged)

### Audit: already connected before Stage 9 (verified by reading the code, not changed)
- Home list reads Room through `HomeViewModel` -> `ReminderRepository` (Flow); loading / empty / error+retry states; filters All/Upcoming/Today/Overdue/Completed; cards show title, category, due date/time, status chip; urgency colours unchanged.
- Create/edit form (`ReminderFormViewModel`) saves via `repository.save()`, loads existing reminders for editing, validates, blocks duplicate submits, supports all categories, multiple advance alerts and recurrence.
- Details screen, complete (with recurrence advance + history) and reopen were wired in Stages 5-7.
- Every repository change already goes through `SchedulingReminderRepository` (persist, then reconcile alarms, dismiss shown notifications). Stage 9 reuses it; there is NO second scheduler.

### Added in Stage 9
- **Archived section**: new `ReminderFilter.ARCHIVED` chip on Home; `buildHomeState(..., archived)` (default empty, so older calls still compile); `HomeViewModel` observes `repository.observeArchived()`; archived reminders are NOT counted as pending and have no urgency colour (`ArchivedCard`, with Restore).
- **Actions**: `ArchiveReminder`, `RestoreReminder`, `DeleteReminder` use cases (`domain/usecase/ManageReminder.kt`) on top of the scheduling repository, so alarms are reconciled for free. Details screen: Archive (no dialog; reversible), Restore, Delete with a confirmation dialog (`ConfirmDeleteDialog`). Home: Restore on archived cards. One action at a time per screen (busy guard); after a delete the details screen navigates back.
- Delete decision: completion history is KEPT (detached, `keepHistory = true`); the dialog says so. Change `DeleteReminder(keepHistory)` in `AppContainer` if you want history erased too.
- Archiving a reminder turns its alerts off; restoring re-plans them from Room (past alerts are not replayed).
- New messages/strings (EN + draft AM, keys match): filter_archived, home_empty_archived, status_archived, action_archive/restore/delete, dialog_delete_title/body, message_archived/restored/deleted. Amharic is a DRAFT, not native-reviewed.

### Changed files
- NEW `domain/usecase/ManageReminder.kt`
- `domain/model/ReminderStatus.kt`, `ui/common/ReminderLabels.kt`, `ui/common/ReminderActionMessage.kt`, `ui/home/{HomeState,HomeViewModel,HomeScreen,ReminderCard}.kt`, `ui/details/{ReminderDetailsViewModel,ReminderDetailsScreen}.kt`, `ui/components/ConfirmCompleteDialog.kt`, `ui/NotifyMeApp.kt`, `NotifyMeApplication.kt`, `res/values/strings.xml`, `res/values-am/strings.xml`
- Tests: NEW `usecase/ManageReminderTest.kt`, NEW `ui/ReminderDetailsViewModelTest.kt`; extended `ui/HomeStateTest.kt`, `ui/HomeViewModelTest.kt`; `testutil/Fakes.kt` (`observeArchived` now reflects archived reminders). Stage 8 regression tests untouched.

### Tests (all UNRUN)
- JVM: create schedules all alerts; edit replaces schedule; complete cancels + reopen restores; archive cancels + restore rebuilds; delete cancels, dismisses, leaves other reminders and keeps history; invalid targets rejected; archived list/filter; restore via Home; details archive/restore/delete messages.
- No Compose UI tests, no device tests were added for Stage 9. Form validation and duplicate-submit tests already existed (`ReminderFormLogicTest`, `ReminderFormViewModelTest`).

### Stage 9 manual checklist (device/emulator, NOT yet done)
1. Create a reminder with 2 alerts; open Home: card shows title, category, due time, status.
2. Archive it from Details: it leaves All, appears under Archived; `adb shell dumpsys alarm | grep -i notifyme` shows no alarms for it. Restore: alarms return.
3. Delete from Details: confirmation appears; after confirming, Home no longer lists it, alarms are gone, completed history remains under Completed.
4. Repeat archive/delete while a notification is showing: it is dismissed.
5. Switch language to Amharic: new strings display; reboot test from the Stage 7 list still applies.

### Known limitations
- Nothing compiled or run (see Status). The `combine` with destructured `Pair` in `HomeViewModel` and Compose changes are the likeliest places for a compile error.
- Archive has no confirmation (reversible); there is no bulk archive/delete and no "undo" snackbar.
- Archived reminders can be opened (details) but not edited until restored.
- Calendar and History tabs are still placeholders (not part of Stage 9).

## Stage 10 actual state (audit; schema VERSION 2 unchanged)

### What the environment allowed (honest scope)
- Available: JDK 21, Python 3, unzip/zip. NOT available: Gradle, Android SDK, Kotlin compiler, emulator/device, network.
- Executed: `python3 tools/static_checks.py` (new, see below) -> reported no problems. That script is mechanical (resource keys, `R.string` references, project imports, XML well-formedness). It is NOT a compiler.
- NOT executed (could not be): `./gradlew assembleDebug`, `./gradlew testDebugUnitTest`, `./gradlew connectedDebugAndroidTest`, lint, any device or emulator run. Every test in the project, including the ones listed below, is therefore "written, not run".

### What was inspected
- Read line by line: `app/build.gradle.kts`, root/settings Gradle files, `libs.versions.toml`, wrapper properties and scripts, `AndroidManifest.xml`, `PROJECT_CONTEXT.md`; `HomeViewModel`, `HomeState`, `HomeScreen`, `ReminderCard`, `ReminderLabels`, `StatusChip`, `ReminderDetailsViewModel`, `ReminderDetailsScreen`, `ReminderFormViewModel`, `NotifyMeApp` (navigation), `ConfirmCompleteDialog`, `ReminderActionMessage`, `SettingsViewModel`, `ReminderHealthSection`, `MainActivity`, `NotifyMeApplication`/`AppContainer`; the whole `data/` layer (entities, DAOs, mappers, `RoomReminderRepository`, `SchedulingReminderRepository`, settings repository, database + migration); the whole `domain/` layer (models, use cases, `AlertPlanner`, `ScheduleSynchronizer`, `AlertDelivery`, `AlarmModePolicy`, `RecurrenceCalculator`, `NotificationContent`, `DueTimeResolver`, ports); `platform/` (alarm gateway, receivers, registry, intents, channels, capabilities, notification poster); tests `ManageReminderTest`, `ReminderDetailsViewModelTest`, `HomeViewModelTest`, `HomeStateTest`, `ScheduleReconciliationTest`, `DeliveryAndDateEdgeCaseTest`, `SchedulingReminderRepositoryTest`, `AlertDeliveryTest`, `ScheduleSynchronizerTest`, `testutil/Fakes.kt`, `MigrationSqlTest`, `RoomReminderRepositoryTest` (header/setup), `AndroidAlarmGatewayTest`, `NotificationChannelsTest`.
- Checked only mechanically / by signature (not read line by line): `ReminderFormScreen`, `ReminderFormLogic`, `SettingsScreen`, `ProfileScreen`, `AboutDeveloperScreen`, `Theme`, `AppLanguageManager`, `Formatting` (first part read), and tests `AlertPlannerTest`, `NotificationContentTest`, `RecurrenceCalculatorTest`, `ReminderFormLogicTest`, `ReminderFormViewModelTest`, `ConvertersTest`, `DueTimeResolverTest`, `ReminderStatusTest`, `ReminderValidationTest`, `FormattingTest`, `CompleteReminderTest`, `ReopenReminderTest`. (These belong to stages the owner reported as working, or to pure logic untouched by Stage 9.)

### Result: no confirmed compile error or integration defect found
Specific suspicions from the Stage 9 report, each examined in the source:
- `HomeViewModel` `combine(a, combine(b, c) { h, ar -> h to ar }, ...) { active, (history, archived), ... -> }`: valid Kotlin (destructuring a `Pair` lambda parameter; five-flow `combine` overload exists). `flatMapLatest` only gives an opt-in WARNING. No change.
- Compose screens: every `@OptIn(ExperimentalMaterial3Api/ExperimentalLayoutApi)` usage is present where date/time pickers, `TopAppBar`, `FlowRow` are used; every icon comes from `material-icons-core` (Add, ArrowBack, CheckCircle, Close, DateRange, Done, Home, Info, Notifications, Refresh, Settings, Star, Warning); `HorizontalDivider` and `LifecycleResumeEffect` are expected in the pinned library versions (from library knowledge; not resolved offline); composable parameter lists match their call sites in `NotifyMeApp` (Home, Details, Settings, Profile, About, Form).
- Navigation: routes `home`, `add_reminder`, `reminder/{reminderId}`, `reminder/{reminderId}/edit`, `settings`, `profile`, `about_developer`, `calendar`, `history`; Long nav-args declared; details -> edit -> back and delete -> pop-back flows are consistent; notification tap uses the same details route.
- Room: DAO queries, `ReminderWithDetails` relations, `StoredAlertKey` POJO (column aliases match its constructor), entity columns incl. `recurrenceAnchorDay`, migration 1->2 SQL and `version = 2`, FK actions (CASCADE for alerts/legal/checklist, SET NULL for completion history) agree with `RoomReminderRepository` and the mappers. `FakeReminderRepository` implements every member of `ReminderRepository`.
- One model, one scheduler: a search of the whole source tree finds `AlarmManager` only in `AndroidAlarmGateway` (+ read-only capability checks). No WorkManager/JobScheduler. All screens use `AppContainer.reminderRepository` = `SchedulingReminderRepository` over `RoomReminderRepository`.
- Resources: 238 English and 238 Amharic string keys, identical sets; plural sets identical; format-argument lists identical; every `R.string.*` / `R.plurals.*` used in Kotlin exists; no unescaped apostrophes or stray `%`; manifest and all XML well-formed; `ic_stat_notify` drawable exists.
- Imports: every `import com.notifyme.app.*` (except the generated `R`) resolves to a declaration in the project; package names match directories.
- Gradle: versions are a coherent set (AGP 8.12.2 needs Gradle >= 8.13 -> 8.14.3; Compose compiler plugin version = Kotlin version; KSP version prefix = Kotlin version; BOM supplies Compose versions; `FAIL_ON_PROJECT_REPOS` with no project repositories declared). Not resolved or downloaded here, so artifact availability is unverified.

### Notification-reliability audit (read from source; nothing fired on a device)
| Requirement | Where it is enforced | JVM test (fakes, not run) |
|---|---|---|
| Create schedules every configured alert | `SchedulingReminderRepository.save` -> `ScheduleSynchronizer.sync` | `SchedulingReminderRepositoryTest.creatingPersists...`, `ManageReminderTest.creatingSchedules...` |
| Edit replaces outdated alerts | same `sync` (cancel obsolete keys, re-schedule same `AlertKey` URI = replace) | `...editingReschedules...`, `ScheduleSynchronizerTest.editing...` |
| Complete cancels pending alerts (+ dismisses shown) | `recordCompletion` -> dismiss + sync | `...completingCancels...` |
| Repeating reminder advances and re-plans | `RoomReminderRepository.recordCompletion` + sync | `...completingARepeating...` |
| Reopen restores applicable alerts | `reopen` -> sync | `...reopeningSchedules...`, `ManageReminderTest.completingCancels...AndReopening...` |
| Archive / delete leave no stale alarm | `archive`/`deleteReminder` -> dismiss + sync (registry keys + Room inactive keys) | `...archivingAndDeletingCancelAlarms`, `ManageReminderTest.*` |
| Restore rebuilds schedule | `unarchive` -> sync | `ManageReminderTest.archivingCancels...RestoringRebuilds...` |
| Multiple advance alerts | one `AlertKey(reminderId, offset)` per alert | `AlertPlannerTest`, `ScheduleSynchronizerTest` |
| Reconcile / reboot / time-zone | `NotifyMeApplication.onCreate`, `SystemEventReceiver` -> `refreshDueTimes()` / `sync()` | `ScheduleReconciliationTest` |
| Scheduling failures never lose data or tracking | persist first; `syncQuietly`; write-ahead registry; failed keys stay tracked | `ScheduleReconciliationTest`, `SchedulingReminderRepositoryTest.aSchedulingFailure...` |
No defect was found in this chain, so no scheduling code was changed. None of it is proven on a device.

### Changes made in Stage 10 (all small; no feature removed)
- NEW `app/src/androidTest/java/com/notifyme/app/data/RoomArchiveDeleteTest.kt` (instrumented, real in-memory Room; written, NOT run). Reason: the Stage 9 archive / restore / delete guarantees (archived reminders not pending, restore returns them, delete keeps history with `reminderId = NULL`, delete cascades alerts, delete with `keepHistory = false` erases history, other reminders untouched) were only covered by in-memory fakes. This closes that coverage gap; it does not fix a known bug.
- `gradlew.bat`: line endings converted LF -> CRLF (precaution for Windows `cmd.exe`; content unchanged). Not a confirmed fault.
- NEW `tools/static_checks.py`: the mechanical checks described above, re-runnable with `python3 tools/static_checks.py`.
- `PROJECT_CONTEXT.md`: this section and the new Status block.
- Everything else (all Kotlin sources, resources, manifest, Gradle files, existing tests) is byte-for-byte as in `NotifyMe-stage9.zip`.

### Gradle wrapper
- Present: `gradlew`, `gradlew.bat` (minimal launchers, not the standard Gradle scripts), `gradle/wrapper/gradle-wrapper.properties` (Gradle 8.14.3). Missing: `gradle/wrapper/gradle-wrapper.jar`. It was NOT invented or copied from elsewhere, and no compatible Gradle installation existed here to generate it. The launchers fail with a clear message while the jar is missing. The wrapper is therefore UNVERIFIED and currently non-functional from the command line.
- To fix (one of):
  1. Android Studio: open the project folder (it syncs using `gradle-wrapper.properties`; if it refuses, point Settings > Build, Execution, Deployment > Build Tools > Gradle at a local Gradle 8.14.3), then Gradle tool window > Tasks > build setup > **wrapper** (set Gradle version 8.14.3 if asked).
  2. Terminal with a local Gradle 8.14.3: `gradle wrapper --gradle-version 8.14.3`.
  Either creates `gradle-wrapper.jar` and replaces `gradlew`/`gradlew.bat` with the standard scripts. Then check `./gradlew --version` and commit the jar.

### Not verified (needs your machine)
Gradle sync and dependency resolution (incl. KSP 2.2.20-2.0.3); Kotlin/Compose compilation; `testDebugUnitTest`; `connectedDebugAndroidTest` (incl. the new `RoomArchiveDeleteTest`); lint; Room KSP processing of `StoredAlertKey`; Room 1->2 upgrade on real data; an alarm firing and a notification appearing; boot / time-zone receivers; permission dialogs; lock-screen privacy; OEM battery behaviour; Amharic rendering and wording.

### Manual steps for you
1. Create the wrapper (above).
2. `./gradlew assembleDebug testDebugUnitTest` and send me the first error text if anything fails.
3. `./gradlew connectedDebugAndroidTest` on an emulator/device.
4. Copy your existing `app/schemas/` folder (e.g. `1.json`, `2.json`) from your working tree: it is not part of the archive; Room regenerates `2.json` on the first successful build, and `1.json` is needed for a full migration test.
5. Run the Stage 7 and Stage 9 manual checklists.

### Observations NOT changed (low impact, noted for later)
- `refreshDueTimes()` only re-derives the cached `dueAt` of ACTIVE reminders. An archived floating-zone reminder keeps a stale `dueAt` until the next process start after it is restored. Home sorting, status and alarm planning use the live device zone, so nothing visible depends on it today.
- Amharic strings remain DRAFTS needing native-speaker review (all earlier lists still apply). No string was added or changed in Stage 10.

## Stage 11 actual state (feature audit; schema VERSION 2 unchanged)

### Tooling actually available and used
- Local Gradle 8.14.3 distribution (`~/.gradle/wrapper/dists/gradle-8.14.3-bin/.../bin/gradle`) was run directly (the hand-written `gradlew` still needs the missing `gradle-wrapper.jar`). JDK 21, Android SDK at `D:\AndroidStudioProjects` (via `local.properties`), dependencies resolved from the local Gradle cache with `--offline`.
- Commands run and results: `gradle --offline assembleDebug` -> SUCCESS; `gradle --offline assembleDebugAndroidTest` -> SUCCESS (instrumented tests compile); `gradle --offline testDebugUnitTest` -> SUCCESS, 174 tests in 21 suites, 0 skipped, 0 failures; `python tools/static_checks.py` -> no problems.
- NOT run: `connectedDebugAndroidTest`. A physical phone (TECNO LE6h, Android 11 / API 30) with `com.notifyme.app` already installed was attached; tests were not installed onto it to avoid touching its installed app/data. No emulator was started.
- Gradle output: `app/build/outputs/apk/debug/app-debug.apk` built.

### Audit result per requested feature
1. Bills (water/electricity/internet/rent/other): verified by code + form/validation tests (BILL + BillKind, amount/currency parsing, default ETB). No defect found.
2. Subscriptions monthly/quarterly/annual: verified (SUBSCRIPTION + service-backed recurrence; quarterly = MONTH x 3, annual = YEAR x 1; form + RecurrenceCalculator tests). No defect found.
3. Recurring events and monthly duties: verified (PERSONAL_EVENT/COMMUNITY_MEETING/DUTY + recurrence choices; completion advances occurrence and keeps history). No defect found.
4. Court dates and client appointments: verified (LEGAL with HEARING/CLIENT_APPOINTMENT/FILING_DEADLINE/PREPARATION_TASK; APPOINTMENT type; FIXED zone default; legal fields only on details, never on Home cards). No defect found.
5. Multiple advance reminders: verified (multi-select offset chips 0/1d/3d/7d, stored as offsets, one AlarmKey per offset; AlertPlanner/Synchronizer tests). No defect found.
6. Create/edit/view/complete/reopen/archive/restore/delete: verified end to end in ViewModels/use cases/repository tests; one UI defect fixed: details showed an active urgency chip (e.g. "Overdue") next to "Archived" for archived reminders -> chip is now hidden when archived.
7. Completion history and data persistence: verified (history rows with snapshots, kept on delete, shown on details and Home Completed filter; Room schema unchanged, no migration needed). The bottom-bar History tab is STILL a placeholder; completion history is reachable via Home > Completed and each reminder's details.
8. Local profile and personalized reminder messages: verified (DataStore profile name, greeting on Home/notifications only when personalization is ON; names never sent anywhere). No defect found.
9. English and Amharic language selection: verified keys and format arguments match (static checks); AppCompat per-app locale + locales_config. No defect found in code; Amharic remains a DRAFT.
10. Personalization and reminder-tone settings: one gap fixed against confirmed decision 8: the tone list had no "Off". Added `MessageTone.OFF` (Settings option "Off"/"ጠፍቷል"); with OFF, notifications omit the greeting even when personalization is on. Existing saved tone values stay valid (stored by name; no migration). Test updated in NotificationContentTest.
11. Lock-screen privacy setting: verified in ReminderNotificationPoster (PRIVATE + public generic version when ON, PUBLIC when OFF). Fixed stale Settings description that still said the setting would take effect "in a later update" (EN + draft AM).
12. Developer/About page: verified (About app text, About the developer screen reading developer_info.xml placeholders). Fixed the placeholder notice, which was always shown even after values are filled in; it now appears only while a value still starts with "[".

### Changed files in Stage 11
- `domain/model/UserSettings.kt` (added `MessageTone.OFF`, comments)
- `domain/scheduling/NotificationContent.kt` (`greetingTone` returns null for OFF)
- `platform/notification/ReminderNotificationPoster.kt` (OFF branch)
- `ui/settings/SettingsScreen.kt` (OFF label), `ui/settings/AboutDeveloperScreen.kt` (conditional placeholder note)
- `ui/details/ReminderDetailsScreen.kt` (no urgency chip for archived reminders)
- `res/values/strings.xml`, `res/values-am/strings.xml` (+`tone_off`, updated `settings_hide_details_desc`; Amharic is a DRAFT)
- `test/.../NotificationContentTest.kt` (OFF tone expectation)
- `PROJECT_CONTEXT.md` (this section and Status)
No database schema change, no new migration, no new dependency, no network/auth/backend.

### Still needs manual testing (device/emulator)
- Install the debug APK and check: Settings tone "Off" hides the notification greeting; lock-screen privacy ON/OFF appearance; archived reminder details shows only "Archived"; Developer page notice disappears after editing `developer_info.xml`.
- All Stage 7/9 manual checklist items remain unverified on a device (actual alarm firing, reboot/time-zone receivers, permission dialogs, Room 1->2 upgrade on real data).
- `connectedDebugAndroidTest` was not run; run it on an emulator or a spare device.
- History tab and Calendar tab are still placeholders (not part of this audit).

## Release preparation (after Stage 11; schema VERSION 2 unchanged)

### Inspected and confirmed
- Identity: applicationId/namespace `com.notifyme.app`, versionCode `1`, versionName `0.1.0`, minSdk 26, targetSdk 36, compileSdk 36, JVM 17. App name "Notify Me" (EN + AM).
- Manifest: permissions are only POST_NOTIFICATIONS, RECEIVE_BOOT_COMPLETED, SCHEDULE_EXACT_ALARM (all used by the notification/scheduling code; none removed). No INTERNET permission. `allowBackup="false"`. Receivers are not exported; only the launcher MainActivity is exported. AppCompat locale service present. Theme `Theme.NotifyMe` (AppCompat DayNight NoActionBar) unchanged.
- Secrets: search of Kotlin, XML, Gradle and properties files found no API keys, passwords, tokens, keystores, signing configs or URLs (only XML namespace URLs). `local.properties` (machine-specific SDK path) is gitignored and must stay out of source control.
- Room: `NotifyMeDatabase` version 2, `Migrations.MIGRATION_1_2` present, destructive fallback NOT enabled, so existing user data is kept on upgrade. Schema `2.json` exists; `1.json` is still absent. No database change was made.
- Dependencies: all used by the app (Compose, Room, DataStore, AppCompat/lifecycle/navigation, JUnit/coroutines-test/androidTest). None removed.
- Developer info: `res/values/developer_info.xml` still has the `[YOUR ...]` placeholders. They are not secrets, but must be filled in before a real release (values were not invented).

### Changes made
- Added adaptive launcher icon (previously the manifest declared no icon and the system default was used): `res/mipmap-anydpi-v26/ic_launcher.xml`, `res/drawable/ic_launcher_foreground.xml` (white bell in the safe zone), `res/values/colors.xml` (background `#1565C0`); `AndroidManifest.xml` now sets `android:icon="@mipmap/ic_launcher"`. Works on all supported devices because minSdk is 26. No round icon was added; Android uses the adaptive icon mask.
- Generated the real Gradle wrapper with local Gradle 8.14.3 (`gradle --offline wrapper --gradle-version 8.14.3`): created `gradle/wrapper/gradle-wrapper.jar` and replaced `gradlew`/`gradlew.bat` with standard scripts. `./gradlew` now works.
- No change to applicationId, versionCode/versionName, SDK levels, database version, dependencies, permissions, strings, or app code.

### Commands run and results
- `./gradlew --offline assembleDebug testDebugUnitTest` -> BUILD SUCCESSFUL; 174 tests in 21 suites, 0 failures, 0 errors, 0 skipped. Debug APK verified by `aapt dump badging`: package `com.notifyme.app`, versionCode 1, versionName 0.1.0, minSdk 26, targetSdk 36, label "Notify Me", icon `res/mipmap-anydpi-v26/ic_launcher.xml`, the three permissions above.
- Debug APK: `app/build/outputs/apk/debug/app-debug.apk` (exists, ~13.5 MB, debug-signed).
- `./gradlew --offline assembleRelease` -> FAILED only because `com.android.tools.lint:lint-gradle:31.12.2` (lintVital) is not in the offline cache. With the lint tasks skipped (`-x lintVitalAnalyzeRelease -x lintVitalReportRelease -x lintVitalRelease`), `assembleRelease` succeeded and produced `app/build/outputs/apk/release/app-release-unsigned.apk` (UNSIGNED, not for installation; proves release compilation works). On a machine with network, run `./gradlew assembleRelease` or `bundleRelease` in Android Studio so lint runs normally.
- `python tools/static_checks.py` -> no problems.
- NOT run: `connectedDebugAndroidTest`, device installation of the new APK, lint, signed release build.

### Signed release (not done here)
- No keystore, signing config or passwords exist in the project. Create a keystore in Android Studio (Build > Generate Signed App Bundle / APK), or with `keytool`; store passwords outside the repo (e.g. in `~/.gradle/gradle.properties`, never committed). Release build currently has `isMinifyEnabled = false` and no ProGuard rules file.

## Repair Task 1 (confirmed defects D-01 through D-05; schema VERSION 2 unchanged)
- **D-01 (`ui/NotifyMeApp.kt`):** Added `shouldNavigateToReminderDetails()` and `launchSingleTop = true` for notification-tap navigation so repeated taps for the same reminder do not stack duplicate details entries.
- **D-02 (`ui/form/ReminderFormLogic.kt`):** Added `resolveZoneForSave()` and used it in `buildReminder()` so changing `ReminderType` while editing recomputes `zonePolicy` and `zoneId` (`FLOATING -> FIXED` anchors to current `deviceZone`, `FIXED -> FLOATING` switches to `FLOATING` with `deviceZone`, `FIXED -> FIXED` preserves `original.zoneId`, unchanged type preserves both).
- **D-03 (`ui/form/ReminderFormLogic.kt`, `ui/form/ReminderFormViewModel.kt`, `ui/form/ReminderFormScreen.kt`):** Tracked `originalType` on `ReminderFormUiState` and `zoneId`/`zonePolicy` on `ReminderFormState`; updated `dueIsInPast()` and `DueSection` to evaluate with the effective zone/policy via `resolveZoneForSave()`.
- **D-04 (`ui/form/ReminderFormLogic.kt`, `ui/form/ReminderFormScreen.kt`):** Stored loaded disabled alerts in `ReminderFormState.disabledAlerts`; `buildReminder()` preserves alert IDs, offsets, and `enabled = false` state unless explicitly toggled/removed; `AlertsSection` displays disabled chips with `(off)` using existing `R.string.alert_off`.
- **D-05 (`ui/form/ReminderFormLogic.kt`, `res/values/strings.xml`, `res/values-am/strings.xml`):** Updated `AMOUNT_REGEX` and `parseAmountToMinor()` to accept plain digits (`1250.50`) and valid thousands grouping (`1,250.50` -> `125050L`) while rejecting ambiguous inputs (`1,25`, `125,5`, `12,34.50`, `0,500`, `1.234,50`). Clarified `error_amount_invalid` in EN and draft AM.
- **No schema change, no new dependency, no new string keys.**
- **Regression tests added (9 new tests, total 183):**
  - `app/src/test/java/com/notifyme/app/ui/NotificationNavigationTest.kt` (2 tests — D-01)
  - `app/src/test/java/com/notifyme/app/form/ReminderFormLogicTest.kt` (+6 tests + expanded amount test — D-02, D-03, D-04, D-05)
  - `app/src/test/java/com/notifyme/app/form/ReminderFormViewModelTest.kt` (+1 test — D-03/D-04)
- **Verified:** `JAVA_HOME=C:\Users\elson\.jdks\jbr-21.0.13.1 .\gradlew.bat --offline testDebugUnitTest assembleDebug --console=plain` -> BUILD SUCCESSFUL in 24s (`22 suites, 183 tests, 0 failures, 0 errors, 0 skipped`; `app-debug.apk` built, 13,562,227 bytes). Note: `connectedDebugAndroidTest` and online `lintDebug` remain unrun (no device attached / offline lint artifact uncached).

## Paths
- Project root: `NotifyMe/`
- Code: `app/src/main/java/com/notifyme/app/` (`MainActivity.kt`, `NotifyMeApplication.kt`, `domain/model/UserSettings.kt`, `data/local/prefs/SettingsDataStore.kt`, `data/repository/SettingsRepository.kt`, `platform/locale/AppLanguageManager.kt`, `ui/NotifyMeApp.kt`, `ui/PlaceholderScreen.kt`, `ui/settings/{SettingsViewModel,SettingsScreen,ProfileScreen,AboutDeveloperScreen}.kt`, `ui/theme/Theme.kt`); Stage 7: `domain/scheduling/*`, `platform/{scheduling,notification}/*`, `data/repository/SchedulingReminderRepository.kt`, `ui/settings/ReminderHealthSection.kt`, `res/drawable/ic_stat_notify.xml`, androidTest `platform/*`, `data/MigrationSqlTest.kt`; Stage 6: `ui/form/{ReminderFormLogic,ReminderFormViewModel,ReminderFormScreen}.kt`, `domain/usecase/ReopenReminder.kt`, `app/src/androidTest/.../RoomReminderRepositoryTest.kt`; Stage 5: `domain/model/ReminderStatus.kt`, `domain/usecase/CompleteReminder.kt`, `ui/home/{HomeState,HomeViewModel,HomeScreen,ReminderCard}.kt`, `ui/details/{ReminderDetailsViewModel,ReminderDetailsScreen}.kt`, `ui/common/{Formatting,ReminderLabels,ReminderActionMessage}.kt`, `ui/components/{StatusChip,ConfirmCompleteDialog}.kt`; Stage 4: `domain/model/{ReminderEnums,Reminder,DueTimeResolver}.kt`, `data/local/db/{NotifyMeDatabase,Converters}.kt`, `data/local/db/entity/ReminderEntities.kt`, `data/local/db/dao/{ReminderDao,AdvanceAlertDao,LegalChecklistDao,CompletionDao}.kt`, `data/mapper/ReminderMappers.kt`, `data/repository/ReminderRepository.kt`, tests under `app/src/test/`
- Resources: `app/src/main/res/` (`values`, `values-am`, `xml/locales_config.xml`)
- Version catalog: `gradle/libs.versions.toml`
- Launcher icon: `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml`, `res/drawable/ic_launcher_foreground.xml`, `res/values/colors.xml`

## Planned stages
1. Audit & design (done)
2. Project skeleton, theme, nav shell, EN/AM resources (files created; build unconfirmed)
3. Local profile + settings + in-app language (files created; build unconfirmed)
4. Room + repositories + domain models for reminders (written; user reports working)
5. Home screen + reminder list + details + complete action (user reports completed)
6. Create/edit/manage reminders (user reports completed)
7. Notifications, scheduling, restart recovery, recurrence advancement (written; UNVERIFIED on device)  <-- CURRENT
6. Alert rules + scheduler + notifications
7. Permissions, boot/time-change recovery, Health Check
8. Done/History + snooze + recurrence
9. Tone messages in notifications, privacy previews, legal fields
10. Calendar, accessibility, polish, hardening

Note (Stage 10): the numbered list above is the original roadmap and its numbering is not the same as the work stages already delivered. Stage 10 = stabilization audit (this document); Stage 11 has NOT been started.

## Unresolved questions
- Do Stages 2, 3 and 4 sync, build and pass `testDebugUnitTest` on your machine? (Report any error text.)
- Does switching language to አማርኛ and back work on your device/emulator?
- Amharic wording needs native-speaker review before release.
- Preferred launcher icon (later).
