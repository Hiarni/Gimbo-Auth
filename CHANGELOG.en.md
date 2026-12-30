<div align="center">

<img src="https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/svg/1f1e9-1f1ea.svg" width="18" alt="DE"> <a href="CHANGELOG.md">Deutsch</a> &nbsp;·&nbsp; <img src="https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/svg/1f1ec-1f1e7.svg" width="18" alt="GB"> <b>English</b>

<img src="docs/icon.png" width="72" alt="Gimbo Auth">

# Changelog

**All changes in Gimbo Auth, newest version first.**

[README](README.en.md)

</div>

## 1.0.1

- Logos of Discord, Coinbase, Epic Games, Ubisoft and many more are drawn correctly

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Auth@main/docs/badges/fix-en-1.svg" alt="1 bug fix – Show list"></picture></summary>

<br>

| Area | What is better now |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Display-14B8A6?style=flat-square" alt="Display"></picture> | About 200 of the built-in logos were distorted, now all have the right shape |

</details>

## 1.0.0

- Moving guide: step by step from Google, Microsoft, Authy, Aegis, 2FAS, Bitwarden, Proton and Ente
- Load files from Aegis and 2FAS directly, also with a password and including groups
- Setup links on your phone open Gimbo Auth directly, nothing is saved until you agree

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Auth@main/docs/badges/fix-en-7.svg" alt="7 bug fixes – Show list"></picture></summary>

<br>

| Area | What is better now |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Lock-6366F1?style=flat-square" alt="Lock"></picture> | Small phones: PIN pad and fingerprint button are no longer cut off at the bottom |
| <picture><img src="https://img.shields.io/badge/Import-10B981?style=flat-square" alt="Import"></picture> | Steam accounts from Bitwarden and Proton are reported instead of hidden, names from Ente without plus signs |
| <picture><img src="https://img.shields.io/badge/Codes-EC4899?style=flat-square" alt="Codes"></picture> | Compact list: the name stays readable next to long codes |
| <picture><img src="https://img.shields.io/badge/Codes-EC4899?style=flat-square" alt="Codes"></picture> | Large text: seconds stay inside the ring, ten-digit codes are fully visible in tiles |
| <picture><img src="https://img.shields.io/badge/Controls-8B5CF6?style=flat-square" alt="Controls"></picture> | Search and list position are kept after editing an account |
| <picture><img src="https://img.shields.io/badge/Controls-8B5CF6?style=flat-square" alt="Controls"></picture> | A new account is visible right away, even if another group is currently selected |
| <picture><img src="https://img.shields.io/badge/Display-14B8A6?style=flat-square" alt="Display"></picture> | Small phones and large text: text no longer disappears behind the buttons, also in landscape |

</details>

## 0.1.9

- Auto-lock, vault and backup hold up even if Android ends the app midway
- Moving from Google Authenticator: a hint when more QR codes are still missing
- Works well with TalkBack and large text

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Auth@main/docs/badges/fix-en-15.svg" alt="15 bug fixes – Show list"></picture></summary>

<br>

| Area | What is better now |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Lock-6366F1?style=flat-square" alt="Lock"></picture> | Also works if Android rebuilds the window, the clock is changed or you leave right after entering the PIN |
| <picture><img src="https://img.shields.io/badge/Lock-6366F1?style=flat-square" alt="Lock"></picture> | The delay while choosing a file also holds if Android removed the window meanwhile |
| <picture><img src="https://img.shields.io/badge/Vault-F59E0B?style=flat-square" alt="Vault"></picture> | An interrupted save or a broken device key no longer costs you accounts, “Start over” keeps every old vault |
| <picture><img src="https://img.shields.io/badge/Backup-3B82F6?style=flat-square" alt="Backup"></picture> | Automatic backup catches up on what wasn't finished when the app closed or the target changed |
| <picture><img src="https://img.shields.io/badge/Import-10B981?style=flat-square" alt="Import"></picture> | Google export with several QR codes: the app tells you which one it was and that more are missing |
| <picture><img src="https://img.shields.io/badge/Import-10B981?style=flat-square" alt="Import"></picture> | Unsupported accounts are reported instead of hidden, lists from JSON and CSV are read correctly |
| <picture><img src="https://img.shields.io/badge/Import-10B981?style=flat-square" alt="Import"></picture> | QR codes in very long screenshots are recognized, and an import no longer closes an open editor |
| <picture><img src="https://img.shields.io/badge/Codes-EC4899?style=flat-square" alt="Codes"></picture> | Long codes are always shown in full, even on large tiles and with large text |
| <picture><img src="https://img.shields.io/badge/Codes-EC4899?style=flat-square" alt="Codes"></picture> | They keep running in split screen and are correct right after returning |
| <picture><img src="https://img.shields.io/badge/Controls-8B5CF6?style=flat-square" alt="Controls"></picture> | TalkBack announces switches with name and state, and what is selected |
| <picture><img src="https://img.shields.io/badge/Controls-8B5CF6?style=flat-square" alt="Controls"></picture> | “Arrange”: the list no longer jumps away when dragging to the top |
| <picture><img src="https://img.shields.io/badge/Controls-8B5CF6?style=flat-square" alt="Controls"></picture> | “Undo” waits until the app is unlocked, and errors under “Advanced” are shown |
| <picture><img src="https://img.shields.io/badge/Controls-8B5CF6?style=flat-square" alt="Controls"></picture> | A to Z sorts umlauts correctly, “Most used” no longer jumps under your finger |
| <picture><img src="https://img.shields.io/badge/Controls-8B5CF6?style=flat-square" alt="Controls"></picture> | No wrong logos for everyday words in names, whole emojis as icons, hints in the settings no longer cut off |
| <picture><img src="https://img.shields.io/badge/Updates-0EA5E9?style=flat-square" alt="Updates"></picture> | After a failed update the app checks again instead of loading the same file once more |

</details>

## 0.1.8

- Arranging is now safe even if something changes meanwhile

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Auth@main/docs/badges/fix-en-1.svg" alt="1 bug fix – Show list"></picture></summary>

<br>

| Area | What is better now |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Controls-8B5CF6?style=flat-square" alt="Controls"></picture> | An account restored or a logo loaded while “Arrange” is open is no longer lost on “Done” |

</details>

## 0.1.7

- Landscape and tablets: codes in several columns, pages centered instead of full width, lock and welcome side by side, save and "+" up in the header
- Content and buttons keep clear of the notch and camera cutout

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Auth@main/docs/badges/fix-en-4.svg" alt="4 bug fixes – Show list"></picture></summary>

<br>

| Area | What is better now |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Lock-6366F1?style=flat-square" alt="Lock"></picture> | In landscape the PIN pad is no longer cut off at the bottom |
| <picture><img src="https://img.shields.io/badge/Lock-6366F1?style=flat-square" alt="Lock"></picture> | If the vault can't be opened once, there is "Try again", and "Start over" sets the old vault aside instead of deleting it |
| <picture><img src="https://img.shields.io/badge/Start-F59E0B?style=flat-square" alt="Start"></picture> | On the welcome page and the empty start page the buttons no longer cover text in landscape |
| <picture><img src="https://img.shields.io/badge/Controls-8B5CF6?style=flat-square" alt="Controls"></picture> | "Add account" and the logo picker scroll in landscape instead of being cut off |

</details>

## 0.1.6

- Gimbo Auth is now under the GPL-3.0: modified versions may only be shared with open source code
- New "Open-source licenses" page in the settings, with all included libraries and the full license texts, also offline

## 0.1.4

- Latest Android components for the fingerprint dialog, camera and interface

## 0.1.3

- Newer Android components for camera and interface

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Auth@main/docs/badges/fix-en-3.svg" alt="3 bug fixes – Show list"></picture></summary>

<br>

| Area | What is better now |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Backup-3B82F6?style=flat-square" alt="Backup"></picture> | The auto backup no longer breaks when locking during an upload |
| <picture><img src="https://img.shields.io/badge/Backup-3B82F6?style=flat-square" alt="Backup"></picture> | Locking while setting the backup password no longer overwrites the backup with 0 accounts |
| <picture><img src="https://img.shields.io/badge/Copying-10B981?style=flat-square" alt="Copying"></picture> | After 60 seconds only the code goes, not what you copied in other apps |

</details>

## 0.1.2

- Phone lock: unlock with fingerprint, face or phone PIN, including basic face unlock
- Fingerprint or face selectable on first start, no PIN needed

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Auth@main/docs/badges/fix-en-1.svg" alt="1 bug fix – Show list"></picture></summary>

<br>

| Area | What is better now |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Start-F59E0B?style=flat-square" alt="Start"></picture> | The welcome text is right again: your codes never go online |

</details>

## 0.1.1

- Updates show what's new; the full changelog is in the settings
- Your own picture from a file (PNG, JPG, WebP, ICO, GIF)
- App icon smaller and centered

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Auth@main/docs/badges/fix-en-2.svg" alt="2 bug fixes – Show list"></picture></summary>

<br>

| Area | What is better now |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Controls-8B5CF6?style=flat-square" alt="Controls"></picture> | All buttons show feedback when tapped, also in the dark theme |
| <picture><img src="https://img.shields.io/badge/Editor-EC4899?style=flat-square" alt="Editor"></picture> | The four ways to pick a symbol are labeled |

</details>

## 0.1.0

- Time and counter codes by QR code, picture or by hand, also from Google Authenticator
- Encrypted in the security chip, unlock by fingerprint, PIN or password
- Offline, no background service; signed updates in the app
- Backup with your own password, also automatically to the cloud; import from Aegis, 2FAS, Bitwarden
- List, compact or tiles, over 3,200 logos offline, your own colors, symbols and pictures
