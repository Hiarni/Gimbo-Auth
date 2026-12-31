<div align="center">

<img src="https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/svg/1f1e9-1f1ea.svg" width="18" alt="DE"> <a href="README.md">Deutsch</a> &nbsp;·&nbsp; <img src="https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/svg/1f1ec-1f1e7.svg" width="18" alt="GB"> <b>English</b>

<img src="docs/icon.png" width="112" alt="Gimbo Auth">

# Gimbo Auth

**Two-factor codes for Android: encrypted, offline, no account.**

For GitHub, Google, Microsoft, your bank and anything that asks for an "authenticator app" · backup locally or to your cloud · free, no ads, no tracking

![Version](https://img.shields.io/github/v/release/Hiarni/Gimbo-Auth?label=Version&color=5b6cff)
![Android](https://img.shields.io/badge/Android-8%2B-3ddc84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack_Compose-7f52ff?logo=kotlin&logoColor=white)
![License](https://img.shields.io/badge/License-GPL--3.0-f5a623)

[**Download APK**](../../releases/latest) · [**All versions**](../../releases) · [**Changelog**](CHANGELOG.en.md)

<sub>Android 8 or later · German and English · 4.8 MB</sub>

</div>

<p align="center"><img src="docs/en/app.png" width="900" alt="Overview as list and tiles, editing, lock"></p>

## Highlights

- **Your vault never goes online.** Codes are made offline on the phone; the keys only leave it as an encrypted backup that you save yourself.
- **Fingerprint, face, PIN or password.** With a PIN, the fingerprint releases a key in the security chip, not just a "yes/no".
- **Backup to your cloud.** After every change, automatically to Drive, OneDrive, Nextcloud, Dropbox or locally, encrypted with your own password.
- **Over 3,200 logos offline**, detected automatically. List, compact or tiles in three sizes, your own colors, symbols and pictures.
- **Zero battery in the background.** No service, no autostart, no notification.
- **Signed updates with one tap**, including the changelog in the app.

## Quick start

1. Open `Gimbo-Auth-….apk` from [Releases](../../releases/latest) on your phone and install it. Later updates come right in the app.
2. On first start choose **PIN** (recommended), **fingerprint or face**, **password** or **no lock**.
3. Turn on two-factor sign-in at the service, **+** › **Scan QR code**. Then set a backup password in the settings and make a backup.

**Moving from Google Authenticator:** there choose *Transfer accounts › Export accounts* and scan the QR code. With many accounts Google shows several codes: scan them all, one after another; Gimbo Auth tells you after each one which it was.

**Moving from other apps:** export your accounts to a file there and open it in Gimbo Auth via *+ › Load backup or export*. Aegis and 2FAS also work with a password; please export from Bitwarden, Ente and Proton without a password and delete the file afterwards. Microsoft Authenticator and Authy have no export: under *+ › Move from another app* Gimbo Auth guides you through setting up each service again, opens the right security page and ticks off what is already there.

**Setting up on the same phone:** if a service shows a setup link (`otpauth://`) instead of the QR code, Gimbo Auth opens it directly. Nothing is saved until you agree.

<p align="center"><img src="docs/en/umzug.png" width="900" alt="Welcome, adding an account, moving guide, moving from Microsoft one service at a time"></p>

> If Play Protect warns: *Install anyway*. Gimbo Auth is not from the Play Store; the APK is signed with the Gimbo key.

## Features

| Area | What it does |
|---|---|
| **Adding** | QR code by camera (with light) or from a picture, setup link (`otpauth://`), key by hand, export from Google Authenticator |
| **Codes** | TOTP and HOTP, SHA-1/256/512, 6 to 10 digits; tap copies; in the last 5 seconds the next code shows below (can be turned off); hidden until tapped if you like |
| **Overview** | List, compact or tiles in three sizes; own order by dragging, A–Z or most used; groups and search; account name can be hidden |
| **Long press** | Copy code, edit, pin to top or delete; *Undo* right afterwards brings a deleted account back |
| **Look** | Logo automatic, searched or from the service's website; otherwise color, symbol, emoji or your own picture; load missing logos of new accounts automatically if you like; light, dark or like the phone |
| **Landscape and tablet** | Codes in several columns, pages centered, clear of notch and camera hole |
| **Accessibility** | Usable with TalkBack and large text |
| **Lock** | PIN, password, fingerprint or phone lock (face too); locks at once or after up to 15 minutes |
| **Backup** | Now or after every change, locally or to any cloud app; the settings show when the last backup ran and whether it worked; restore without duplicates |
| **Moving guide** | Step by step from Google, Microsoft, Authy, Aegis, 2FAS, Bitwarden, Proton and Ente |
| **Import** | Gimbo Auth backup, Google Authenticator, Aegis and 2FAS (also with a password), Bitwarden, Ente, Proton, otpauth lists |
| **Updates** | Check when opening, at most every 3 hours and can be turned off, or by hand; shows what is new beforehand; the full changelog is in the settings |

<p align="center"><img src="docs/en/mehr.png" width="900" alt="Next code shortly before expiry, arranging, settings for appearance and backup"></p>

<p align="center"><img src="docs/en/quer.png" width="900" alt="Overview on a tablet and on a phone in landscape, both in several columns"></p>

## What works, what doesn't

- **Works:** every service that offers a QR code for an "authenticator app".
- **Doesn't work:** approving by tap (e.g. "Approve sign-in" at Microsoft) and Steam Guard; those need the provider's own app.
- **A forgotten backup password** means a lost backup. Android's cloud backup is off on purpose: accounts get to a new phone only through your backup file.
- **The phone lock** protects against others at the unlocked phone; strongest is your own PIN with fingerprint.
- **Vault not readable**, for example because the key in the security chip no longer fits: Gimbo Auth offers another try or a fresh start; then you load your backup.
- **Your own pictures** as PNG, JPG, WebP, ICO or GIF, not as SVG.

## What you can rely on

Your codes depend only on the time and the key: there is no server that could fail or listen in.

- All accounts AES-256-GCM encrypted, the key in the security chip. The PIN (PBKDF2, 120,000 rounds) is also bound to the chip, so it can't be tried out on a PC; from the 5th wrong try on, the waiting time grows.
- Fingerprint only through secure sensors; if a new one is added to the phone, unlocking by finger turns itself off.
- Screenshots are blocked until you allow them in the settings, and the phone's recent apps view shows no codes; copied codes are marked as sensitive and leave the clipboard after 60 seconds.
- Backups with your own password (PBKDF2, 310,000 rounds); a changed file is rejected.
- Updates are installed only if the Gimbo signature and the checksum match.
- The app talks only to GitHub (update check, can be turned off) and, if you let it load a logo, to that service's website. Pages from the moving guide open in the browser. Accounts, keys and codes never go online.

<p align="center"><img src="docs/en/sicher.png" width="900" alt="Setting the lock, phone lock, updates with changelog, open-source licenses"></p>

<p align="center"><img src="docs/banner.png" width="760" alt="Gimbo Auth"></p>

## License

[GPL-3.0](LICENSE), without warranty: anyone who passes on a modified Gimbo Auth must publish the source under the same license. Includes AndroidX, Jetpack Compose and CameraX by Google and ZXing (Apache-2.0) and logos from [Simple Icons](https://simpleicons.org) (CC0), whose terms apply. Brand names and logos belong to their owners and are only there to recognize your own accounts. In the app, *Settings › Open-source licenses* shows all libraries and the full license texts, also offline. Use only for your own accounts or with permission.

## Build

JDK 21 or later and the Android SDK (path in `android/local.properties`):

```powershell
cd android; ./gradlew testDebugUnitTest assembleRelease
```

README images: `./gradlew :app:recordPaparazziDebug --tests '*PhoneShots*'`.

---

<div align="center"><sub>Made by <a href="https://github.com/Hiarni">Hiarni</a> · <a href="LICENSE">GPL-3.0</a></sub></div>
