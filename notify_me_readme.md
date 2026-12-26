# Notify Me

**Notify Me** is an offline-first Android reminder app built with Kotlin and Jetpack Compose. It works without an account or internet connection—all reminders, checklists, legal details, and user preferences stay securely on the device.

---

## Features

- **Offline-First & Private:** No sign-in, no cloud sync, and no tracking. Data stays local on the device.
- **Smart Categories & Statuses:** Supports bills (electricity, water, internet, rent, other), subscriptions, personal events, community meetings, appointments, duties, and legal reminders (court hearings, client appointments, filing deadlines, preparation tasks).
- **Flexible Scheduling:**
  - Specific due dates/times or all-day reminders.
  - Multiple advance alerts (days, hours, or minutes before due time) plus due-time notifications.
  - Recurrence rules (weekly, monthly, quarterly, yearly, or custom intervals with optional end date).
- **Checklists & History:** Optional checklists per reminder, completion history tracking, reopen, archive, restore, and permanent delete actions.
- **Notification Health Monitor:** Built-in Settings section that checks notification permissions, exact alarm access, blocked notification channels, and battery optimization status—with direct shortcuts to Android system settings.
- **Localization:** Supports **System default**, **English**, and **አማርኛ (Amharic)** with in-app language switching.
- **Personalized Messages:** Optional display name and configurable notification tones (*Friendly*, *Calm*, *Professional*, *Lightly playful*, or *Off*).
- **Lock-Screen Privacy:** Toggle to hide reminder titles on the lock screen and show a generic message instead.

---

## Tech Stack

- **Language:** Kotlin
- **UI:** Jetpack Compose + Material 3 (`Editorial Burgundy & Warm Cream` theme)
- **Architecture:** Single-activity (`AppCompatActivity` for per-app language switching), reactive state with `StateFlow` & lifecycle-aware collection
- **Platform APIs:** `NotificationChannels`, exact alarms / scheduling intents, `singleTop` notification tap handling via `onNewIntent`

---

## Theme & Design Palette

| Role | Color | Hex |
| :--- | :--- | :--- |
| Background / Surface | Warm Ivory | `#FAF5EF` |
| Card Surface | Soft Paper White | `#FFFDF9` |
| Primary / Accent | Deep Burgundy | `#502223` |
| Border / Divider | Warm Sand | `#C9B398` |
| Primary Text | Warm Charcoal | `#241918` |
| Secondary Text | Muted Taupe | `#6B5B58` |

---

## Project Structure (Key Packages)

```text
com.notifyme.app
├── MainActivity.kt                  # Edge-to-edge host, intent & notification deep-link handling
├── platform
│   ├── notification/                # NotificationChannels & NotificationCapabilities
│   └── scheduling/                  # NotifyMeIntents & alarm/reminder scheduling
└── ui
    ├── NotifyMeApp.kt               # Root navigation host (Home, Calendar, History, Settings)
    ├── theme/                       # Material 3 Color, Type, and NotifyMeTheme
    └── settings/                    # Settings & ReminderHealthSection
```

---

## Getting Started

1. **Clone the repository**
   ```bash
   git clone <your-repo-url>
   cd NotifyMe
   ```
2. **Open in Android Studio**
   - Launch Android Studio and open the project root folder.
   - Let Gradle sync dependencies.
3. **Run the app**
   - Select an Android emulator or physical device.
   - Click **Run** (`Shift + F10` on Windows/Linux, `Ctrl + R` on macOS).
4. **Update your app icon** (optional)
   - Right-click `app/src/main/res` → **New → Image Asset** and select your launcher icon.

---

## Checking the App Version

- **In code:** Open `app/build.gradle.kts` (or `build.gradle`) and check `versionCode` and `versionName` inside `defaultConfig`.
- **In APK:** Use **Build → Analyze APK...** in Android Studio and open `AndroidManifest.xml`.

---

## License

Add your preferred license here (e.g., MIT, Apache 2.0, or Proprietary).