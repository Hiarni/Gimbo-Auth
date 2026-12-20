<div align="center">

<img src="https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/svg/1f1e9-1f1ea.svg" width="18" alt="DE"> <a href="CHANGELOG.md">Deutsch</a> &nbsp;·&nbsp; <img src="https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/svg/1f1ec-1f1e7.svg" width="18" alt="GB"> <b>English</b>

<img src="docs/icon.png" width="72" alt="Gimbo Auth">

# Changelog

**All changes in Gimbo Auth, newest version first.**

[README](README.en.md)

</div>

## 0.1.3

- Camera and interface run on newer Android components (fixes from the makers)

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Auth@main/docs/badges/fix-en-3.svg" alt="3 bug fixes – Show list"></picture></summary>

<br>

| Area | What is better now |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Backup-3B82F6?style=flat-square" alt="Backup"></picture> | The automatic backup could become unreadable when locking while the cloud app was still uploading; now only one write runs at a time |
| <picture><img src="https://img.shields.io/badge/Backup-3B82F6?style=flat-square" alt="Backup"></picture> | If the app locked while a new backup password was being set up, the cloud backup could be overwritten with 0 accounts |
| <picture><img src="https://img.shields.io/badge/Copying-10B981?style=flat-square" alt="Copying"></picture> | Clearing the clipboard after 60 seconds also removed what you had copied in other apps meanwhile; now only the code itself goes, even if the app was closed in between |

</details>

## 0.1.2

- New "phone lock": unlock with fingerprint, face or the phone's PIN/pattern, also with the basic face unlock of many phones
- Fingerprint or face can be chosen right on first start, and in the settings without setting a PIN first

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Auth@main/docs/badges/fix-en-1.svg" alt="1 bug fix – Show list"></picture></summary>

<br>

| Area | What is better now |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Start-F59E0B?style=flat-square" alt="Start"></picture> | The welcome text still mentioned "no internet permission"; now it's accurate: your codes never go online |

</details>

## 0.1.1

- The in-app update shows what's new, and the settings hold the whole changelog to expand
- Own picture as a file: PNG, JPG, WebP, ICO or GIF from Downloads, cloud or gallery; logos with a transparent edge are fitted neatly
- App icon: the shield is smaller and centered

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Auth@main/docs/badges/fix-en-2.svg" alt="2 bug fixes – Show list"></picture></summary>

<br>

| Area | What is better now |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Controls-8B5CF6?style=flat-square" alt="Controls"></picture> | All buttons show visible feedback when tapped, also in the dark theme |
| <picture><img src="https://img.shields.io/badge/Editor-EC4899?style=flat-square" alt="Editor"></picture> | The ways to set an icon (automatic, letter, logo, image file) are labeled |

</details>

## 0.1.0

- First version: time and counter codes (TOTP/HOTP) with SHA-1/256/512, add by QR code, picture or manually, also the Google Authenticator export
- Encrypted with AES-256 and the phone's security chip, unlock with fingerprint, PIN or password, auto lock, no screenshots
- Accounts never go online, no background service, zero battery while the app is closed; one-tap updates in the app, only with a Gimbo signature
- Backup with its own password, optionally after every change into a file locally or in the cloud (Drive, OneDrive, Nextcloud …); import from Aegis, 2FAS, Bitwarden
- Overview as list, compact or tiles in three sizes, with groups, search, pinning and own order; over 3,200 logos built in offline and detected automatically, missing ones from the service's website if you want, plus per account a color, icon, emoji or your own picture
