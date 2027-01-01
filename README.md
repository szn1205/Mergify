<div align="center">

# 🚀 Mergify

### APK Splits Merger for Android

Turn **APKS, XAPK, and APKM** packages into a single APK, directly on your device.

<sub>Requires Android 10 or higher</sub><br><br>

[![Stars](https://img.shields.io/github/stars/szn0506/Merger-App?style=for-the-badge&label=Stars)](https://github.com/szn0506/Merger-App/stargazers)
[![Downloads](https://img.shields.io/github/downloads/szn0506/Merger-App/total?style=for-the-badge&label=Downloads)](https://github.com/szn0506/Merger-App/releases)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue?style=for-the-badge)](LICENSE)

**[📥 Download](https://github.com/szn0506/Merger-App/releases)** ·
**[✨ Features](#-features)** ·
**[⚙️ How It Works](#️-how-it-works)** ·
**[🔐 Permissions](#-permissions)**


</div>

---

## 📸 Screenshots

<div align="center">
<table>
<tr>
<td align="center"><img src="screenshots/MainActivity.png" width="250" alt="Main"/><br><sub>Main</sub></td>
<td align="center"><img src="screenshots/Logs.png" width="250" alt="Merge Log"/><br><sub>Merge Log</sub></td>
<td align="center"><img src="screenshots/InstalledAppsUI.png" width="250" alt="Installed Apps"/><br><sub>Installed Apps</sub></td>
</tr>
<tr>
<td align="center"><img src="screenshots/AutoActivity.png" width="250" alt="Auto Detect &amp; Install"/><br><sub>Auto Detect &amp; Install</sub></td>
<td align="center"><img src="screenshots/SigningActivity.png" width="250" alt="Signing"/><br><sub>Signing</sub></td>
<td align="center"><img src="screenshots/ProcessingActivity.png" width="250" alt="Processing"/><br><sub>Processing</sub></td>
</tr>
<tr>
<td align="center"><img src="screenshots/SettingsActivity.png" width="250" alt="Settings"/><br><sub>Settings</sub></td>
<td align="center"><img src="screenshots/AppearanceActivity.png" width="250" alt="Appearance"/><br><sub>Appearance</sub></td>
<td align="center"><img src="screenshots/AboutActivity.png" width="250" alt="About"/><br><sub>About</sub></td>
</tr>
</table>
</div>

## ✨ Features

| | |
| --- | --- |
| 📦 **Flexible input**<br>Paste a path, tap the folder button, or extract from an installed app | 🎯 **Auto Detect**<br>Match ABI, DPI, and language splits to your device |
| 🔐 **Signing**<br>V1 to V4 (incl. V3.1) with full keystore management | 📝 **Custom file names**<br>Choose and reorder the parts of the output name |
| 🖥️ **Live log**<br>Terminal-style log with progress, timer, and stop button | 🎨 **Material 3 Expressive**<br>12 accent colors, wallpaper colors, and pure black |

## ⚙️ How It Works

```text
Choose input  →  Select splits  →  Merge  →  Sign (optional)  →  Install / Share
```

After merging you can **browse** to the output, **share** it, view its **details**, or **copy the
log**.

## 🔎 Explore

<details>
<summary><b>📥 Input & installed apps</b></summary>
<br>

- Supports `APKS`, `XAPK`, and `APKM`
- Paste a path, tap the **folder button** to pick a file (Storage Access Framework), or extract from
  installed apps
- Input card shows path validity or name, split count (excluding base), and size
- Installed apps list with search, sorting, and expandable app info

</details>

<details>
<summary><b>🎯 Auto Detect & split selection</b></summary>
<br>

ABI, DPI, and language can each be set to:

| Mode | Behavior |
| --- | --- |
| **From Device** | Use your device's configuration |
| **Custom** | Use the splits you choose |
| **Disabled** | No filtering, use the splits available in the package |

If your custom choices aren't in the package, the fallback option either shows the **split picker**
or **uses the available splits**.

</details>

<details>
<summary><b>📲 Auto Install</b></summary>
<br>

- **Auto Install:** opens Android's package installer after merging
- **Remove Existing App:** requests uninstall of the current app first
- **Delete Output APK:** removes the generated APK after installation (requires Auto Install)

Mergify never installs silently. Android may ask you to confirm.

</details>

<details>
<summary><b>🔐 Signing & keystores</b></summary>
<br>

**Formats:** JKS, PKCS12, JCEKS, BKS, BKS-V1, UBER, BCFKS

- **Generate** with multiple aliases and separate keystore and key passwords
- **Import** and unlock each entry with its own password
- **Edit** names, passwords, and entries, or convert between formats
- **Inspect, export, or delete** any keystore
- **Advanced:** RSA or EC, key size, signature algorithm, certificate info, validity

</details>

<details>
<summary><b>🛠️ Processing & output</b></summary>
<br>

- **Output directory:** leave empty to save next to the input file, or pick a folder
- **Format name:** original name, package name, version name, version code, ABI, DPI, language,
  signing status, signing schemes, timestamp, SDK versions
- **Options:** native library extraction and compression level

</details>

<details>
<summary><b>🎨 Appearance & languages</b></summary>
<br>

- Theme modes including pure black
- Wallpaper colors or 12 preset accent colors
- Material You toggle for tinted backgrounds and cards

English · العربية · Deutsch · Español · Français · हिन्दी · Indonesia · Italiano · 日本語 · 한국어 ·
Bahasa Melayu · Português · Русский · Türkçe · Tiếng Việt · 中文

</details>

## 🔐 Permissions

| Permission | Why |
| --- | --- |
| `READ_EXTERNAL_STORAGE` | Read packages on supported Android versions |
| `MANAGE_EXTERNAL_STORAGE` | Direct path input and output |
| `REQUEST_INSTALL_PACKAGES` | Request APK installation |
| `REQUEST_DELETE_PACKAGES` | Request removal of the existing app |
| `INTERNET` | Check GitHub for updates |

Installed apps are found through package visibility (apps with a launcher activity).
`QUERY_ALL_PACKAGES` is not required.

> [!IMPORTANT]
> If you sign the rebuilt APK with a different key from the original, you need to uninstall the
original app before installing it. Back up your data first.

> [!NOTE]
> Unsigned APKs generally can't be installed on standard Android. Mergify does not include or
require any signature verification bypass.

## ❤️ Open Source Credits

| Project | Used for | License |
| --- | --- | --- |
| [APKEditor](https://github.com/REAndroid/APKEditor) | Split APK merging | Apache 2.0 |
| [ARSCLib](https://github.com/REAndroid/ARSCLib) | Used through APKEditor | Apache 2.0 |
| [ApkSig](https://android.googlesource.com/platform/tools/apksig/) | APK signing | Apache 2.0 |
| [AndroidX AppCompat](https://github.com/androidx/androidx/tree/androidx-main/appcompat) | Compatibility and UI | Apache 2.0 |
| [AndroidX DocumentFile](https://github.com/androidx/androidx/tree/androidx-main/documentfile) | SAF file access | Apache 2.0 |
| [Material Components](https://github.com/material-components/material-components-android) | UI components | Apache 2.0 |
| [Material Symbols](https://fonts.google.com/icons) | Icons | Apache 2.0 |
| [Bouncy Castle](https://github.com/bcgit/bc-java) | Cryptography (`bcprov`, `bcpkix`) | [Bouncy Castle License](https://www.bouncycastle.org/licence.html) (MIT-style) |

## ⚠️ Disclaimer

Mergify is intended for educational, research, interoperability, and APK package management
purposes. You are responsible for having the rights to process any package and for complying with
applicable licenses and laws. Mergify does not distribute third-party APKs or bypass Android
security mechanisms.

## 📄 License

Licensed under the [Apache License 2.0](LICENSE).