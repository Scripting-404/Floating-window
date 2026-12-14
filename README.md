<div align="center">

<img src="docs/banner.svg" alt="Floating Window banner" width="100%">

[![Build APK](https://github.com/Scripting-404/Floating-window/actions/workflows/build.yml/badge.svg)](https://github.com/Scripting-404/Floating-window/actions/workflows/build.yml)
![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Java](https://img.shields.io/badge/Java-17-ED8B00?logo=openjdk&logoColor=white)
![Author](https://img.shields.io/badge/Created%20by-Kafana-0F6CBD)

**[⬇️ Download APK](https://github.com/Scripting-404/Floating-window/releases/tag/latest)** · **[🐞 Report a Bug](https://github.com/Scripting-404/Floating-window/issues)**

</div>

---

## 📱 About

**Floating Window** brings a desktop-style taskbar and Start menu to Android. Apps open as **freeform windows** that you can move and resize.

<div align="center">
<img src="docs/preview.svg" alt="Illustration of the taskbar and floating windows" width="90%">
<br><sub>Illustration, not an actual screenshot</sub>
</div>

## ✨ Features

| | Feature | Description |
|---|---|---|
| 🧭 | **Taskbar** | Centered or left-aligned icons, clock and date, can be hidden |
| 🪟 | **Start menu** | Movable and resizable window that stays open when you tap outside it |
| 🔍 | **Search and pin** | Quick search, *Pinned* and *All apps* tabs, long-press to pin |
| 📐 | **Window sizes** | Standard, large, full screen, left or right half, phone size |
| 🎨 | **Themes** | Auto, dark or light, with background blur on supported Android 12+ devices |
| 👥 | **App clones** | Work and clone profiles; hidden clones through Shizuku or Root |
| 📌 | **Always on top** | Keeps app windows in front (Android 14+ with Shizuku or Root) |
| 🔄 | **Auto restore** | Starts again after reboot and restores the taskbar if the system removes it |

## ✅ Requirements

- Android 8.0 or newer
- **Freeform windows** and **Force activities to be resizable** enabled in Developer options
- Optional: [Shizuku](https://shizuku.rikka.app) or Root for advanced features

## 🚀 Getting Started

1. Download the APK from [Releases](https://github.com/Scripting-404/Floating-window/releases/tag/latest) and install it.
2. Open the app and grant the permission to display over other apps.
3. Enable freeform windows, then restart your device if needed.
4. Start the taskbar and open any app from the Start menu.

To let the app enable freeform settings itself, run this once from a computer:

```bash
adb shell pm grant com.scripting404.floatingwindow android.permission.WRITE_SECURE_SETTINGS
```

> [!NOTE]
> Freeform behavior varies between manufacturers. While **Always on top** is active, the window's minimize button may not work.

## 🛠️ Build

GitHub Actions builds the APK on every push to `main`.

To build locally (JDK 17 and Android SDK 34):

```bash
./gradlew assembleDebug
```

Upload changes from Termux:

```bash
bash scripts/termux-push.sh "Your commit message"
```

## 👤 Author

<div align="center">

**Created with ❤️ by Kafana**

⭐ If you like this project, give it a star.

</div>
