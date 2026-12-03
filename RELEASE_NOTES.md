# Just Us — Release Notes

## v1.2 (Build 3) — 2026-12-03

### New
- Added an in-app updater in Settings > Updates powered by GitHub Releases so you can check for new versions and install updates directly inside Just Us.
- Added automatic update checks on app open (at most once every 12 hours) and an optional daily background check via WorkManager that sends a notification when a new release is ready.
- Added resumable APK downloads with live progress, cancel/resume controls, file-size verification, optional SHA-256 checksum verification, and pre-install signing certificate verification.
- Added guided "Install unknown apps" permission prompts and system package installer handoff via FileProvider, followed automatically by the "What's new" sheet after updating.

### Improved
- Added clear, friendly recovery messages for offline devices, GitHub API rate limits, interrupted downloads, and signing certificate mismatches.

### Fixed
- Made release notes and list export formatting work consistently without relying on platform-specific JSON helpers.

---

## v1.1 (Build 2) — 2026-12-03

### New
- Reorganized Settings into smooth animated expandable sections: Account, Appearance, Notifications, Security, Categories, Data, Updates, and About.
- Added an in-app "Reduce animations" switch inside Appearance so you can tone down motion anytime.
- Added a "Send test notification" button in Notifications to verify sound, vibration, and hidden content on your phone.
- Added JSON and CSV list exports so you can back up your lists and items anywhere using Android's system file picker, plus a one-tap Clear cache control.
- Added the About section with app version details, developer info, a full expandable Release notes history, and an automatic "What's new" sheet after every update.

### Improved
- Brought all notification settings (sound, vibration, quiet hours, default snooze, default reminder offset, and hide notification content) directly into the Notifications section of Settings.
- Grouped user color, dynamic color, theme, default home view, text size preview, language, and motion preferences together under Appearance.

### Fixed
- Kept notification privacy preferences synchronized across local alarms, in-app banners, and cloud reminders when toggled from Settings.

---

## v1.0 (Build 1) — 2026-12-02

### New
- Private shared lists for two partners with Google Sign-In, partner pairing, and 12 harmonized user colors.
- Real-time synced lists and items with offline cache, custom categories, due dates, priorities, swipe actions, and drag-to-reorder.
- Four home views (List, Grid, Keep-style masonry, and Agenda timeline), full search, and multi-filter controls.
- Extra list collaborators protected by two-sided partner approval and dedicated Requests tracking.
- Local exact reminders, repeating schedules, urgent alerts, quiet hours, and cross-device server notifications with delivered/seen receipts.
- Biometric and device-PIN App Lock, private-list unlock gate, screenshot blocking, and hidden notification content.
- WhatsApp-ready HTTPS share links with Android App Links, zero-leakage access requests, and strict private-list sharing protection.

### Improved
- Material You Pro design with dynamic wallpaper colors, four text size levels, and full English and Arabic (RTL) support.

### Fixed
- Prevented duplicate reminder notifications when local schedules and cloud pushes arrive for the same reminder.
