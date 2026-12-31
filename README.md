<div align="center">

<img src="https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/svg/1f1e9-1f1ea.svg" width="18" alt="DE"> <b>Deutsch</b> &nbsp;·&nbsp; <img src="https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/svg/1f1ec-1f1e7.svg" width="18" alt="GB"> <a href="README.en.md">English</a>

<img src="docs/icon.png" width="112" alt="Gimbo Auth">

# Gimbo Auth

**Zwei-Faktor-Codes für Android: verschlüsselt, offline, ohne Konto.**

Für GitHub, Google, Microsoft, die Bank und alles mit „Authenticator-App“ · Sicherung lokal oder in deine Cloud · kostenlos, ohne Werbung und Tracking

![Version](https://img.shields.io/github/v/release/Hiarni/Gimbo-Auth?label=Version&color=5b6cff)
![Android](https://img.shields.io/badge/Android-8%2B-3ddc84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack_Compose-7f52ff?logo=kotlin&logoColor=white)
![Lizenz](https://img.shields.io/badge/Lizenz-GPL--3.0-f5a623)

[**APK herunterladen**](../../releases/latest) · [**Alle Versionen**](../../releases) · [**Änderungen**](CHANGELOG.md)

<sub>Android ab 8 · Deutsch und Englisch · 4,8 MB</sub>

</div>

<p align="center"><img src="docs/app.png" width="900" alt="Übersicht als Liste und Kacheln, Bearbeiten, Sperre"></p>

## Highlights

- **Dein Tresor geht nie ins Netz.** Codes entstehen offline auf dem Handy; die Schlüssel verlassen es nur als verschlüsselte Sicherung, die du selbst speicherst.
- **Fingerabdruck, Gesicht, PIN oder Passwort.** Zur PIN gibt der Fingerabdruck einen Schlüssel im Sicherheitschip frei, kein bloßes „ja/nein“.
- **Sicherung in deine Cloud.** Nach jeder Änderung automatisch in Drive, OneDrive, Nextcloud, Dropbox oder lokal, mit eigenem Passwort verschlüsselt.
- **Über 3.200 Logos offline**, automatisch erkannt. Liste, kompakt oder Kacheln in drei Größen, eigene Farben, Symbole und Bilder.
- **Null Akku im Hintergrund.** Kein Dienst, kein Autostart, keine Benachrichtigung.
- **Signierte Updates mit einem Tipp**, samt Changelog in der App.

## Schnellstart

1. `Gimbo-Auth-….apk` aus [Releases](../../releases/latest) am Handy öffnen und installieren. Spätere Updates kommen direkt in der App.
2. Beim ersten Start **PIN** (empfohlen), **Fingerabdruck oder Gesicht**, **Passwort** oder **ohne Sperre** wählen.
3. Beim Dienst die Zwei-Faktor-Anmeldung einschalten, **+** › **QR-Code scannen**. Danach in den Einstellungen ein Sicherungs-Passwort festlegen und sichern.

**Umzug von Google Authenticator:** dort *Konten übertragen › Konten exportieren* und den QR-Code scannen. Bei vielen Konten zeigt Google mehrere Codes: alle nacheinander scannen, Gimbo Auth sagt nach jedem, der wievielte es war.

**Umzug von anderen Apps:** dort die Konten in eine Datei exportieren und in Gimbo Auth über *+ › Sicherung oder Export laden* öffnen. Aegis und 2FAS gehen auch mit Passwort; Bitwarden, Ente und Proton bitte ohne Passwort exportieren und die Datei danach löschen. Microsoft Authenticator und Authy haben keinen Export: Unter *+ › Von anderer App umziehen* führt Gimbo Auth Dienst für Dienst durch das neue Einrichten, öffnet die passende Sicherheitsseite und hakt ab, was schon da ist.

**Einrichten am selben Handy:** Zeigt ein Dienst statt des QR-Codes einen Einrichtungs-Link (`otpauth://`), öffnet Gimbo Auth ihn direkt. Gespeichert wird erst, wenn du zustimmst.

<p align="center"><img src="docs/umzug.png" width="900" alt="Willkommen, Konto hinzufügen, Umzugshilfe, Umzug von Microsoft Dienst für Dienst"></p>

> Play Protect warnt: *Trotzdem installieren*. Gimbo Auth kommt nicht aus dem Play Store; die APK ist mit dem Gimbo-Schlüssel signiert.

## Funktionen

| Bereich | Was es tut |
|---|---|
| **Hinzufügen** | QR-Code per Kamera (mit Licht) oder aus einem Bild, Einrichtungs-Link (`otpauth://`), Schlüssel von Hand, Export aus Google Authenticator |
| **Codes** | TOTP und HOTP, SHA-1/256/512, 6 bis 10 Stellen; Tippen kopiert; in den letzten 5 Sekunden steht der nächste Code darunter (abschaltbar); auf Wunsch verborgen bis zum Antippen |
| **Übersicht** | Liste, kompakt oder Kacheln in drei Größen; eigene Reihenfolge durch Ziehen, A–Z oder häufig genutzt; Gruppen und Suche; Kontoname ausblendbar |
| **Langer Druck** | Code kopieren, bearbeiten, oben halten oder löschen; Gelöschtes holt *Rückgängig* gleich danach zurück |
| **Aussehen** | Logo automatisch, gesucht oder von der Website des Dienstes; sonst Farbe, Symbol, Emoji oder eigenes Bild; fehlende Logos neuer Konten auf Wunsch automatisch laden; hell, dunkel oder wie das Handy |
| **Quer und Tablet** | Codes in mehreren Spalten, Seiten mittig, Abstand zu Notch und Kamera-Loch |
| **Bedienungshilfen** | Mit TalkBack und großer Schrift bedienbar |
| **Sperre** | PIN, Passwort, Fingerabdruck oder Handy-Sperre (auch Gesicht); sperrt sofort oder nach bis zu 15 Minuten |
| **Sicherung** | Jetzt oder nach jeder Änderung, lokal oder in jede Cloud-App; die Einstellungen zeigen, wann zuletzt gesichert wurde und ob es geklappt hat; Wiederherstellen ohne Doppelte |
| **Umzugshilfe** | Schritt für Schritt von Google, Microsoft, Authy, Aegis, 2FAS, Bitwarden, Proton und Ente |
| **Import** | Gimbo-Auth-Sicherung, Google Authenticator, Aegis und 2FAS (auch mit Passwort), Bitwarden, Ente, Proton, otpauth-Listen |
| **Updates** | Suche beim Öffnen, höchstens alle 3 Stunden und abschaltbar, oder von Hand; zeigt vorher, was neu ist; der ganze Changelog steht in den Einstellungen |

<p align="center"><img src="docs/mehr.png" width="900" alt="Nächster Code kurz vor Ablauf, Anordnen, Einstellungen zu Darstellung und Sicherung"></p>

<p align="center"><img src="docs/quer.png" width="900" alt="Übersicht auf dem Tablet und auf dem Handy quer, beide mehrspaltig"></p>

## Was geht, was nicht

- **Geht:** jeder Dienst, der einen QR-Code für eine „Authenticator-App“ anbietet.
- **Geht nicht:** Bestätigen per Tipp (z. B. „Anmeldung genehmigen“ bei Microsoft) und Steam Guard; dafür braucht es die App des Anbieters.
- **Sicherungs-Passwort vergessen** heißt Sicherung verloren. Die Android-Cloud-Sicherung ist bewusst aus: aufs neue Handy kommen die Konten nur über deine Sicherungsdatei.
- **Die Handy-Sperre** schützt vor anderen am entsperrten Handy; am stärksten ist die eigene PIN mit Fingerabdruck.
- **Tresor nicht lesbar**, etwa weil der Schlüssel im Sicherheitschip nicht mehr passt: Gimbo Auth bietet einen neuen Versuch oder einen Neubeginn an; danach lädst du deine Sicherung.
- **Eigene Bilder** als PNG, JPG, WebP, ICO oder GIF, nicht als SVG.

## Darauf ist Verlass

Deine Codes hängen nur an Uhrzeit und Schlüssel: Es gibt keinen Server, der ausfallen oder mitlesen kann.

- Alle Konten AES-256-GCM-verschlüsselt, der Schlüssel im Sicherheitschip. Die PIN (PBKDF2, 120.000 Runden) ist zusätzlich an den Chip gebunden und lässt sich darum nicht am PC durchprobieren; ab dem 5. Fehlversuch wächst die Wartezeit.
- Fingerabdruck nur über sichere Sensoren; kommt am Handy ein neuer dazu, schaltet sich das Entsperren per Finger ab.
- Bildschirmfotos sind gesperrt, bis du sie in den Einstellungen erlaubst, und die App-Übersicht des Handys zeigt keine Codes; kopierte Codes sind als vertraulich markiert und nach 60 Sekunden wieder aus der Zwischenablage.
- Sicherungen mit eigenem Passwort (PBKDF2, 310.000 Runden); eine veränderte Datei wird abgelehnt.
- Updates werden nur installiert, wenn Gimbo-Signatur und Prüfsumme passen.
- Die App spricht nur mit GitHub (Update-Suche, abschaltbar) und, wenn du ein Logo laden lässt, mit der Website dieses Dienstes. Seiten aus der Umzugshilfe öffnen sich im Browser. Konten, Schlüssel und Codes gehen nie ins Netz.

<p align="center"><img src="docs/sicher.png" width="900" alt="Sperre einstellen, Handy-Sperre, Updates mit Changelog, Open-Source-Lizenzen"></p>

<p align="center"><img src="docs/banner.png" width="760" alt="Gimbo Auth"></p>

## Lizenz

[GPL-3.0](LICENSE), ohne Gewähr: Wer Gimbo Auth verändert weitergibt, muss den Quellcode unter derselben Lizenz offenlegen. Enthält AndroidX, Jetpack Compose und CameraX von Google sowie ZXing (Apache-2.0) und Logos von [Simple Icons](https://simpleicons.org) (CC0), deren Bedingungen gelten. Markennamen und Logos gehören ihren Inhabern und dienen nur zum Wiedererkennen der eigenen Konten. In der App zeigt *Einstellungen › Open-Source-Lizenzen* alle Bibliotheken und die vollen Lizenztexte, auch offline. Nur für eigene Konten oder mit Erlaubnis verwenden.

## Bauen

JDK 21 oder neuer und Android SDK (Pfad in `android/local.properties`):

```powershell
cd android; ./gradlew testDebugUnitTest assembleRelease
```

README-Bilder: `./gradlew :app:recordPaparazziDebug --tests '*PhoneShots*'`.

---

<div align="center"><sub>Entwickelt von <a href="https://github.com/Hiarni">Hiarni</a> · <a href="LICENSE">GPL-3.0</a></sub></div>
