# Quick Switch — NVIDIA SHIELD TV Netflix Button Remapper & Auto-Boot

A tiny (~44 KB), zero-background-service Android TV app that remaps the **NVIDIA SHIELD TV** remote's physical **Netflix button** and adds **Auto-Boot** on restart — **without Button Mapper or any Accessibility service that keeps getting killed by Android TV.**

![Quick Switch TV Settings UI](docs/ui-preview.png)

<details>
<summary>App Picker preview</summary>

![App Picker Dialog](docs/ui-picker.png)

</details>

---

## Why This Exists

Accessibility-based button remappers (like Button Mapper) have to stay alive in the background and fight NVIDIA's hardcoded Netflix button handler (`NvShieldTech`). On the SHIELD's 3 GB RAM, Android TV regularly kills or silently disables Accessibility services during 4K playback or sleep/wake cycles.

**Quick Switch takes a different approach:**
- On NVIDIA SHIELD, `/system/priv-app/NvShieldTech/NvShieldTech.apk` intercepts the physical Netflix button and sends an explicit OS broadcast (`com.netflix.ninja.intent.action.NETFLIX_KEY`) directly to package `com.netflix.ninja` without checking its signature.
- Quick Switch installs as `com.netflix.ninja` with a stateless, manifest-registered `BroadcastReceiver` (`NetflixKeyReceiver`) and a high `versionCode` (`999999999`) so Google Play Store never overwrites it.
- **Zero background service / zero Accessibility service:** Even if you close the UI or Android frees RAM, the OS automatically wakes `NetflixKeyReceiver` in milliseconds whenever you press the Netflix button or reboot the SHIELD.

> **Important Tradeoff:** Because Android only allows one app per package ID (`com.netflix.ninja`), **you cannot have the official Netflix app installed at the same time.** This is for SHIELD users who don't use the official Netflix app. If you ever want Netflix back, simply uninstall Quick Switch and install Netflix from the Play Store.

---

## Features

Open **Quick Switch** from your SHIELD Home screen / Apps row to configure everything with the remote D-pad:

- **Netflix Button Modes:**
  - **Toggle 2 Apps (App A ↔ App B):** Press the Netflix button to flip back and forth between two apps (e.g. Plex/Plezy ↔ YouTube).
  - **Single App:** Always launch one chosen app.
  - **Mute / Unmute Audio:** Turn the Netflix button into a dedicated Mute toggle.
  - **Disabled:** Make the Netflix button do nothing at all.
- **Auto-Boot on SHIELD Restart:** Automatically launch any installed TV app on `BOOT_COMPLETED` (or disable it).
- **No Launcher Replacement Needed:** Keeps your stock Android TV launcher untouched; pressing Home still works normally.

---

## Installation

1. **Uninstall official Netflix** on your SHIELD (if installed).
2. **Download `QuickSwitch.apk`** from the [Releases](https://github.com/Densets/shield-quick-switch/releases) page and sideload it onto your SHIELD (via `adb install QuickSwitch.apk` or a file manager/Downloader app).
3. **Grant `Display over other apps` permission** (required on Android 10/11+ so a broadcast receiver can launch apps):
   - Open **Quick Switch** on your SHIELD and click the yellow **"Permission Required: Display Over Other Apps"** banner at the top (or go to *Settings → Apps → Special app access → Display over other apps → Quick Switch → Allow*).
   - Or via ADB:
     ```bash
     adb shell appops set com.netflix.ninja SYSTEM_ALERT_WINDOW allow
     ```
4. **Optional — Enable 2-App Toggle Mode (`Toggle 2 Apps`):**
   - To detect which app is currently in the foreground, Android TV requires `GET_USAGE_STATS` (Android TV hides this toggle in Settings, so it's a one-time ADB command):
     ```bash
     adb shell appops set com.netflix.ninja GET_USAGE_STATS allow
     ```
   - *(Single App, Mute, Disabled, and Auto-Boot work without this command.)*

---

## Uninstall / Restore Official Netflix

Uninstall **Quick Switch** from *SHIELD Settings → Apps → Quick Switch → Uninstall*, or via ADB:

```bash
adb uninstall com.netflix.ninja
```

Once uninstalled, pressing the Netflix button immediately returns to stock behavior and you can install official Netflix from Google Play Store.

---

## Building from Source

No Android Studio required — only `javac` (JDK 11+), `apktool`, `keytool`, `jarsigner`, `curl`, `unzip`, and `zip`:

```bash
chmod +x build.sh
./build.sh
```

The signed APK is output to `build/QuickSwitch.apk`.

---

## License

[MIT](LICENSE)
