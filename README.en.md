<div align="center">

<img src="https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/svg/1f1e9-1f1ea.svg" width="18" alt="DE"> <a href="README.md">Deutsch</a> &nbsp;·&nbsp; <img src="https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/svg/1f1ec-1f1e7.svg" width="18" alt="GB"> <b>English</b>

<img src="docs/icon.png" width="112" alt="Gimbo Auth">

# Gimbo Auth

**Two-factor codes for Android: encrypted, offline, no account.**

Codes for GitHub, Google, Microsoft, your bank and anything that asks for an "authenticator app" · backup locally or to your cloud · free, no ads, no tracking

[Download](../../releases/latest) · [Secure](#secure) · [Frugal](#frugal) · [Features](#features) · [Backup](#backup-and-cloud) · [Setup](#setup) · [Build](#build) · [Changelog](CHANGELOG.en.md)

<sub>Android 8 or later · German and English · 4.4 MB</sub>

</div>

<p align="center"><img src="docs/en/app.png" width="900" alt="Overview as list and tiles, editing, lock screen"></p>

## Highlights

- **Your vault never goes online.** Codes are made offline on the phone. Your keys only leave it as an encrypted file that you save yourself. The app only goes online for its own update (can be turned off) and, if you want, for a missing logo.
- **Unlock with fingerprint, face, PIN or password.** With a PIN, the fingerprint releases a key in the security chip, not just a "yes/no". Or simply the phone lock: unlock like the phone itself, face unlock included.
- **Backup to the cloud of your choice.** After every change, automatically into a file in Drive, OneDrive, Nextcloud, Dropbox or locally, encrypted with its own password.
- **Beautiful and customizable.** Over 3,200 logos built in and detected automatically (GitHub, Google, Steam …), entirely offline. List, compact or tiles in three sizes; your own colors, icons, emoji or pictures; groups, pinning, drag to arrange.
- **Zero battery in the background.** No service, no autostart, no notification. It only runs while you look at it.
- **One-tap updates, signed.** Like Gimbo Air, right in the app, only with a valid Gimbo signature and a matching checksum. The card shows what's new, the whole changelog is in the settings. The downloaded file is deleted afterwards.

## Secure

| Protection | How |
|---|---|
| **Encrypted** | All accounts are stored AES-256-GCM encrypted on the phone. The key is never exposed; it lives in the Android keystore (security chip). |
| **PIN or password** | Protected twice: PBKDF2 (120,000 rounds) turns the PIN into a key, which is additionally bound to the security chip. Whoever copies the files can't brute-force the PIN on a PC. From the 5th wrong attempt the waiting time grows (30 s up to 15 min); changing the clock doesn't help. |
| **Fingerprint with PIN** | Only secure sensors (Android class 3, also secure face unlock as on newer Pixels). When a new fingerprint is added to the phone, fingerprint unlock switches itself off; the PIN stays as a fallback. |
| **Phone lock** | Fingerprint, face (also the basic face unlock of many phones) or the phone's PIN/pattern. Protects against others at the unlocked phone; strongest is still your own PIN with fingerprint. |
| **Auto lock** | Right when leaving the app or after 30 s to 15 min. When locked, keys and codes are dropped from the app. |
| **Nothing visible** | No screenshots, and the recent apps view shows no codes (can be turned off). Copied codes are marked as sensitive and leave the clipboard after 60 s (if you were in another app, when you come back; what you copied there stays). Codes can stay hidden until you tap. Protection against overlays that redirect taps. |
| **No network for your data** | Accounts, keys and codes never go online. No Android cloud backup, no Google services, no tracking. The app reads QR codes itself (ZXing); camera pictures are never saved. |
| **Safe updates** | Only over HTTPS from the GitHub releases. Only installed if signed with the Gimbo key and matching the signed checksum; Android also rejects any APK with a foreign signature. So even a taken-over GitHub account can't ship a fake update. |
| **Logos from the web only if you want** | If a logo is missing, the app loads it on a tap (or, if turned on, for new accounts) straight from the service's website, without a third-party icon service. It's stored encrypted in the vault. |
| **Backups** | AES-256-GCM with a separate backup password (PBKDF2, 310,000 rounds, at least 8 characters). A tampered file is detected and rejected. |

## Frugal

An authenticator needs neither network nor background: the code is computed from the time and the key. That's why Gimbo Auth doesn't even ask for battery exemptions, autostart or notifications. It only checks for updates when opened, at most every 3 hours, with a single small request.

- **In the background: nothing.** No service, no alarm, no autostart. Closed, the app uses zero battery.
- **Open: only what's needed.** Codes are computed once per 30 seconds, the list updates once per second. Only the small rings move smoothly, and only while the app is in the foreground. If animations are off on the phone (battery saver, accessibility), everything ticks just once per second.
- **Camera only while scanning**, at 720p instead of full resolution, and only the newest frame is analyzed. It turns off right after a hit.
- **Small:** 4.4 MB including all logos. Logos are loaded only when needed, not all at start.

## Features

| Area | What it does |
|---|---|
| **Adding** | Scan a QR code (with light), QR code from a picture or screenshot, manually with the key. Also the Google Authenticator export (all accounts at once) |
| **Codes** | Time codes (TOTP) and counter codes (HOTP), SHA-1/256/512, 6 to 8 digits, any period. Tap copies. In the last 5 seconds the code turns red and the next one already shows below |
| **Overview** | List, compact or tiles, each small, normal or large. Sort by own order (drag by the handle), A to Z or most used. Groups as filters at the top, search by service, account or group, pin important accounts to the top |
| **Look per account** | Logo matched to the service automatically or searched yourself (over 3,200 brands, offline, brand color as background). If one is missing (e.g. Microsoft, Amazon, banks): load it from the service's website with a tap, or 12 colors, 18 icons, emoji or up to 2 characters, your own picture as a file (PNG, JPG, WebP, ICO, GIF from Downloads, cloud or gallery, no storage permission). Preview with the real code while editing |
| **Appearance** | Light, dark or like the phone. Show the account name or not, hide codes, show the next code |
| **Backup** | Back up now or automatically after every change, locally or to a cloud app. Restore without duplicates |
| **Import** | Gimbo Auth backup, Google Authenticator (QR export), otpauth lists from Aegis, 2FAS, Bitwarden and others |
| **Permissions** | Camera only on the first scan with an explanation (after "Don't ask again" a button leads straight to the settings). "Install apps" only at the first update. No access to storage, contacts or location |

## Backup and cloud

1. Set **Settings › Backup password**. Remember it well: without this password no backup can be opened, not even by us.
2. **Back up now** saves a `.gimboauth` file. Next to the phone storage, the picker lists every cloud app that offers Android storage access (Google Drive, OneDrive, Nextcloud, Dropbox …).
3. **Back up automatically** picks a file once; afterwards Gimbo Auth writes every change into it by itself (collected after 2 seconds). The cloud app does the upload. Merely copying a code does not trigger a backup.
4. **Restore** loads a backup or an export and only adds what's missing.

This way Gimbo Auth itself needs neither internet nor credentials for your cloud.

## Setup

1. Open `Gimbo-Auth-….apk` from [Releases](../../releases/latest) on your phone and install it (the first time, allow installing from this source). Later updates come right in the app.
2. On first start choose a **PIN** (recommended), **fingerprint or face** (phone lock), **password** or **no lock**. With a PIN you can then turn on the **fingerprint**.
3. Turn on two-factor sign-in at the service, **+** › **Scan QR code**, done. Then set a backup password in the settings and create a backup.

**Moving from Google Authenticator:** choose *Transfer accounts › Export accounts* there and scan the QR code with Gimbo Auth; all accounts come at once.

> If Play Protect warns: *Install anyway*. Gimbo Auth is open source and not distributed through the Play Store. The APK is signed with the Gimbo key, and its SHA-256 checksum is in the release notes, also signed with the Gimbo key.

<p align="center"><img src="docs/banner.png" width="760" alt="Gimbo Auth"></p>

## License and legal

- **License:** Gimbo Auth is released under the [MIT License](LICENSE). Using, changing and sharing is allowed as long as the copyright notice is kept. The software is provided without warranty.
- **Third party:** AndroidX, Jetpack Compose and CameraX by Google, and ZXing (all Apache-2.0). Logos from [Simple Icons](https://simpleicons.org) (CC0); only logos without their own license terms are included.
- **Privacy:** No telemetry, no account. Your accounts stay on your phone, except the backups you save yourself. Network connections only go to GitHub (update check, can be turned off) and to a service's website when you have a logo loaded from there.
- **Brand names and logos** belong to their owners. They only help you recognize your own accounts and imply no affiliation with or endorsement by the brands.

## Build

JDK 17 and Android SDK (path in `android/local.properties`):

```powershell
cd android; ./gradlew testDebugUnitTest assembleRelease
```

Output: `android/app/build/outputs/apk/release/app-release.apk`. The README pictures are made with `./gradlew :app:recordPaparazziDebug --tests '*PhoneShots*'`.

---

<div align="center"><sub>Made by <a href="https://github.com/Hiarni">Hiarni</a> · <a href="LICENSE">MIT License</a></sub></div>
