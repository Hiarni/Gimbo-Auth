<div align="center">

<img src="https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/svg/1f1e9-1f1ea.svg" width="18" alt="DE"> <b>Deutsch</b> &nbsp;·&nbsp; <img src="https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/svg/1f1ec-1f1e7.svg" width="18" alt="GB"> <a href="README.en.md">English</a>

<img src="docs/icon.png" width="112" alt="Gimbo Auth">

# Gimbo Auth

**Zwei-Faktor-Codes für Android: verschlüsselt, offline, ohne Konto.**

Codes für GitHub, Google, Microsoft, Bank und alles mit „Authenticator-App“ · Sicherung lokal oder in deine Cloud · kostenlos, ohne Werbung und Tracking

[Download](../../releases/latest) · [Sicher](#sicher) · [Sparsam](#sparsam) · [Funktionen](#funktionen) · [Sicherung](#sicherung-und-cloud) · [Einrichten](#einrichten) · [Bauen](#bauen) · [Änderungen](CHANGELOG.md)

<sub>Android ab 8 · Deutsch und Englisch · 4,4 MB</sub>

</div>

<p align="center"><img src="docs/app.png" width="900" alt="Übersicht als Liste und Kacheln, Bearbeiten, Sperre"></p>

## Highlights

- **Dein Tresor geht nie ins Netz.** Codes entstehen offline auf dem Handy. Deine Schlüssel verlassen es nur als verschlüsselte Datei, die du selbst speicherst. Ins Internet geht die App nur für ihr eigenes Update (abschaltbar) und, wenn du es willst, für ein fehlendes Logo.
- **Entsperren mit Fingerabdruck, Gesicht, PIN oder Passwort.** Zur PIN gibt der Fingerabdruck einen Schlüssel im Sicherheitschip frei, kein bloßes „ja/nein“. Oder ganz bequem die Handy-Sperre: entsperren wie das Handy selbst, auch mit Gesichtserkennung.
- **Sicherung in die Cloud deiner Wahl.** Nach jeder Änderung automatisch in eine Datei in Drive, OneDrive, Nextcloud, Dropbox oder lokal, mit eigenem Passwort verschlüsselt.
- **Schön und anpassbar.** Über 3.200 Logos eingebaut und automatisch erkannt (GitHub, Google, Steam …), ganz ohne Netz. Liste, kompakt oder Kacheln in drei Größen; eigene Farben, Symbole, Emojis oder Bilder; Gruppen, Anheften, Ziehen zum Anordnen.
- **Null Akku im Hintergrund.** Kein Dienst, kein Autostart, keine Benachrichtigung. Läuft nur, solange du hinschaust.
- **Updates mit einem Tipp, signiert.** Wie bei Gimbo Air direkt in der App, nur mit gültiger Gimbo-Signatur und passender Prüfsumme. Die Karte zeigt, was neu ist, der ganze Changelog steht in den Einstellungen. Die geladene Datei wird danach gelöscht.

## Sicher

| Schutz | Wie |
|---|---|
| **Verschlüsselt** | Alle Konten liegen AES-256-GCM-verschlüsselt auf dem Handy. Der Schlüssel dazu liegt nie offen, sondern im Android-Schlüsselspeicher (Sicherheitschip). |
| **PIN oder Passwort** | Doppelt geschützt: aus der PIN wird mit PBKDF2 (120.000 Runden) ein Schlüssel, und der ist zusätzlich an den Sicherheitschip gebunden. Wer die Dateien kopiert, kann die PIN darum nicht am PC durchprobieren. Ab dem 5. Fehlversuch wächst die Wartezeit (30 s bis 15 min), auch Verstellen der Uhrzeit hilft nicht. |
| **Fingerabdruck zur PIN** | Nur sichere Sensoren (Android-Klasse 3, auch sichere Gesichtserkennung wie bei neueren Pixel). Kommt am Handy ein neuer Fingerabdruck dazu, schaltet sich das Entsperren per Finger von selbst ab; die PIN bleibt als Ersatz. |
| **Handy-Sperre** | Fingerabdruck, Gesicht (auch die einfache Gesichtserkennung vieler Handys) oder PIN/Muster des Handys. Schützt vor anderen am entsperrten Handy; am stärksten bleibt die eigene PIN mit Fingerabdruck. |
| **Automatisch sperren** | Sofort beim Verlassen der App oder nach 30 s bis 15 min. Gesperrt sind Schlüssel und Codes aus der App entfernt. |
| **Nichts sichtbar** | Keine Bildschirmfotos, und die App-Übersicht zeigt keine Codes (abschaltbar). Kopierte Codes sind als vertraulich markiert und verschwinden nach 60 s aus der Zwischenablage (warst du gerade in einer anderen App, beim Zurückkommen; was du dort kopiert hast, bleibt). Codes lassen sich verbergen, bis du tippst. Schutz gegen Overlays, die Tipps umlenken. |
| **Kein Netz für deine Daten** | Konten, Schlüssel und Codes gehen nie ins Internet. Keine Android-Cloud-Sicherung, keine Google-Dienste, kein Tracking. QR-Codes erkennt die App selbst (ZXing), Bilder der Kamera werden nicht gespeichert. |
| **Sichere Updates** | Nur über HTTPS von den GitHub-Releases. Installiert wird nur, was mit dem Gimbo-Schlüssel signiert ist und zur signierten Prüfsumme passt; Android lehnt außerdem jede APK mit fremder Signatur ab. So kann auch ein übernommenes GitHub-Konto kein falsches Update verteilen. |
| **Logos aus dem Netz nur auf Wunsch** | Fehlt ein Logo, lädt die App es auf Knopfdruck (oder, wenn eingeschaltet, für neue Konten) direkt von der Website des Dienstes, ohne fremden Symbol-Dienst. Gespeichert wird es verschlüsselt im Tresor. |
| **Sicherungen** | AES-256-GCM mit eigenem Sicherungs-Passwort (PBKDF2, 310.000 Runden, mindestens 8 Zeichen). Eine veränderte Datei wird erkannt und abgelehnt. |

## Sparsam

Ein Authenticator braucht weder Netz noch Hintergrund: Der Code wird aus Uhrzeit und Schlüssel berechnet. Darum fragt Gimbo Auth gar nicht erst nach Akku-Ausnahmen, Autostart oder Benachrichtigungen. Nach Updates fragt die App nur beim Öffnen, höchstens alle 3 Stunden, mit einer einzigen kleinen Anfrage.

- **Im Hintergrund: nichts.** Kein Dienst, kein Wecker, kein Autostart. Geschlossen verbraucht die App null Akku.
- **Offen: nur das Nötige.** Die Codes werden einmal je 30 Sekunden berechnet, die Liste einmal je Sekunde aktualisiert. Nur die kleinen Ringe laufen flüssig mit, und auch die nur, solange die App im Vordergrund ist. Sind die Animationen am Handy aus (Akkusparmodus, Bedienungshilfen), tickt alles nur noch einmal je Sekunde.
- **Kamera nur beim Scannen**, mit 720p statt voller Auflösung, und es wird immer nur das neueste Bild ausgewertet. Nach dem Treffer geht sie sofort aus.
- **Klein:** 4,4 MB samt aller Logos. Die Logos werden nur bei Bedarf geladen, nicht alle beim Start.

## Funktionen

| Bereich | Was es tut |
|---|---|
| **Hinzufügen** | QR-Code scannen (mit Licht), QR-Code aus einem Bild oder Bildschirmfoto, von Hand mit dem Schlüssel. Auch der Export aus Google Authenticator (alle Konten auf einmal) |
| **Codes** | Zeit-Codes (TOTP) und Zähler-Codes (HOTP), SHA-1/256/512, 6 bis 8 Stellen, beliebige Dauer. Tippen kopiert. In den letzten 5 Sekunden wird der Code rot, und der nächste steht schon darunter |
| **Übersicht** | Liste, kompakt oder Kacheln, jeweils klein, normal oder groß. Sortieren nach eigener Reihenfolge (Ziehen am Griff), A bis Z oder am häufigsten genutzt. Gruppen als Filter oben, Suche nach Anbieter, Konto oder Gruppe, wichtige Konten oben anheften |
| **Aussehen je Konto** | Logo automatisch passend zum Anbieter oder selbst gesucht (über 3.200 Marken, offline, Markenfarbe als Hintergrund). Fehlt eines (z. B. Microsoft, Amazon, Banken): mit einem Tipp von der Website des Dienstes laden, oder 12 Farben, 18 Symbole, Emoji oder bis zu 2 Zeichen, eigenes Bild als Datei (PNG, JPG, WebP, ICO, GIF aus Downloads, Cloud oder Galerie, ohne Speicher-Berechtigung). Vorschau mit dem echten Code beim Bearbeiten |
| **Darstellung** | Hell, dunkel oder wie das Handy. Kontoname zeigen oder nicht, Codes verbergen, nächsten Code zeigen |
| **Sicherung** | Jetzt sichern oder automatisch nach jeder Änderung, lokal oder in eine Cloud-App. Wiederherstellen ohne Doppelte |
| **Import** | Gimbo-Auth-Sicherung, Google Authenticator (QR-Export), otpauth-Listen aus Aegis, 2FAS, Bitwarden und anderen |
| **Berechtigungen** | Kamera erst beim ersten Scannen mit Erklärung (nach „Nicht mehr fragen“ führt ein Knopf direkt in die Einstellungen). „Apps installieren“ erst beim ersten Update. Kein Zugriff auf Speicher, Kontakte oder Standort |

## Sicherung und Cloud

1. **Einstellungen › Sicherungs-Passwort** festlegen. Gut merken: ohne dieses Passwort lässt sich keine Sicherung öffnen, auch nicht von uns.
2. **Jetzt sichern** speichert eine `.gimboauth`-Datei. Im Auswahlfenster stehen neben dem Handyspeicher alle Cloud-Apps, die Android-Speicherzugriff anbieten (Google Drive, OneDrive, Nextcloud, Dropbox …).
3. **Automatisch sichern** wählt einmal eine Datei aus, danach schreibt Gimbo Auth jede Änderung von selbst hinein (gesammelt nach 2 Sekunden). Das Hochladen erledigt die Cloud-App. Bloßes Kopieren eines Codes löst keine Sicherung aus.
4. **Wiederherstellen** lädt eine Sicherung oder einen Export und fügt nur hinzu, was noch fehlt.

So braucht Gimbo Auth selbst weder Internet noch Zugangsdaten zu deiner Cloud.

## Einrichten

1. `Gimbo-Auth-….apk` aus [Releases](../../releases/latest) am Handy öffnen und installieren (beim ersten Mal das Installieren aus dieser Quelle erlauben). Spätere Updates kommen direkt in der App.
2. Beim ersten Start **PIN** (empfohlen), **Fingerabdruck oder Gesicht** (Handy-Sperre), **Passwort** oder **ohne Sperre** wählen. Zur PIN lässt sich danach der **Fingerabdruck** einschalten.
3. Beim Dienst die Zwei-Faktor-Anmeldung einschalten, **+** › **QR-Code scannen**, fertig. Danach unter Einstellungen ein Sicherungs-Passwort festlegen und eine Sicherung anlegen.

**Umzug von Google Authenticator:** dort *Konten übertragen › Konten exportieren* wählen und den QR-Code mit Gimbo Auth scannen; alle Konten kommen auf einmal.

> Warnt Play Protect: *Trotzdem installieren*. Gimbo Auth ist quelloffen und nicht über den Play Store verteilt. Die APK ist mit dem Gimbo-Schlüssel signiert, ihre SHA-256-Prüfsumme steht in den Release-Notizen, ebenfalls mit dem Gimbo-Schlüssel signiert.

<p align="center"><img src="docs/banner.png" width="760" alt="Gimbo Auth"></p>

## Lizenz und Rechtliches

- **Lizenz:** Gimbo Auth steht unter der [MIT-Lizenz](LICENSE). Nutzen, ändern und weitergeben ist erlaubt, solange der Copyright-Hinweis erhalten bleibt. Die Software wird ohne Gewähr bereitgestellt.
- **Drittanbieter:** AndroidX, Jetpack Compose und CameraX von Google sowie ZXing (alle Apache-2.0). Logos aus [Simple Icons](https://simpleicons.org) (CC0); nur Logos ohne eigene Lizenzauflage sind enthalten.
- **Datenschutz:** Keine Telemetrie, kein Konto. Deine Konten bleiben auf deinem Handy, außer den Sicherungen, die du selbst speicherst. Netzverbindungen gibt es nur zu GitHub (Update-Suche, abschaltbar) und zur Website eines Dienstes, wenn du dort ein Logo laden lässt.
- **Markennamen und Logos** gehören ihren Inhabern. Sie dienen nur dazu, die eigenen Konten wiederzuerkennen, und bedeuten keine Verbindung zu oder Unterstützung durch die Marken.

## Bauen

JDK 17 und Android SDK (Pfad in `android/local.properties`):

```powershell
cd android; ./gradlew testDebugUnitTest assembleRelease
```

Ergebnis: `android/app/build/outputs/apk/release/app-release.apk`. Die README-Bilder entstehen mit `./gradlew :app:recordPaparazziDebug --tests '*PhoneShots*'`.

---

<div align="center"><sub>Entwickelt von <a href="https://github.com/Hiarni">Hiarni</a> · <a href="LICENSE">MIT-Lizenz</a></sub></div>
