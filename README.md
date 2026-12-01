# Peygir (پیگیر)

Offline-first Android app in Kotlin for tracking purchases & spending, managing reminders and Jalali calendar events, viewing custom reports/charts, and getting on-device purchase suggestions.

## Features (Planned)
- **100% Offline**: Local SQLite (Room) storage with no `INTERNET` permission.
- **Jalali Calendar**: Native Shamsi calendar, fixed holidays, yearly events (birthdays, anniversaries), and day indicators.
- **Purchases & Tags**: Two-level tags (`Major -> Subtag`), Rial/Toman display, and item autocomplete.
- **Smart Reminders**: Exact local alarms (`AlarmManager` + `WorkManager` watchdog), repeating rules, and snooze/done actions.
- **Reports & Adviser**: Custom Jalali date-range charts (Canvas) and rule-based on-device purchase suggestions.
- **Local Backup**: Storage Access Framework `.db` / JSON backup and UTF-8 BOM CSV export.

## Build
APKs are built via GitHub Actions (`.github/workflows/build-apk.yml`) using JDK 17 and Gradle 8.7.