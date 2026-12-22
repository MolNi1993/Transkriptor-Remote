<p align="center">
  <img src="docs/icon.png" width="112" alt="App-Symbol von Transkriptor Remote">
</p>

<h1 align="center">Transkriptor Remote</h1>

<p align="center">
  <b>Aufnahmen vom Android-Handy an den PC senden und den Text zurückbekommen</b><br>
  aus jeder App teilen · Sprechererkennung · Transkripte lesen, durchsuchen, weitergeben · WLAN und Tailscale · 11 Sprachen · keine Cloud
</p>

<p align="center">
  <a href="LICENSE"><img alt="Lizenz: Apache-2.0" src="https://img.shields.io/badge/License-Apache--2.0-blue"></a>
  <img alt="Android 10+" src="https://img.shields.io/badge/Android-10%2B-3DDC84">
  <a href="../../releases/latest"><img alt="Version 1.0" src="https://img.shields.io/badge/Version-1.0-success"></a>
  <img alt="Internet: nur der eigene PC" src="https://img.shields.io/badge/Internet-your%20own%20PC%20only-lightgrey">
</p>

<p align="center">
  <a href="README.md">English</a> ·
  <a href="README.fr.md">Français</a> ·
  <b>Deutsch</b> ·
  <a href="README.ru.md">Русский</a> ·
  <a href="README.zh.md">中文</a> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

---

Diese App ist die Fernbedienung für [Transkriptor](https://github.com/MolNi1993/Transkriptor), das Transkriptionsprogramm für Windows. Der PC rechnet mit Whisper auf dem
eigenen Prozessor oder der Grafikkarte; das Handy sendet die Aufnahmen, zeigt den Fortschritt und die fertigen Texte. Es gibt keine Cloud und
kein Konto: Das Handy spricht direkt mit dem eigenen PC.

**Download:** Die APK liegt auf der [Releases-Seite](../../releases/latest). Benötigt Android 10 oder neuer und [Transkriptor 3.0 oder neuer](https://github.com/MolNi1993/Transkriptor/releases/latest) auf einem Windows-PC.

## Bildschirmfotos

| Koppeln per QR-Code | Aufnahme teilen | Laufende Transkription |
|---|---|---|
| ![Koppeln per QR-Code](docs/screenshots/de/01-pair.png) | ![Aufnahme teilen](docs/screenshots/de/02-send.png) | ![Laufende Transkription](docs/screenshots/de/03-recordings.png) |

| Fertige Transkripte | Transkript lesen | Einstellungen |
|---|---|---|
| ![Fertige Transkripte](docs/screenshots/de/04-transcripts.png) | ![Transkript lesen](docs/screenshots/de/05-read.png) | ![Einstellungen](docs/screenshots/de/06-settings.png) |

## Funktionen

- **Senden:** Aufnahmen aus Diktiergerät, Galerie, WhatsApp oder jeder anderen App teilen oder Audio- und Videodateien auswählen
- **Videos:** Nur der Ton wird gesendet, das spart Zeit und Datenvolumen; das Transkript ist dasselbe
- **Je Aufnahme:** beim Senden Sprache (Deutsch, Französisch, Englisch, Luxemburgisch, automatisch) und Sprechererkennung wählen
- **Steuern:** starten, pausieren, fortsetzen und abbrechen; Fortschritt und Restzeit, auch als Benachrichtigung
- **Unterwegs:** Was gesendet wird, während der PC beschäftigt ist, startet direkt danach; ist der PC nicht erreichbar, wartet die App und sendet
  später. Unterbrochene Übertragungen gehen an derselben Stelle weiter
- **Lesen:** Transkripte mit Sprechern und Zeitstempeln, Volltextsuche über alle Texte; einmal geladen auch ohne Verbindung lesbar
- **Weitergeben:** Text kopieren, an eine andere App teilen (zum Beispiel einen KI-Assistenten) oder als TXT oder PDF in
  `Downloads/Transkriptor` speichern
- **Einstellungen des PCs:** Modell, Rechenwerk, Ausgabeformat, Zeitstempel und Sprecher, ohne zum PC zu gehen
- **11 Sprachen:** Englisch, Deutsch, Mandarin, Hindi, Spanisch, Französisch, Arabisch, Bengali, Portugiesisch, Russisch und Urdu, Auswahl beim
  ersten Start; helles und dunkles Design

## Verbinden

| Weg | Wann | Voraussetzung |
|---|---|---|
| WLAN | Handy und PC im selben Netz | keine |
| Tailscale | unterwegs, ohne Portfreigabe im Router | [Tailscale](https://tailscale.com) auf Handy und PC, gleiches Konto |

1. Am PC in Transkriptor *Einstellungen → Fernzugriff (Android)* öffnen, *Fernzugriff einschalten* ankreuzen und *QR-Code anzeigen* wählen.
2. Falls die Windows-Firewall den Zugriff blockiert, im selben Fenster *Windows-Firewall freigeben* benutzen.
3. In der App *QR-Code scannen* antippen. Das ist nur einmal nötig.

Die App prüft alle bekannten Adressen gleichzeitig, bevorzugt das WLAN und wechselt bei Netzänderungen selbst.

## Datenschutz und Sicherheit

- Die App verbindet sich nur mit dem gekoppelten PC. Keine Werbung, keine Auswertung, keine Dienste Dritter.
- Die Verbindung ist verschlüsselt (TLS). Die App akzeptiert nur das Zertifikat, dessen Fingerabdruck im QR-Code stand.
- Der Einmalcode im QR-Code gilt fünf Minuten und für eine Kopplung. Jedes Handy bekommt einen eigenen Zugangsschlüssel, der sich am PC jederzeit
  entfernen lässt.
- Der PC löscht empfangene Aufnahmen, wenn sie aus der Liste entfernt werden, spätestens beim nächsten Start von Transkriptor. Noch nicht
  transkribierte Aufnahmen bleiben erhalten.
- Wird die Kopplung aufgehoben, löscht die App die gespeicherten Transkripte. Dateien in Downloads bleiben.
- Die Kamera dient nur zum Scannen des QR-Codes; der Code lässt sich auch einfügen.

Technische Einzelheiten der Schnittstelle: [Fernzugriff](https://github.com/MolNi1993/Transkriptor/blob/main/docs/FERNZUGRIFF.md) im Repository von Transkriptor.

## Aus dem Quellcode bauen

Benötigt JDK 17 oder neuer und das Android SDK (Plattform 37).

```
./gradlew :app:assembleGithubRelease
./gradlew :app:testGithubDebugUnitTest
```

Ohne die Datei `signing/signing.properties` bleibt die APK unsigniert. `tests/device_test.py` prüft die fertige APK auf einem Gerät oder Emulator
gegen den echten Server von Transkriptor, mit einer Attrappe statt Whisper. Mit `--screenshots` entstehen die Bilder oben, mit erfundenen Aufnahmen.

## Projektstruktur

```
app/src/main/java/app/transkriptorremote/
  data/      Kopplung, Zustand des PCs, gespeicherte Transkripte
  net/       verschlüsselte Verbindung, Wahl des Wegs, Übertragungen, Tonspur von Videos
  service/   Benachrichtigung während einer Transkription
  ui/        Oberfläche (Jetpack Compose)
app/src/main/res/values*/   Texte in 11 Sprachen
app/src/test/               Einzeltests
tests/device_test.py        Test der fertigen APK auf einem Gerät oder Emulator
```

## Lizenz

[Apache License 2.0](LICENSE). Die verwendeten Bibliotheken stehen in [`THIRD_PARTY_LICENSES.md`](THIRD_PARTY_LICENSES.md); alle haben dieselbe
Lizenz.

## Bekannte Grenzen

- Der PC muss eingeschaltet sein und Transkriptor laufen; die App kann ihn nicht aufwecken.
- Ein weiteres VPN auf Handy oder PC kann die Verbindung blockieren. Android erlaubt nur ein aktives VPN gleichzeitig.
- Die App transkribiert nicht selbst; ohne PC zeigt sie nur Texte, die vorher geladen wurden.
