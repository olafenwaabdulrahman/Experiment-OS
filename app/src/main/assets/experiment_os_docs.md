# Experiment OS 2.0.1 — Production Documentation

Experiment OS is a privacy-first Android OS shell and Home Screen Launcher built for phones and tablets (Android 7.0+). It runs 100% offline by default with hardware-backed AES-256-GCM encryption, tracker blocking, encrypted ZIP vault storage, adaptive phone/tablet layouts, and optional incremental cloud updates.

## What's New in 2.0.1
- Visible Home Version Pill: Compact emerald `v2.0.1` badge next to the Home date for instant release confirmation.
- Clean Production Start: Removed all demo notes, sample photos, mock privacy events, and seeded startup notifications. First launch starts clean with quick-start hints for Terminal, Notes, All Apps, and Shield VPN.
- Sequential Incremental Updates: Detects skipped versions and applies delta updates strictly from oldest to newest with checksum verification and safe rollback.
- Global Search: Live search across built-in utilities, installed Android apps, installed web apps, notes, docs, spreadsheets, and vault files.
- Encrypted Portable Backups (`.eosbak.zip`): Passphrase-encrypted export and restore using PBKDF2-HMAC-SHA256 + AES-256-GCM.
- Storage & Battery Analyzer: Live storage usage, OS footprint breakdown, one-tap cache cleanup, battery diagnostics, and redacted local crash history.
- Per-App PIN Lock: Protect any built-in utility, web app, or external app behind your Experiment OS PIN.
- Custom Home Wallpaper & Live Widgets: Gallery wallpaper picker with dimming slider and toggleable RAM, VPN, and quick-counter widgets.
- Unlimited Ria Docs Access: Ria answers questions about Experiment OS features, workflows, and troubleshooting offline and online.

## Core Features
### OS Shell & Launcher
- Home-as-Recents: Shows active and pinned apps (built-in and launched device apps) with RAM budgeting and long-press pin/remove controls.
- All Apps Drawer (Swipe Left): Houses all 12 built-in utilities, installed web apps, and device apps with real icons and App Groups.
- Full-Width Top Chrome Bar & Control Shade: Wraps launched apps with Back, clock, unread badge, emerald Shade pull-down handle, privacy score, battery %, and Home controls. Drag upward to close the Control Shade.
- Custom Keyboard (`Experiment Keys`): Adaptive layout for phones and landscape tablets, with optional number row and haptics.
- Start at Boot & Safe Exit: Optional launch on boot, plus Restore Default Home, permission revocation, service shutdown, and Factory Reset in Settings -> Launcher & Root.

### 12 Built-In Utilities
1. Calculator: Standard and scientific evaluator with history.
2. Notes: AES-256 encrypted notes with tags and pinning.
3. File Vault: ZIP-compressed encrypted storage (/Photos, /Documents, /Audio).
4. Sheets: Formula spreadsheets with CSV export.
5. Docs: Distraction-free encrypted document editor.
6. Camera: Private CameraX capture directly to encrypted storage.
7. Gallery: Encrypted media viewer.
8. Photo Lab: Offline color, rotation, and preset editor with ZIP Vault export.
9. Voice Memo: Offline audio recorder saved to encrypted /Audio with playback.
10. Shield Web: Private browser with tracker blocking, HTTPS-only, DNT/GPC, cookie controls, and JS toggle.
11. Terminal: Sandboxed OS shell with diagnostics and vault utilities.
12. Settings: Privacy Dashboard, Theme Studio, Storage & Battery Analyzer, Security & PIN Lock, Imports, Updates & Backup, and Launcher & Root controls.

### Ria Hybrid Assistant
- Instant Offline Commands: Open apps, adjust themes, toggle Shield VPN, open radio panels, create notes, calculate expressions, run Terminal commands, dial/text saved contacts, lock screen, and answer documentation questions offline.
- Optional Cloud AI: Supports Firebase AI Logic and optional Gemma 4 31B for open-ended questions (blocked when Ria Offline-Only is enabled).

## Working Principles
- Offline-First & Local Encryption: User data stays on-device and is encrypted with AES-256-GCM backed by Android Keystore when available.
- Minimal Permissions: Uses Android Photo Picker and Storage Access Framework instead of broad storage permissions.
- No Ads, No Trackers, No Telemetry: Diagnostics stay strictly local.
- Server-Side Cloud Security: Optional cloud backup and update verification rules remain server-side on Firebase and are never shipped in the APK.
- Adaptive Multi-Device UX: Automatically scales layout density, keyboard height, and touch targets for phones, foldables, and tablets.
- Sequential Delta Updates: Optional update checks queue all skipped releases oldest -> newest, verify checksums, extract safely, and clean temporary files without forcing upgrades.

## How-To Guides
- Global Search: Tap the Search icon in the Home Ria bar to jump directly to apps, notes, docs, sheets, web apps, or vault files.
- Encrypted Backup & Restore: Open Settings -> Updates & Backup, enter a strong passphrase, and tap Export ZIP or Import ZIP.
- Per-App PIN Lock: Set a Screen Lock PIN in Settings -> Security & Contacts, then toggle protection on individual apps.
- Custom Wallpaper & Widgets: Open Settings -> Theme Studio to choose a gallery wallpaper, adjust dim opacity, and toggle live Home widgets.
- Check Updates: Open Settings -> Updates & Backup -> Check Updates to view and apply available sequential delta updates.
- Reset & Uninstall: Open Settings -> Launcher & Root to restore your default launcher, stop services, revoke permissions, or securely wipe local data before uninstalling.

## Troubleshooting
- Package conflict when installing update: Android requires the same signing signature for in-place updates. Export your `.eosbak.zip` backup first, uninstall the older build once, install the latest release, and restore your backup.
- Control Shade won't close: Drag upward from the bottom edge of the Shade.
- Cloud updates unavailable: Check internet connectivity; Experiment OS remains 100% functional offline.
- Camera or Voice Memo unavailable: Confirm permissions are granted and hardware is supported.
