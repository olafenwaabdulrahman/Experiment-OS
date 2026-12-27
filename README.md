# Experiment OS 2.0

A privacy-focused Android OS environment and home screen launcher for phones and tablets.

## How to download a single installable APK (from GitHub)

GitHub stores source code folders and files by default. This repository includes a **GitHub Actions workflow** (`.github/workflows/build-apk.yml`) that automatically builds a single installable APK every time you push/sync updates.

### Option 1: Direct Download from GitHub Releases
1. Sync/push this project to GitHub.
2. Open your repository on GitHub and tap the **Actions** tab.
3. Wait for **Build & Publish Experiment OS APK** to finish (green checkmark).
4. Open the **Releases** section on your repository page and download **`Experiment-OS-latest.apk`** (a single file).
5. Open the file on your Android device, allow installing unknown apps if prompted, and tap **Install**.

### Option 2: Turn on the Public APK Download Website (GitHub Pages)
1. In your GitHub repository, open **Settings → Pages**.
2. Under **Build and deployment**, set **Source** to **Deploy from a branch**.
3. Choose branch **`main`** (or `master`) and folder **`/docs`**, then tap **Save**.
4. Share the generated `https://<your-username>.github.io/<repo-name>/` website link with anyone so they can download the single APK directly.

> **Note:** Make sure your GitHub repository is set to **Public** if you want other people to download the APK without signing into GitHub.
