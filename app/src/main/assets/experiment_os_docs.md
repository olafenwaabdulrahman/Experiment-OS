# Experiment OS 2.0 — Official Documentation

Welcome to **Experiment OS**, a privacy-first Android OS shell and Home Screen Launcher built for phones and tablets (Android 7.0 through Android 16+). Everything works 100% offline by default, with optional cloud sync and sequential delta updates.

## 1. What's New in Experiment OS 2.0.0
- Production Clean Start: Removed all demo notes, sample documents, mock spreadsheets, sample photos, seeded startup notifications, and mock privacy events. First launch starts empty with quick-start hints for Terminal, Notes, All Apps, and Shield VPN.
- Sequential Incremental Delta Updates: If you skip multiple versions (for example 1.5.0 to 2.0.0), Experiment OS downloads and applies each intermediate patch strictly in order from oldest to newest (1.6.0 -> 1.7.0 -> 2.0.0), verifies SHA-256 checksums, extracts safely inside its sandbox, cleans temporary archives, and avoids full reinstalls for patch-level updates. Patches larger than 1 MB are stored in Firestore as chunked ZIP payloads (`os_updates/{id}/chunks/{index}`).
- Global Search: Live search across built-in utilities, installed Android apps, installed web apps, notes, docs, spreadsheets, and vault files from the Home bar magnifying glass icon.
- Encrypted Portable Backup (`.eosbak.zip`): Export or restore your entire OS workspace using a passphrase encrypted with PBKDF2-HMAC-SHA256 (60,000 iterations) + AES-256-GCM.
- Storage & Battery Usage Analyzer: Real `StatFs` storage breakdown, categorized OS footprint, one-tap temporary cache cleanup, live `BatteryManager` diagnostics (percent, health, temperature, voltage, charging source), and a redacted local crash viewer.
- Per-App Privacy Lock (PIN): Lock any built-in utility, web app, or external app behind your Experiment OS PIN.
- Custom Home Wallpaper Picker: Pick any gallery photo with adjustable dim opacity (zero broad storage permissions).
- Live Home Screen Widgets: Toggleable live cards for RAM usage, Shield VPN status, and quick Terminal/Vault counters.
- Android 14-16 Compatibility & Crash Guard: Explicit `FOREGROUND_SERVICE_TYPE_SPECIAL_USE` declarations, full R8 rules, and local redacted `OsCrashGuard`.
- Fixed Factory Reset Vault Wipe: Factory Reset now clears `zip_vault/`, custom wallpaper, crash records, and temporary files cleanly.
- Unlimited Ria Docs Knowledge: Ria has full offline and online access to these docs plus any newer patched docs delivered by sequential delta updates.

## 2. Core Features & Utilities
### OS Shell & Launcher
- Home-as-Recents: Shows active and pinned recent apps (built-in and launched device apps) with dynamic slot limits, RAM usage bar, and long-press Pin/Unpin/Remove.
- All Apps Drawer (Swipe Left): Shows all 12 built-in utilities, installed web apps (ZIP with index.html/CSS/JS), and real installed device apps with cached icons and App Groups.
- Top Chrome Bar & Control Shade: Full-width Experiment OS bar wrapping launched device apps (Back, live clock, unread badge, emerald Control Shade pull-down handle, VPN/Lock/Privacy score, battery %, Home, 1-tap collapse to compact floating pill). Dismiss the Control Shade ONLY by dragging upward.
- Custom Keyboard (`ExperimentOsImeService`): Adaptive layout for phones and landscape tablets with optional number row and haptics.
- Start at Boot (`ExperimentOsBootReceiver`): Automatically restores Experiment OS after device restart when enabled.
- Safe Exit & Factory Reset: Settings -> Launcher & Root includes Restore Default Home, Revoke Permissions & Stop Services, Factory Reset OS, and Uninstall helpers.

### 12 Built-In Utilities
1. Calculator: Standard and scientific expression evaluator with history.
2. Notes: AES-256-GCM encrypted notes with pinning and tags.
3. File Vault: ZIP-compressed encrypted storage organized into /Photos, /Documents, /Audio, plus folder import.
4. Sheets: Formula spreadsheet editor with CSV export.
5. Docs: Distraction-free encrypted document writer.
6. Camera: Private CameraX capture saved into the encrypted vault.
7. Gallery: Encrypted media viewer for captured and imported photos.
8. Photo Lab: Offline brightness, contrast, saturation, rotation, and filter presets with empty-state gallery picker and ZIP Vault export.
9. Voice Memo: Offline audio recorder storing encrypted recordings in /Audio with playback.
10. Shield Web: Private WebView browser with tracker blocking, HTTPS-only, DNT/GPC, 3rd-party cookie toggle, and JavaScript toggle.
11. Terminal: Sandboxed OS command shell with system info, vault commands, and Termux detection (no root execution).
12. Settings: Privacy Dashboard, Theme Studio, Custom Wallpaper, Live Widgets, Storage & Battery Analyzer, Security & Per-App PIN Lock, Keyboard/Accessibility automation, Web App & File Importer, Portable `.eosbak.zip` Backups, Sequential Delta Updates, Launcher & Root / Factory Reset.

## 3. Working Principles
### Privacy-First & Offline-By-Default
- Notes, docs, sheets, voice memos, photos, and vault items are stored locally and encrypted with AES-256-GCM using Android Keystore hardware-backed keys when supported.
- Zero tracking SDKs, zero ads, zero telemetry uploads, and zero hardcoded API keys.
- Uses Android Photo Picker and Storage Access Framework (SAF) instead of broad storage permissions.
- Firestore security rules remain strictly server-side on Firebase and are never bundled into the APK.

### How Sequential Delta Updates Work
1. Experiment OS queries `os_updates` for every release where `versionCode > installedVersionCode`, ordered oldest to newest (limit 20).
2. Updates larger than 1 MB are compressed as a ZIP archive, split into Base64 chunks (`<= 750 KB` each), and stored in `os_updates/{updateId}/chunks/{chunkIndex}`.
3. Each skipped version is applied sequentially (for example 1.6.0 -> 1.7.0 -> 2.0.0):
   - Reassembles chunked ZIP into temporary storage.
   - Verifies SHA-256 checksum (rejects corrupted/tampered archives).
   - Extracts safely with Zip-Slip path traversal protection into `filesDir/os_patches/v{versionCode}/`.
   - Applies updated `docs.md` (immediately available to Ria), `blocklist.txt` tracker domains, and `patch_manifest.json`.
   - Records the applied version code and deletes temporary ZIP staging files.
   - Stops cleanly if a patch fails so earlier applied patches remain intact.
4. Security limit: Android prevents dynamically executing downloaded native `.dex`/`.so` code at runtime, so delta ZIP patches safely update docs, Ria knowledge, tracker blocklists, configs, and feature metadata, while native Kotlin/Compose binary changes require a rebuilt APK.

### Adaptive Multi-Device Support
- Automatically adapts layout density, keyboard height, touch targets (48dp min), and controls for phones, foldables, and landscape tablets.
- Optional hardware/system features degrade gracefully on devices that lack them without crashing.

## 4. How-To Guides
### Global Search
Tap the Search icon in the Home Ria bar and type any app, note, doc, sheet, web app, or vault file name. Locked apps prompt for your PIN before opening.

### Per-App Privacy Lock (PIN)
Open Settings -> Security & Contacts, set a Screen Lock PIN, then toggle locks on any utility you want protected.

### Encrypted Backup & Restore (`.eosbak.zip`)
Open Settings -> Cloud, Updates & Backup -> enter a strong passphrase -> tap Export ZIP to save locally or Import ZIP to restore on another device. Keep your passphrase safe; it cannot be recovered.

### Custom Home Wallpaper & Live Widgets
Open Settings -> Theme Studio -> Pick Wallpaper (adjust Wallpaper Dim for contrast) and toggle RAM, VPN, and Quick Counter widgets on/off.

### Install Web Apps (.zip)
Zip a web project containing `index.html`, CSS, and JS files, open Settings -> Imports -> Import Web App (.zip), and launch it from All Apps.

### Check & Apply Sequential Delta Updates
Open Settings -> Cloud, Updates & Backup -> tap Check Updates to see all skipped versions oldest to newest -> tap Install Delta Updates to apply them sequentially and auto-clean temp files.

### Factory Reset & Safe Uninstall
Open Settings -> Launcher & Root -> Restore Default Home, then Revoke Permissions & Stop Services or Factory Reset OS to wipe `zip_vault/`, custom wallpaper, notes, settings, and AES keys before uninstalling.

### Using Ria (Offline & Cloud)
Ask Ria instant offline commands (`open settings`, `enable vpn`, `new note <text>`, `calc <expr>`, `terminal <cmd>`, `privacy lockdown`, `status`, `help`) or ask any docs question (`how do delta updates work`, `how to backup zip`, `what's new`, `how to factory reset`, `how to lock apps`).

## 5. Building with NanoIDE or Android Studio
Open the project folder in NanoIDE or Android Studio with JDK 17 or 21, ensure `debug.keystore` exists (decode `debug.keystore.base64` if needed), and run `./gradlew :app:assembleDebug`. The APK outputs to `app/build/outputs/apk/debug/app-debug.apk`. Upload that single APK file to GitHub Releases.

## 6. Troubleshooting
- HTTP 404 or `.html` download error: The APK file is missing from GitHub Releases/Pages. Upload your compiled APK to GitHub Releases.
- Update check unavailable: Check mobile data/Wi-Fi; Experiment OS continues working offline without forced updates.
- Control Shade won't close: Drag upward from the bottom edge of the Control Shade (no close button is shown by design).
- Camera or Voice Memo error: Grant Camera/Microphone permissions or confirm device hardware support.
