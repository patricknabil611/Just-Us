# Just Us — Release Notes

## v26.06.26.4 (Build 10) — 2026-12-08

### New
- Redesigned the list screen in a warm "Tonal Notes" style: inline-editable title with progress ring, instant All / You / Partner / Done filter chips, soft blue and pink tonal row tints by assignee, inline editing with 1-level sub-items, long-press drag reordering that moves sub-items with their parent, swipe gestures with 5-second Undo, collapsible completed items, multi-line paste splitting, and a 5-action keyboard toolbar.

---

## v26.06.26.3 (Build 9) — 2026-12-07

### New
- Import lists directly from Google Keep (.json, .html), Samsung Notes (.txt, .docx, .pdf), Word / Google Docs (.docx, .md, .csv, .html), Android Share, or Paste text — all parsed privately on your device.
- Full interactive Import Review screen: edit list names and item text inline, choose New list or Add to existing list, set Private mode and user tags, pick dates, drag to reorder, review multiple lists in tabs, and use bulk actions (Select all/none, Merge, Split by line, Add item, Set date/tag).
- Automatic duplicate detection: items that already exist in your chosen list are flagged with a Duplicate badge and unchecked by default — including when re-importing the same file twice.
- Single-transaction Apply & Undo: tapping Apply import saves everything atomically with full Partner/Solo sync and approval-rule support, and shows an "Imported N items" snackbar with one-tap Undo that removes only what was imported.

### Improved
- Hardened parsing for large files, mixed English/Arabic RTL content with natural-language dates, and Google Keep or Word notes containing embedded images (images are skipped cleanly without corrupting your lists).

---

## v26.06.26.2 (Build 8) — 2026-12-06

### New
- Solo mode: use Just Us on your own without partner pairing, while keeping every list view, category, reminder, and app lock feature.
- Mode selector on first open: choose between Partner mode and Solo mode right after signing in, with tailored onboarding pages for each mode.
- Change mode anytime in Settings > Account > App mode with clear confirmation prompts and zero data loss.
- Instant list sharing in Solo mode: add people directly by Google email with Can edit or Can view roles (activating automatically when they sign in), or share a link where access requests go straight to you.

### Improved
- Added read-only viewing protections and member role management so owners can switch collaborator permissions or remove members anytime with instant notifications.
- Hardened Firestore security rules so Partner-shared lists always require partner approval even if you later switch modes.

---

## v26.06.26.1 (Build 7) — 2026-12-03

### Fixed
- Fixed an immediate crash right after Google Sign-In that prevented opening the app, caused by losing the Activity context owner when applying live in-app language overrides, and hardened Google Sign-In error handling.

### Improved
- Updated the first loading screen, sign-in, onboarding, app lock, About, and What's New screens to display the new "Letters in Shapes" app icon consistently in both light and dark themes.

---

## v26.06.26.0 (Build 6) — 2026-12-03

### New
- New app icon: redesigned adaptive "Letters in Shapes" launcher icon, Android 13+ monochrome themed icon with knocked-out letters, and matching Android 12+ splash-screen artwork.

### Improved
- Switched the app font to Arimo (a clean, easy-to-read Arial-compatible typeface) for English and Noto Sans Arabic for Arabic, with roomier line heights and clearer text hierarchy across every screen.
- Updated the app versioning scheme to `26.06.26.0` and added full 4-part version comparison support to the in-app GitHub Releases updater.
- Added a dedicated `APK/` folder with the packaged `Just Us - 26.06.26.0.apk` build ready to share or upload to GitHub Releases.

---

## v1.3 (Build 5) — 2026-12-03

### Improved
- Polished Material You colors across light, dark, and dynamic wallpapers so every list color, custom color, and partner badge stays crisp and easy to read (WCAG AA contrast).
- Added gentle haptic feedback on checkboxes, settings switches, swipe-to-done, swipe-to-delete, and drag-to-reorder.
- Sped up scrolling for large lists (500+ items) and the Agenda timeline at 90/120 Hz by virtualizing completed items, moving sorting off the main thread, and caching profile photos.
- Added a subtle offline indicator pill so you can see when you are offline and know your edits will sync automatically once reconnected.
- Improved accessibility with larger 48dp touch targets on card menus and timeline checkboxes.

### Fixed
- Fixed creating and editing lists or items while offline so dialogs close right away instead of waiting for a network reply, then sync automatically once back online.
- Made "Reduce animations" apply consistently everywhere, including list item animations and the app lock fingerprint badge.
- Tightened Firestore security rules so private lists never expose stale share links and reminders can only notify members of that list.

---

## v1.2.1 (Build 4) — 2026-12-03

### Improved
- Connected the in-app updater directly to the official `patricknabil611/Just-Us` GitHub repository for automatic release checks and APK downloads.

---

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
