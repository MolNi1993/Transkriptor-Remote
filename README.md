<p align="center">
  <img src="docs/icon.png" width="112" alt="Transkriptor Remote app icon">
</p>

<h1 align="center">Transkriptor Remote</h1>

<p align="center">
  <b>Send recordings from your Android phone to your PC and get the text back</b><br>
  share from any app · speaker detection · read, search and share transcripts · Wi-Fi and Tailscale · 11 languages · no cloud
</p>

<p align="center">
  <a href="LICENSE"><img alt="License: Apache-2.0" src="https://img.shields.io/badge/License-Apache--2.0-blue"></a>
  <img alt="Android 10+" src="https://img.shields.io/badge/Android-10%2B-3DDC84">
  <a href="../../releases/latest"><img alt="Version 1.0" src="https://img.shields.io/badge/Version-1.0-success"></a>
  <img alt="Internet: your own PC only" src="https://img.shields.io/badge/Internet-your%20own%20PC%20only-lightgrey">
</p>

<p align="center">
  <b>English</b> ·
  <a href="README.fr.md">Français</a> ·
  <a href="README.de.md">Deutsch</a> ·
  <a href="README.ru.md">Русский</a> ·
  <a href="README.zh.md">中文</a> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

---

This app is the remote control for [Transkriptor](https://github.com/MolNi1993/Transkriptor), the transcription program for Windows. The PC does the work with Whisper on its own
processor or graphics card; the phone sends the recordings, shows the progress and displays the finished texts. There is no cloud and no
account: the phone talks to your PC directly.

**Download:** the APK is on the [Releases page](../../releases/latest). Requires Android 10 or later and [Transkriptor 3.0 or later](https://github.com/MolNi1993/Transkriptor/releases/latest) on a Windows PC.

## Screenshots

| Pairing by QR code | Sharing a recording | Transcription in progress |
|---|---|---|
| ![Pairing by QR code](docs/screenshots/en/01-pair.png) | ![Sharing a recording](docs/screenshots/en/02-send.png) | ![Transcription in progress](docs/screenshots/en/03-recordings.png) |

| Finished transcripts | Reading a transcript | Settings |
|---|---|---|
| ![Finished transcripts](docs/screenshots/en/04-transcripts.png) | ![Reading a transcript](docs/screenshots/en/05-read.png) | ![Settings](docs/screenshots/en/06-settings.png) |

## Features

- **Send:** share recordings from the voice recorder, the gallery, WhatsApp or any other app, or pick audio and video files
- **Videos:** only the sound is sent, which saves time and data; the transcript is the same
- **Per recording:** choose the spoken language (German, French, English, Luxembourgish, automatic) and speaker detection when sending
- **Control:** start, pause, resume and cancel; progress and remaining time, also as a notification
- **On the go:** recordings sent while the PC is busy start right afterwards; if the PC cannot be reached, the app waits and sends later.
  Interrupted uploads continue where they stopped
- **Read:** transcripts with speakers and timestamps, full-text search across all of them, readable without a connection once loaded
- **Pass on:** copy the text, share it with another app (an AI assistant, for example), or save it as TXT or PDF in `Downloads/Transkriptor`
- **Settings of the PC:** model, processor, output format, timestamps and speakers, without walking to the PC
- **11 languages:** English, German, Mandarin Chinese, Hindi, Spanish, French, Arabic, Bengali, Portuguese, Russian and Urdu, chosen on
  first start; light and dark theme

## Connecting

| Route | When | Requirement |
|---|---|---|
| Wi-Fi | phone and PC in the same network | none |
| Tailscale | on the go, without opening a port in the router | [Tailscale](https://tailscale.com) on phone and PC, same account |

1. On the PC in Transkriptor, open *Settings → Remote access (Android)*, tick *Turn on remote access* and choose *Show QR code*.
2. If Windows Firewall blocks access, use the button *Allow through Windows Firewall* in the same window.
3. In the app, tap *Scan QR code*. This is needed only once.

The app checks all known addresses at the same time, prefers Wi-Fi and switches by itself when the network changes.

## Privacy and security

- The app contacts only the PC you paired. No advertising, no analytics, no third-party services.
- The connection is encrypted (TLS). The app accepts only the certificate whose fingerprint was in the QR code.
- The one-time code in the QR code is valid for five minutes and one pairing. Each phone gets its own access key, which can be removed on
  the PC at any time.
- The PC deletes received recordings when you remove them from the list, at the latest the next time Transkriptor starts. Recordings that have
  not been transcribed yet are kept.
- Removing the pairing deletes the transcripts stored in the app. Files saved in Downloads stay.
- The camera is used only for scanning the QR code; pasting the code works too.

Technical details of the interface: [Remote access](https://github.com/MolNi1993/Transkriptor/blob/main/docs/REMOTE-ACCESS.md) in the Transkriptor repository.

## Building from source

Requires JDK 17 or later and the Android SDK (platform 37).

```
./gradlew :app:assembleGithubRelease
./gradlew :app:testGithubDebugUnitTest
```

Without a `signing/signing.properties` file the APK stays unsigned. `tests/device_test.py` checks the finished APK on a device or emulator
against the real server of Transkriptor, with a dummy instead of Whisper. With `--screenshots` it takes the pictures above, using invented
recordings.

## Project structure

```
app/src/main/java/app/transkriptorremote/
  data/      pairing, state of the PC, stored transcripts
  net/       encrypted connection, choice of route, transfers, sound track of videos
  service/   notification during a transcription
  ui/        user interface (Jetpack Compose)
app/src/main/res/values*/   texts in 11 languages
app/src/test/               unit tests
tests/device_test.py        test of the finished APK on a device or emulator
```

## License

[Apache License 2.0](LICENSE). The libraries used are listed in [`THIRD_PARTY_LICENSES.md`](THIRD_PARTY_LICENSES.md); all of them are under the
same license.

## Known limitations

- The PC has to be switched on and Transkriptor has to be running; the app cannot wake it up.
- Another VPN on phone or PC can block the connection. Android allows only one active VPN at a time.
- The app itself does not transcribe; without a PC it only shows transcripts that were loaded before.
