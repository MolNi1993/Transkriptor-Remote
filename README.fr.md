<p align="center">
  <img src="docs/icon.png" width="112" alt="Icône de Transkriptor Remote">
</p>

<h1 align="center">Transkriptor Remote</h1>

<p align="center">
  <b>Envoyer des enregistrements du téléphone Android au PC et recevoir le texte en retour</b><br>
  partage depuis toute application · reconnaissance des locuteurs · lire, rechercher et partager les transcriptions · Wi-Fi et Tailscale · 11 langues · sans cloud
</p>

<p align="center">
  <a href="LICENSE"><img alt="Licence : Apache-2.0" src="https://img.shields.io/badge/License-Apache--2.0-blue"></a>
  <img alt="Android 10+" src="https://img.shields.io/badge/Android-10%2B-3DDC84">
  <a href="../../releases/latest"><img alt="Version 1.0" src="https://img.shields.io/badge/Version-1.0-success"></a>
  <img alt="Internet : uniquement votre PC" src="https://img.shields.io/badge/Internet-your%20own%20PC%20only-lightgrey">
</p>

<p align="center">
  <a href="README.md">English</a> ·
  <b>Français</b> ·
  <a href="README.de.md">Deutsch</a> ·
  <a href="README.ru.md">Русский</a> ·
  <a href="README.zh.md">中文</a> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

---

Cette application est la télécommande de [Transkriptor](https://github.com/MolNi1993/Transkriptor), le programme de transcription pour Windows. Le PC fait le travail avec Whisper
sur son propre processeur ou sa carte graphique ; le téléphone envoie les enregistrements, montre l’avancement et affiche les textes terminés. Il n’y
a ni cloud ni compte : le téléphone communique directement avec votre PC.

**Téléchargement :** l’APK se trouve sur la [page des versions](../../releases/latest). Nécessite Android 10 ou plus récent et [Transkriptor 3.0 ou plus récent](https://github.com/MolNi1993/Transkriptor/releases/latest) sur un PC Windows.

## Captures d’écran

| Association par code QR | Partager un enregistrement | Transcription en cours |
|---|---|---|
| ![Association par code QR](docs/screenshots/fr/01-pair.png) | ![Partager un enregistrement](docs/screenshots/fr/02-send.png) | ![Transcription en cours](docs/screenshots/fr/03-recordings.png) |

| Transcriptions terminées | Lire une transcription | Paramètres |
|---|---|---|
| ![Transcriptions terminées](docs/screenshots/fr/04-transcripts.png) | ![Lire une transcription](docs/screenshots/fr/05-read.png) | ![Paramètres](docs/screenshots/fr/06-settings.png) |

## Fonctionnalités

- **Envoyer :** partager des enregistrements depuis le dictaphone, la galerie, WhatsApp ou toute autre application, ou choisir des fichiers audio et vidéo
- **Vidéos :** seul le son est envoyé, ce qui économise du temps et des données ; la transcription est la même
- **Par enregistrement :** choisir à l’envoi la langue parlée (allemand, français, anglais, luxembourgeois, automatique) et la reconnaissance des locuteurs
- **Piloter :** démarrer, mettre en pause, reprendre et annuler ; avancement et temps restant, aussi en notification
- **En déplacement :** ce qui est envoyé pendant que le PC est occupé démarre juste après ; si le PC est injoignable, l’application attend et envoie
  plus tard. Les transferts interrompus reprennent là où ils se sont arrêtés
- **Lire :** transcriptions avec locuteurs et horodatages, recherche dans tous les textes ; lisibles sans connexion une fois chargées
- **Transmettre :** copier le texte, le partager avec une autre application (un assistant IA, par exemple) ou l’enregistrer en TXT ou PDF dans
  `Downloads/Transkriptor`
- **Paramètres du PC :** modèle, processeur, format de sortie, horodatages et locuteurs, sans aller jusqu’au PC
- **11 langues :** anglais, allemand, mandarin, hindi, espagnol, français, arabe, bengali, portugais, russe et ourdou, à choisir au premier
  démarrage ; thème clair et sombre

## Connexion

| Voie | Quand | Condition |
|---|---|---|
| Wi-Fi | téléphone et PC sur le même réseau | aucune |
| Tailscale | en déplacement, sans ouvrir de port sur le routeur | [Tailscale](https://tailscale.com) sur le téléphone et le PC, même compte |

1. Sur le PC, dans Transkriptor, ouvrir *Paramètres → Accès à distance (Android)*, cocher *Activer l’accès à distance* et choisir *Afficher le code QR*.
2. Si le pare-feu Windows bloque l’accès, utiliser le bouton *Autoriser dans le pare-feu Windows* dans la même fenêtre.
3. Dans l’application, toucher *Scanner le code QR*. Ce n’est nécessaire qu’une fois.

L’application vérifie toutes les adresses connues en même temps, préfère le Wi-Fi et s’adapte d’elle-même quand le réseau change.

## Confidentialité et sécurité

- L’application ne contacte que le PC associé. Pas de publicité, pas d’analyse, pas de services tiers.
- La connexion est chiffrée (TLS). L’application n’accepte que le certificat dont l’empreinte figurait dans le code QR.
- Le code à usage unique contenu dans le code QR est valable cinq minutes et pour une seule association. Chaque téléphone reçoit sa propre clé
  d’accès, que l’on peut retirer à tout moment sur le PC.
- Le PC supprime les enregistrements reçus quand on les retire de la liste, au plus tard au prochain démarrage de Transkriptor. Les enregistrements
  pas encore transcrits sont conservés.
- Supprimer l’association efface les transcriptions stockées dans l’application. Les fichiers enregistrés dans Téléchargements restent.
- L’appareil photo ne sert qu’à scanner le code QR ; on peut aussi coller le code.

Détails techniques de l’interface (en anglais) : [Remote access](https://github.com/MolNi1993/Transkriptor/blob/main/docs/REMOTE-ACCESS.md) dans le dépôt de Transkriptor.

## Compiler depuis les sources

Nécessite JDK 17 ou plus récent et le SDK Android (plateforme 37).

```
./gradlew :app:assembleGithubRelease
./gradlew :app:testGithubDebugUnitTest
```

Sans fichier `signing/signing.properties`, l’APK n’est pas signé. `tests/device_test.py` vérifie l’APK terminé sur un appareil ou un émulateur avec le
vrai serveur de Transkriptor, Whisper étant remplacé par un leurre. Avec `--screenshots`, il prend les images ci-dessus, avec des enregistrements
inventés.

## Structure du projet

```
app/src/main/java/app/transkriptorremote/
  data/      association, état du PC, transcriptions stockées
  net/       connexion chiffrée, choix de la voie, transferts, piste audio des vidéos
  service/   notification pendant une transcription
  ui/        interface (Jetpack Compose)
app/src/main/res/values*/   textes en 11 langues
app/src/test/               tests unitaires
tests/device_test.py        test de l’APK terminé sur un appareil ou un émulateur
```

## Licence

[Apache License 2.0](LICENSE). Les bibliothèques utilisées sont listées dans [`THIRD_PARTY_LICENSES.md`](THIRD_PARTY_LICENSES.md) ; toutes sont sous la
même licence.

## Limites connues

- Le PC doit être allumé et Transkriptor lancé ; l’application ne peut pas le réveiller.
- Un autre VPN sur le téléphone ou le PC peut bloquer la connexion. Android n’autorise qu’un seul VPN actif à la fois.
- L’application ne transcrit pas elle-même ; sans PC, elle n’affiche que les textes déjà chargés.
