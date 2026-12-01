# Teleprompter Pro (Android)

[English](README.md) · [Русский](README.ru.md) · [Español](README.es.md) · **Français** · [Deutsch](README.de.md) · [中文](README.zh.md)

Prompteur pour tournages en solo et directs : défilement du texte derrière une
vitre beam-splitter (miroir X/Y/XY, inversion des couleurs), fenêtre flottante
au-dessus des autres applis, suivi vocal hors ligne, télécommande Bluetooth (HID)
et panneau de contrôle web depuis un téléphone ou un ordinateur.

## Interface

| Bibliothèque de scripts | Éditeur | Prompteur |
|---|---|---|
| ![Liste](docs/images/01-list.png) | ![Éditeur](docs/images/02-editor.png) | ![Prompteur](docs/images/03-prompter.png) |
| **Télécommande web (QR)** | **Panneau web** | **Paramètres** |
| ![QR](docs/images/04-web-dialog.png) | ![Panneau](docs/images/05-web-panel.png) | ![Paramètres](docs/images/06-settings.png) |

Guide complet — [docs/GUIDE.fr.md](docs/GUIDE.fr.md).

## Compilation

Prérequis : JDK 17, Android SDK avec la plateforme `android-37.2` (compileSdk 37 + minor 2), minSdk 26.

```powershell
# Windows
.\gradlew.bat assembleDebug      # app/build/outputs/apk/debug/app-debug.apk
```

```bash
# Linux/macOS
./gradlew assembleDebug
```

Vérifications (tests, porte mutation, build) — dans `AGENTS.md` §6 ;
définition de la CI : `.github/workflows/ci.yml`.

## Signature de release

Sans `keystore.properties`, la release est compilée non signée (c'est le mode de
la CI). Pour un APK signé :

1. Copier `keystore.properties.example` → `keystore.properties` (non committé).
2. Générer la clé avec la commande indiquée en commentaire dans l'exemple.
3. `.\gradlew.bat assembleRelease` → `app/build/outputs/apk/release/teleprompter-pro-1.0.0.apk`.

## Installation

```powershell
adb install -r teleprompter-pro-1.0.0.apk
```

L'ABI native de l'ASR est `arm64-v8a` (tous les téléphones modernes). Sur un
appareil sans arm64, l'application reste vivante : le mode vocal signale
honnêtement l'erreur de chargement du modèle, le reste fonctionne.

## Démarrage rapide

1. Créer un script (ou importer `.txt`/`.md`/`.docx` / intent de partage) ;
   balises : `[PAUSE 3 s]`, `[ACCÉLÉRER]`, `[RALENTIR]`.
2. Ouvrir le prompteur : vitesse issue des WPM du profil, ligne de focus, miroir
   et inversion dans le panneau de profil, reprise à la dernière position.
3. « Lire dans la vitre » — fenêtre flottante au-dessus de n'importe quelle appli.
4. MIC — suivi vocal hors ligne ( modèle RU streaming, ~28 Mo depuis les assets) ;
   le glossaire des termes se configure dans les paramètres.
5. Télécommande web : paramètres → télécommande web → QR code (même Wi-Fi) ; le
   panneau fait play/pause, vitesse, redémarrage, saut à un segment. Le texte du
   script n'est jamais envoyé au panneau — seulement les numéros et les premiers
   mots des segments ; accès par jeton.
6. Télécommande Bluetooth (clavier HID) : paramètres → touches → attribuer.

## Licence

© WTF Software. Le code et les matériaux du dépôt sont distribués sous la licence
[Source-Available Free Use License (No Modification)](LICENSE) : utiliser, exécuter
et distribuer des copies non modifiées est gratuit, y compris à des fins
commerciales ; le code source peut être étudié et audité. Exiger un paiement pour
des copies ou un accès au logiciel est interdit ; toute modification exige une
autorisation écrite préalable de WTF Software.

Les composants tiers (Sherpa-ONNX, le modèle ASR et les bibliothèques) restent
sous leurs propres licences — voir [THIRD-PARTY-LICENSES.md](THIRD-PARTY-LICENSES.md).

## Liste de contrôle sur appareil réel

Contrôle qualité à chaque build ; une machine ne peut pas vérifier cela :

- [ ] Installer les APK debug et release, premier lancement, liste vide
- [ ] Importer un `.docx` depuis Fichiers, intent de partage depuis une autre appli
- [ ] Prompteur : start/pause, WPM +/-, pause sur `[PAUSE 3 s]`
- [ ] Miroir X/Y/XY + inversion sous une vraie vitre (lisibilité)
- [ ] Compte à rebours 3-2-1, reprise à la dernière position après redémarrage
- [ ] Overlay : lancement par-dessus Notes, click-through, notification d'arrêt
- [ ] Voix : lire à voix haute tient l'ancre, silence ≥3 s → pause auto, tap = ancre manuelle
- [ ] Panneau web depuis le téléphone : play/pause/vitesse/saut ; mauvais jeton → 401
- [ ] Télécommande BT : les touches attribuées commandent (la ligne MASTER « sur appareil »)
- [ ] Session de 30+ min : l'écran ne s'éteint pas, pas de dérive de position
