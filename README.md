# Experiment OS

**Experiment OS** is a privacy-first Android OS shell and Home Screen Launcher built for phones and tablets (Android 7.0+). It runs 100% offline by default with hardware-backed AES-256-GCM encryption, tracker blocking, encrypted ZIP vault storage, adaptive phone/tablet layouts, and optional incremental cloud updates.

---

## Download & Install

1. Open the official download page or the **Releases** tab on this repository.
2. Download the latest **`Experiment-OS-latest.apk`**.
3. Open the file on your Android phone or tablet, allow installation from your browser/Files app if prompted, and tap **Install**.

> **Updating from an older build:** Android requires the same signing signature to update in place. If you ever see *"App not installed as package conflicts with an existing package"*, export your backup first (**Settings → Updates & Backup → Export ZIP**), uninstall the previous build once, install the latest release, and restore your `.eosbak.zip` backup.

---

## What's New in 2.0.1

- **Visible Home Version Pill:** Compact `v2.0.1` badge next to the Home date for instant release confirmation.
- **Clean Production Start:** No demo notes, sample photos, mock privacy events, or seeded startup notifications. First launch starts clean with quick-start hints for **Terminal**, **Notes**, **All Apps**, and **Shield VPN**.
- **Sequential Incremental Updates:** Automatically detects skipped releases and applies delta updates strictly from oldest to newest with checksum verification and safe rollback.
- **Global Search:** Search across built-in utilities, installed Android apps, installed web apps, notes, docs, spreadsheets, and vault files.
- **Encrypted Portable Backups (`.eosbak.zip`):** Passphrase-encrypted export and restore using PBKDF2-HMAC-SHA256 + AES-256-GCM.
- **Storage & Battery Analyzer:** Live device storage usage, OS footprint breakdown, one-tap cache cleanup, battery diagnostics, and redacted local crash history.
- **Per-App PIN Lock:** Lock any utility, web app, or external app behind your Experiment OS PIN.
- **Custom Home Wallpaper & Live Widgets:** Gallery wallpaper picker with dimming slider and toggleable RAM, VPN, and quick-counter widgets.
- **Ria Docs Knowledge:** Ria can answer questions about Experiment OS features, workflows, and troubleshooting both offline and online.

---

## Key Features

### OS Shell & Launcher
- **Home-as-Recents:** Keeps Home focused on active and pinned apps (built-in and launched device apps) with RAM budgeting and long-press pin/remove controls.
- **All Apps Drawer (Swipe Left):** Houses all 12 built-in utilities, installed web apps, and device apps with real icons and customizable **App Groups**.
- **Full-Width Top Chrome Bar & Control Shade:** Wraps launched apps with Back, clock, unread badge, emerald Shade pull-down handle, privacy score, battery %, and Home controls. Drag **upward** to close the Control Shade.
- **Custom Keyboard (`Experiment Keys`):** Adaptive layout engineered for phones and landscape tablets, with optional number row and haptic feedback.
- **Start at Boot & Safe Exit:** Optional launch on boot, plus one-tap **Restore Default Home**, permission revocation, service shutdown, and **Factory Reset** in **Settings → Launcher & Root**.

### Built-In Utilities (12)
- **Calculator** — Standard and scientific calculations with history.
- **Notes** — AES-256 encrypted notes with tags and pinning.
- **File Vault** — ZIP-compressed encrypted storage (`/Photos`, `/Documents`, `/Audio`).
- **Sheets** — Formula spreadsheets with CSV export.
- **Docs** — Distraction-free encrypted document editor.
- **Camera** — Private CameraX capture directly to encrypted storage.
- **Gallery** — Encrypted media viewer.
- **Photo Lab** — Offline color, rotation, and preset editor with ZIP Vault export.
- **Voice Memo** — Offline audio recorder saved to encrypted `/Audio` with playback.
- **Shield Web** — Private browser with tracker blocking, HTTPS-only mode, DNT/GPC headers, cookie controls, and JS toggle.
- **Terminal** — Sandboxed OS shell with diagnostics and vault utilities.
- **Settings** — Privacy Dashboard, Theme Studio, Storage & Battery Analyzer, Security & PIN Lock, Imports, Updates & Backup, and Launcher & Root controls.

### Ria Hybrid Assistant
- **Instant Offline Commands:** Launch apps, adjust themes, toggle Shield VPN, open quick radio panels, create notes, calculate expressions, run Terminal commands, dial/text saved contacts, lock the screen, and answer Experiment OS documentation questions offline.
- **Optional Cloud AI:** Supports Firebase AI Logic and optional Gemma 4 31B for open-ended questions (disabled automatically when **Ria Offline-Only** is turned on).

---

## Working Principles

- **Offline-First & Local Encryption:** User content stays on-device and is encrypted with AES-256-GCM backed by Android Keystore when supported.
- **Minimal Permissions:** Uses Android's Photo Picker and Storage Access Framework instead of broad media/storage permissions.
- **No Ads, No Trackers, No Telemetry:** All diagnostics stay strictly local inside the redacted crash viewer.
- **Server-Side Cloud Security:** Optional cloud backup and update verification rules live strictly server-side on Firebase and are never bundled into the APK.
- **Adaptive Multi-Device UX:** Automatically scales layout density, keyboard height, and touch targets for phones, foldables, and tablets.

---

## Quick How-To Guides

- **Global Search:** Tap the search icon in the Home Ria bar to jump directly to apps, notes, docs, sheets, web apps, or vault files.
- **Encrypted Backup & Restore:** Open **Settings → Updates & Backup**, enter a strong passphrase, and tap **Export ZIP** or **Import ZIP**. *(Keep your passphrase safe—it cannot be recovered.)*
- **Per-App PIN Lock:** Set a Screen Lock PIN under **Settings → Security & Contacts**, then toggle protection on individual apps.
- **Custom Wallpaper & Widgets:** Open **Settings → Theme Studio** to pick a gallery photo, tune dim opacity, and toggle live Home widgets.
- **Check Updates:** Open **Settings → Updates & Backup → Check Updates** to view and apply available sequential delta updates (optional; you can keep using your current version anytime).
- **Reset & Uninstall:** Open **Settings → Launcher & Root** to restore your default launcher, stop services, revoke permissions, or securely wipe local data before uninstalling.

---

## Troubleshooting

- **Update conflicts with existing package:** Export your `.eosbak.zip` backup, uninstall the older APK once (different signing key), install the latest release, and restore your backup.
- **Control Shade won't close:** Drag **upward** from the bottom edge of the Shade.
- **Cloud updates unavailable:** Check your internet connection; Experiment OS remains 100% functional offline.
- **Camera or Voice Memo unavailable:** Confirm permissions are granted and the device supports the corresponding hardware.
