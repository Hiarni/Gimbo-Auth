<div align="center">

<img src="https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/svg/1f1e9-1f1ea.svg" width="18" alt="DE"> <b>Deutsch</b> &nbsp;·&nbsp; <img src="https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/svg/1f1ec-1f1e7.svg" width="18" alt="GB"> <a href="CHANGELOG.en.md">English</a>

<img src="docs/icon.png" width="72" alt="Gimbo Auth">

# Änderungen

**Alle Neuerungen in Gimbo Auth, die neueste Version zuerst.**

[README](README.md)

</div>

## 0.1.3

- Kamera und Oberfläche laufen mit aktuelleren Android-Bausteinen (Fehlerbehebungen der Hersteller)

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Auth@main/docs/badges/fix-de-3.svg" alt="3 Fehlerbehebungen – Liste anzeigen"></picture></summary>

<br>

| Bereich | Was jetzt besser ist |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Sicherung-3B82F6?style=flat-square" alt="Sicherung"></picture> | Die automatische Sicherung konnte beim Sperren unlesbar werden, wenn die Cloud-App gerade noch hochlud; jetzt wird immer nur einmal gleichzeitig geschrieben |
| <picture><img src="https://img.shields.io/badge/Sicherung-3B82F6?style=flat-square" alt="Sicherung"></picture> | Wurde die App gesperrt, während ein neues Sicherungs-Passwort berechnet wurde, konnte die Cloud-Sicherung mit 0 Konten überschrieben werden |
| <picture><img src="https://img.shields.io/badge/Kopieren-10B981?style=flat-square" alt="Kopieren"></picture> | Das Leeren der Zwischenablage nach 60 Sekunden löschte auch, was du inzwischen in anderen Apps kopiert hattest; jetzt verschwindet nur noch der Code selbst, auch wenn die App inzwischen geschlossen wurde |

</details>

## 0.1.2

- Neue Sperre „Handy-Sperre“: entsperren mit Fingerabdruck, Gesicht oder PIN/Muster des Handys, auch mit der einfachen Gesichtserkennung vieler Handys
- Fingerabdruck oder Gesicht gleich beim ersten Start wählbar, und in den Einstellungen auch ohne vorher eine PIN festzulegen

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Auth@main/docs/badges/fix-de-1.svg" alt="1 Fehlerbehebung – Liste anzeigen"></picture></summary>

<br>

| Bereich | Was jetzt besser ist |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Start-F59E0B?style=flat-square" alt="Start"></picture> | Der Willkommens-Text sprach noch von „keiner Internet-Berechtigung“; jetzt stimmt er: deine Codes gehen nie ins Netz |

</details>

## 0.1.1

- Das Update in der App zeigt, was neu ist, und in den Einstellungen steht der ganze Changelog zum Aufklappen
- Eigenes Bild als Datei: PNG, JPG, WebP, ICO oder GIF aus Downloads, Cloud oder Galerie; Logos mit durchsichtigem Rand werden sauber eingepasst
- App-Icon: das Schild ist kleiner und sitzt mittig

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Auth@main/docs/badges/fix-de-2.svg" alt="2 Fehlerbehebungen – Liste anzeigen"></picture></summary>

<br>

| Bereich | Was jetzt besser ist |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Bedienung-8B5CF6?style=flat-square" alt="Bedienung"></picture> | Alle Knöpfe zeigen beim Tippen eine sichtbare Rückmeldung, auch im dunklen Design |
| <picture><img src="https://img.shields.io/badge/Bearbeiten-EC4899?style=flat-square" alt="Bearbeiten"></picture> | Die Wege zum Symbol (Automatisch, Buchstabe, Logo, Bild-Datei) sind beschriftet |

</details>

## 0.1.0

- Erste Version: Zeit- und Zähler-Codes (TOTP/HOTP) mit SHA-1/256/512, hinzufügen per QR-Code, Bild oder von Hand, auch der Export aus Google Authenticator
- Verschlüsselt mit AES-256 und dem Sicherheitschip des Handys, Entsperren per Fingerabdruck, PIN oder Passwort, automatisches Sperren, keine Bildschirmfotos
- Konten gehen nie ins Netz, kein Hintergrunddienst, null Akku bei geschlossener App; Updates mit einem Tipp in der App, nur mit Gimbo-Signatur
- Sicherung mit eigenem Passwort, auf Wunsch nach jeder Änderung automatisch in eine Datei lokal oder in der Cloud (Drive, OneDrive, Nextcloud …); Import aus Aegis, 2FAS, Bitwarden
- Übersicht als Liste, kompakt oder Kacheln in drei Größen, mit Gruppen, Suche, Anheften und eigener Reihenfolge; über 3.200 Logos offline eingebaut und automatisch erkannt, fehlende auf Wunsch von der Website des Dienstes, dazu je Konto Farbe, Symbol, Emoji oder eigenes Bild
