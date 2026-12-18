# Peygir (پیگیر)

**English** | [فارسی](README.fa.md)

[![Android CI](../../actions/workflows/build-apk.yml/badge.svg)](../../actions/workflows/build-apk.yml)
![Platform](https://img.shields.io/badge/Platform-Android%208.0%2B%20(API%2026%2B)-3DDC84)
![Language](https://img.shields.io/badge/Kotlin-1.9%20%2F%20JDK%2017-7F52FF)
![Offline](https://img.shields.io/badge/Network-100%25%20Offline-0EA5E9)
![License](https://img.shields.io/badge/License-MIT-blue)

**Peygir** is a 100% offline-first Persian (RTL) personal expense, shopping, and schedule assistant for Android. All data stays strictly on your device in a local SQLite (Room) database—with **no `INTERNET` permission** and **no cloud sync**.

---

## Screenshots

> Add your device screenshots to [`docs/screenshots/`](docs/screenshots/README.md) using the filenames below to display them here.

| Today (`امروز`) | Calendar (`تقویم`) | Shopping List (`خرید`) |
| :---: | :---: | :---: |
| ![Today Screen](docs/screenshots/today.png) | ![Calendar Screen](docs/screenshots/calendar.png) | ![Shopping List Screen](docs/screenshots/shop.png) |

| Reports (`گزارش‌ها`) | Notes (`یادداشت‌ها`) | Shopping Trip / Direct Expense | Settings & Drawer |
| :---: | :---: | :---: | :---: |
| ![Reports Screen](docs/screenshots/reports.png) | ![Notes Screen](docs/screenshots/notes.png) | ![Shopping Trip Sheet](docs/screenshots/add_trip_expense.png) | ![Settings Screen](docs/screenshots/settings.png) |

---

## Key Features

### Expenses & Multi-Item Shopping
- **Unified Expense & Cart Sheet (`ثبت هزینه / خرید`)**: Switch cleanly between **Fast Expense (`هزینه سریع`)** for single spending (doctor, taxi, bills, lunch) and **Shopping Cart (`سبد خرید / لیست`)** for multi-item receipts with store/trip title, Jalali date & time, **In-Person (`حضوری`) / Online (`آنلاین`)** channel, quantity, unit, and price.
- **Planned Shopping Lists (`خرید`)**: Create shopping lists without prices, check off bought items, mark unavailable items (`پیدانشده`), add extra off-list items (`خارج از لیست`), and **Merge (`ادغام`)** completed items into a finalized trip.
- **Two-Level Categories, `#tags` & Autocomplete**: Customizable `MajorTag → Subtag` hierarchy (Food, Health, Transport, Home & Bills, Hygiene, Clothing, Gifts, Misc), optional `#tags` (e.g. `#اسنپفود`, `#مهمانی`) searchable in Reports, and smart item-name autocomplete.
- **Currency Display**: Switch anytime between **Toman (`تومان`)** and **Rial (`ریال`)**.

### Jalali Calendar, Today, Day Counters & Smart Reminders
- **Today Dashboard (`امروز`)**: Daily routine progress bar, time-sorted reminders and day logs, active **Day Counters**, and persistent **red status indicators** with reasons whenever a task is postponed or skipped (until the day ends).
- **Day Counters (`روزشمار تعهدها`)**: Track promises/habits from a start date & time (showing hours/minutes on day 0, then `۱ روز گذشت`, `۱ هفته و ۲ روز گذشت`), with optional **silent daily notifications** (no alarm sound), a **home-screen widget** (pick one promise per widget with **Full / First-3-chars / Hidden** name privacy and a quick refresh button), **Reset** (logs the streak before restarting), **Stop/Resume**, and **Delete**.
- **Native Jalali (Shamsi) Calendar (`تقویم`)**: Monthly grid with Iranian holidays, color-coded dots (purchases, shopping reminders, events/day logs, and postponed/skipped history), and tap-to-edit day details.
- **Exact Local Alarms & Full-Screen Alerts**: `AlarmManager` + `WorkManager` watchdog + `BOOT_COMPLETED` rescheduling, advance notices (same day, 1d, 3d, 1w), repeating rules, **unscheduled reminders** (**No date & time** toggle, dedicated **Unscheduled** filter in Reminders, and a quick **Set Time** button to schedule anytime), auto-silencing during incoming/active phone calls, per-reminder **alarm/notification name privacy** (**Full / First 3 chars / Hidden** with an eye icon on the alarm screen that verifies your App Lock password to reveal), and snooze/skip **with reason logging**.
- **Day Logs (`وقایع گذشته`) & Private Notes (`یادداشت‌ها`)**: Record past events with time/notes and keep private offline notes.

### Analytics & On-Device Adviser
- **Interactive Reports (`گزارش‌ها`)**: Custom Jalali date-range presets, channel filter (`All` / `In-Person` / `Online`), MoM & YoY comparisons, **Donut chart** (showing `سبد خرید` count & category drill-down), 6-month trend bar chart, **Tasks / Reasons (`کارها / دلایل`)**, and an isolated **Day Counters (`روزشمارها`)** streak & reset log report.
- **Smart Adviser (`پیشنهاد خرید`)**: Rule-based on-device engine that predicts recurring purchase needs from your history and lets you add them to your shopping list in one tap.

### Privacy, Security & Backups
- **Zero Internet Access**: `AndroidManifest.xml` declares no `INTERNET` permission and sets `android:allowBackup="false"`.
- **Optional App Lock**: PIN/password lock with `FLAG_SECURE` screen-capture protection.
- **Local Backups (SAF)**: Export and restore **JSON**, **AES-encrypted (`.peygir.enc`)**, raw **SQLite `.db`**, and **UTF-8 BOM CSV** files.

---

## Tech Stack

- **Language**: Kotlin (JDK 17)
- **UI**: AndroidX AppCompat, Material 3 (`DrawerLayout`, `BottomNavigationView`, `BottomSheetDialogFragment`), ViewBinding, custom Canvas charts
- **Database**: Room (`version = 10`, KSP, explicit migrations `1 → 10`)
- **Async & Background**: Kotlin Coroutines & Flow, `WorkManager`, `AlarmManager`
- **SDK**: `minSdk = 26` (Android 8.0), `targetSdk = 34` (Android 14)

---

## Build & CI

- **GitHub Actions**: Automated unit tests, Debug APK artifact, and public GitHub Releases (`peygir-v*.apk` + `.md5` / `.sha256`) on `v*` tags (plus manual `workflow_dispatch`) in [`.github/workflows/build-apk.yml`](.github/workflows/build-apk.yml) using JDK 17 and Gradle 8.7.
- **Local Build**:
  ```bash
  gradle testDebugUnitTest assembleDebug
  ```

---

## License

Licensed under the [MIT License](LICENSE).
