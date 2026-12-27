# Experiment OS 2.0 — Official Documentation

Welcome to **Experiment OS**, a privacy-first Android OS shell and Home Screen Launcher built for phones and tablets (Android 7.0 through Android 16+). Everything works 100% offline by default, with optional cloud sync and sequential delta updates.

---

## 1. What's New in Experiment OS 2.0.0

- **Production Clean Start:** Removed all demo notes, sample documents, mock spreadsheets, sample photos, seeded startup notifications, and mock privacy events. First launch opens clean with quick-start hints for **Terminal**, **Notes**, **All Apps**, and **Shield VPN**.
- **Sequential Incremental Delta Updates:** When you skip multiple versions (for example, jumping from `1.5.0` to `2.0.0`), Experiment OS downloads and applies each intermediate patch **in order from oldest to newest** (`1.6.0` → `1.7.0` → `2.0.0`), verifies SHA-256 checksums, extracts safely inside its sandbox, cleans up temporary archives, and never forces a full reinstall for patch-level changes. Updates larger than 1 MB are stored in Firestore as **chunked ZIP payloads** (`os_updates/{id}/chunks/{index}`).
- **Global Search:** Search across built-in utilities, installed Android apps, installed web apps, notes, docs, spreadsheets, and vault files from the Home bar magnifying glass icon.
- **Encrypted Portable Backup (`.eosbak.zip`):** Export or restore your entire OS workspace using a passphrase encrypted with PBKDF2-HMAC-SHA256 (60,000 iterations) + AES-256-GCM.
- **Storage & Battery Usage Analyzer:** Real device `StatFs` storage breakdown, categorized OS footprint, one-tap temporary cache cleanup, live `BatteryManager` diagnostics (level, health, temperature, voltage, charging source), and a redacted local crash viewer.
- **Per-App Privacy Lock (PIN):** Lock any built-in utility, web app, or external app behind your Experiment OS PIN.
- **Custom Home Wallpaper Picker:** Pick any photo from your device gallery with adjustable dim opacity (zero broad storage permissions required).
- **Live Home Screen Widgets:** Toggleable live cards for RAM usage, Shield VPN status, and quick Terminal/Vault counters.
- **Android 14–16 Compatibility & Crash Guard:** Explicit `FOREGROUND_SERVICE_TYPE_SPECIAL_USE` declarations for Shield VPN and the floating Top Chrome Bar, full R8 release rules, and a local redacted uncaught exception guard (`OsCrashGuard`).
- **Fixed Factory Reset Vault Wipe:** Factory Reset now deletes the actual `zip_vault/` directory, custom wallpaper, crash logs, and temporary files cleanly.
- **Unlimited Ria Docs Knowledge:** Ria has full offline and online access to these docs (plus any newer patched docs delivered through delta updates) to guide you step-by-step.

---

## 2. Complete Features List

### Core OS Shell & Launcher
- **Home-as-Recents:** Home displays only your active/pinned recent apps (both built-in utilities and launched device apps) with dynamic slot limits, RAM usage bar, and long-press Pin/Unpin/Remove.
- **All Apps Drawer (Swipe Left):** Lists all 12 built-in utilities, installed web apps (ZIP containing `index.html`/CSS/JS), and real installed Android device apps with cached icons and **App Groups**.
- **Top Chrome Bar & Control Shade:** Full-width Experiment OS chrome wrapping launched device apps (`←` Back, live clock, unread badge, emerald Control Shade pull-down handle, VPN/Lock/Privacy score, battery %, `⌂` Home, 1-tap collapse to compact floating pill). The Control Shade is dismissed **only by dragging upward**.
- **Custom Keyboard (`ExperimentOsImeService`):** Adaptive phone & tablet keyboard designed so landscape tablet layouts do not swallow 2/3 of the screen, with optional number row and haptic feedback.
- **Start at Boot (`ExperimentOsBootReceiver`):** Restores Experiment OS automatically after device restart when enabled.
- **Safe Exit & Factory Reset:** Settings → Launcher & Root includes one-tap permission revocation, service shutdown, Factory Reset, and Uninstall helpers so you are never trapped when Experiment OS is set as your default Home Launcher.

### Built-In Utilities (12 Apps)
1. **Calculator** — Standard & scientific expression evaluator with history.
2. **Notes** — AES-256-GCM encrypted notes with pinning and tags.
3. **File Vault** — ZIP-compressed encrypted storage organized into `/Photos`, `/Documents`, `/Audio`, plus arbitrary folder import.
4. **Sheets** — Formula spreadsheet editor with CSV export.
5. **Docs** — Distraction-free encrypted document writer.
6. **Camera** — Private CameraX capture directly into encrypted vault storage.
7. **Gallery** — Encrypted media viewer for captured and imported photos.
8. **Photo Lab** — Offline brightness, contrast, saturation, rotation, and preset filters with empty-state gallery picker and ZIP Vault export.
9. **Voice Memo** — Offline audio recorder storing encrypted recordings under `/Audio` with in-app playback.
10. **Shield Web** — Private WebView browser with tracker blocking, HTTPS-only mode, DNT/GPC headers, 3rd-party cookie toggle, and JavaScript toggle.
11. **Terminal** — Built-in OS command shell (safe, sandboxed, no root execution) with system status, vault commands, and Termux detection.
12. **Settings** — Privacy Dashboard, Theme Studio, Custom Wallpaper, Live Widgets, Storage & Battery Analyzer, Security & Per-App PIN Lock, Keyboard/Accessibility automation, Web App & File Importer, Portable `.eosbak.zip` Backups, Sequential Delta Updates, Launcher & Root / Factory Reset.

### Ria Hybrid Assistant
- **Instant Offline Commands:** Opens apps, adjusts themes/dark mode, toggles Shield VPN, opens radio panels, creates encrypted notes, runs calculations, launches Terminal commands, dials/texts saved contacts (zero-permission intents), clears recents, locks screen, and **answers questions directly from Experiment OS Docs**.
- **Optional Cloud AI:** Routes general research questions to Firebase AI Logic (keyless) or Gemma 4 31B (when `GEMINI_API_KEY` is configured in Secrets), completely blocked when **Ria Offline-Only** is turned on.

---

## 3. Working Principles

### Privacy-First & Offline-By-Default
- All notes, docs, sheets, voice memos, photos, and vault entries are stored locally inside the app's private storage and encrypted with AES-256-GCM using Android Keystore hardware-backed keys (when available).
- No tracking SDKs, no ad networks, no telemetry uploads, and zero hardcoded API keys.
- Broad storage permissions (`READ_MEDIA_IMAGES`, `READ_EXTERNAL_STORAGE`) are avoided in favor of the Android Photo Picker and Storage Access Framework (SAF).
- Firestore security rules stay strictly server-side on Firebase and are never shipped in the APK.

### How Sequential Delta Updates Work
1. **Check Pending Updates:** Experiment OS queries `os_updates` for every release where `versionCode > installedVersionCode`, sorted **ascending (oldest → newest)** (up to 20 skipped versions at once).
2. **Chunked ZIP Support (> 1 MB):** Because Firestore limits single documents to 1 MiB, updates larger than 1 MB are compressed into a `.zip` file, split into Base64 chunks (`<= 750 KB` each), and stored under `os_updates/{updateId}/chunks/{chunkIndex}`.
3. **Sequential Application:** Suppose you are on `1.5.0` (`150`) and the latest release is `2.0.0` (`200`). Experiment OS applies `1.6.0` → `1.7.0` → `2.0.0` strictly one by one:
   - Downloads chunks (if `chunkCount > 0`) into a temporary staging `.zip`.
   - Verifies the **SHA-256 checksum** (rejects corrupt or tampered downloads).
   - Extracts safely with **Zip-Slip path traversal protection** into `filesDir/os_patches/v{versionCode}/`.
   - Applies updated docs (`docs.md` for Ria), tracker blocklists (`blocklist.txt`), and feature manifest (`patch_manifest.json`).
   - Records the version in `appliedPatchVersions` and `installedVersionCode`, then deletes the temporary `.zip`.
   - If a patch fails, stops cleanly at the last working version without corrupting earlier patches.
4. **Full APK Upgrades vs Delta Patches:** For Android platform security, compiled Kotlin/Compose binary code cannot be dynamically loaded at runtime. Delta ZIP patches safely deliver **new docs, Ria knowledge, tracker blocklists, configuration flags, and web/feature metadata**. Major native UI or permission changes still install via a rebuilt APK.

### Adaptive Multi-Device Design
- Automatically adapts layout density, keyboard height, touch targets (48dp minimum), and controls between compact phones, foldables, and landscape tablets.
- Optional hardware capabilities (Camera, Microphone, Accessibility, VPN, Biometrics, Install Packages) degrade gracefully without crashing on devices that lack them.

---

## 4. How to Use Key Features

### Global Search
1. Tap the **Search** icon inside the Home Ria bar.
2. Type any app name, note title, document, spreadsheet, web app, or vault filename.
3. Tap a result to open it immediately (locked apps prompt for your PIN first).

### Per-App Privacy Lock (PIN)
1. Open **Settings → Security & Contacts**.
2. Set a **Screen Lock PIN** first (if not already set).
3. Toggle the lock switch next to any utility you want protected behind your PIN.

### Encrypted Portable Backup (`.eosbak.zip`)
1. Open **Settings → Cloud, Updates & Backup**.
2. Enter a strong passphrase (remember it — it cannot be recovered).
3. Tap **Export ZIP** to save `.eosbak.zip` anywhere on your device or SD card.
4. To restore on another device, pick that file using **Import ZIP** and enter the same passphrase.

### Custom Home Wallpaper & Live Widgets
1. Open **Settings → Theme Studio**.
2. Tap **Pick Wallpaper** to choose an image from your gallery and slide **Wallpaper Dim** for crisp icon contrast.
3. Toggle **RAM Widget**, **VPN Widget**, or **Quick Counters** on/off anytime.

### Installing Web Apps (`.zip`)
1. Prepare a `.zip` file containing `index.html`, CSS, and JS files (including frameworks like React/Vue/static builds).
2. Open **Settings → Imports** and choose **Import Web App (.zip)**.
3. Launch the installed web app directly from **All Apps**.

### Using Ria with Full Docs Help
Ask Ria naturally in the Home bar, for example:
- `"how do delta updates work"`
- `"how to backup zip"`
- `"what's new in 2.0"`
- `"how to factory reset"`
- `"how to lock apps with pin"`
- `"how to use terminal"`
- `"help"` for instant offline commands

### Checking & Installing Sequential Delta Updates
1. Open **Settings → Cloud, Updates & Backup**.
2. Tap **Check Updates** to fetch all skipped versions oldest → newest.
3. Review the pending patch list and tap **Install Delta Updates** to apply each version in order and auto-clean temporary files.

### Safe Exit / Factory Reset / Uninstall
1. Open **Settings → Launcher & Root**.
2. Tap **Restore Default Home** to switch back to your phone's original launcher.
3. Tap **Revoke Permissions & Stop Services**, or **Factory Reset OS** to securely wipe the encrypted `zip_vault/`, wallpaper, notes, settings, and AES keystore key before uninstalling.

---

## 5. Building the APK (NanoIDE or Android Studio)

1. Open the exported project ZIP (or cloned GitHub repository) in **NanoIDE** or **Android Studio**.
2. Ensure JDK 17 or 21 is selected and `debug.keystore` exists (or decode `debug.keystore.base64` with `base64 -d debug.keystore.base64 > debug.keystore`).
3. Run Gradle build:
   ```bash
   ./gradlew :app:assembleDebug
   ```
4. The compiled APK is saved at:
   ```
   app/build/outputs/apk/debug/app-debug.apk
   ```
5. Upload that single APK file to **GitHub → Releases → Create a new release** so users can download it without hitting 404 errors.

### Publishing a Chunked Delta Update to Firestore (> 1 MB)
1. Bundle updated `patch_manifest.json`, `docs.md`, and/or `blocklist.txt` into a `.zip` file.
2. Compute its SHA-256 checksum (`sha256sum patch.zip`).
3. Split the raw ZIP bytes into chunks of `500 KB` (which encodes to `~667 KB` Base64, safely below Firestore's 1 MiB document limit).
4. Upload each chunk using the Firebase Admin SDK to `os_updates/{updateId}/chunks/{index}` with fields:
   - `index` (int, starting at `0`)
   - `totalChunks` (int)
   - `dataBase64` (string)
5. Create the parent document `os_updates/{updateId}` with:
   - `versionName` (string, e.g. `"Experiment OS 2.1.0"`)
   - `versionCode` (int, e.g. `210`)
   - `channel` (string, e.g. `"stable"`)
   - `changelog` (string)
   - `isDelta` (bool, `true`)
   - `baseVersionCode` (int, e.g. `200`)
   - `isZipped` (bool, `true`)
   - `chunkCount` (int)
   - `payloadSizeBytes` (int)
   - `sha256` (string)
   - `downloadUrl` (string, optional fallback URL for full binary APK updates)

---

## 6. Troubleshooting

- **Download shows `.html` or HTTP 404:** The APK binary was not uploaded to GitHub Pages or Releases. Upload your built `app-debug.apk` under **GitHub → Releases** and point your download link there.
- **Update check fails offline:** Experiment OS works 100% offline; connect to mobile data or Wi-Fi to check `os_updates` or apply delta patches.
- **Camera or Voice Memo fails:** Grant Camera / Microphone permission when prompted, or verify the device has a working camera/mic hardware module.
- **Control Shade won't close:** Drag **upward** from the bottom edge of the Control Shade (by design, there is no close button inside the Shade).
