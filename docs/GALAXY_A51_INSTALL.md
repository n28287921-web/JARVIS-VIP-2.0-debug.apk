# JARVIS VIP 2.0 — Samsung Galaxy A51 Installation & Cloud Build Guide

## Option A: Direct Export from Google AI Studio
1. Open the Settings / Export menu in Google AI Studio.
2. Choose **Generate APK** (or **Export ZIP** / **Push to GitHub**).
3. Download the generated APK file onto your Samsung Galaxy A51.

## Option B: Download Automated Build via GitHub Actions (Android Chrome)
1. Push this project to GitHub using AI Studio's **Push to GitHub** option.
2. Open your repository in **Android Chrome** and tap the **Actions** tab.
3. Tap the latest **JARVIS VIP 2.0 Android APK & Source Builder** workflow run.
4. Scroll to **Artifacts** and tap **JARVIS-VIP-2.0-debug-apk** (and optionally **JARVIS-VIP-2.0-source-zip**).
5. Extract the downloaded artifact ZIP if prompted by Chrome / Samsung My Files to reveal `JARVIS-VIP-2.0-debug.apk`.

## Installing on Samsung Galaxy A51 (Android 10+)
1. Download `JARVIS-VIP-2.0-debug.apk`.
2. Open **Samsung My Files**.
3. Tap **Downloads**.
4. Tap **JARVIS-VIP-2.0-debug.apk**.
5. If Android prompts, tap **Settings** -> toggle **Allow from this source** (My Files) -> go back.
6. Tap **Install**.
7. Open **JARVIS VIP 2.0**.
8. Grant permissions individually inside the **Privacy** tab (Microphone, Camera, Phone, Notifications on Android 13+, and optional Accessibility Service / Voice Access).
