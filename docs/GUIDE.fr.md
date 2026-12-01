# Guide Teleprompter Pro

[English](GUIDE.md) · [Русский](GUIDE.ru.md) · [Español](GUIDE.es.md) · **Français** · [Deutsch](GUIDE.de.md) · [中文](GUIDE.zh.md)

Prompteur pour tournages en solo et directs. La langue de l'interface suit celle
du système (EN, RU, ES, FR, DE, ZH) ; sur Android 13+, vous pouvez choisir une
langue par application dans les paramètres système.

## Bibliothèque de scripts

Les scripts sont du texte brut avec des balises de contrôle. « + » crée un
script, le bouton de lecture lance le prompteur immédiatement, « ⋮ » — file
d'attente, « Lire dans la vitre », export `.txt`, déplacement dans un dossier,
suppression. La recherche porte sur le corps de tous les scripts.

![Liste des scripts](images/01-list.png)

## Éditeur et balises

Titre + texte. Les balises pilotent le défilement pendant la lecture :

- `[PAUSE 3 s]` — arrêt pendant N secondes ;
- `[ACCÉLÉRER]` / `[RALENTIR]` — multiplicateur de vitesse jusqu'à la balise suivante.

Les balises sont reconnues dans les six langues de l'interface ; la forme
canonique de votre langue est affichée dans l'indice de l'éditeur (EN
`[PAUSE 3s]`, `[SPEED UP]`, `[SLOW DOWN]` ; RU `[ПАУЗА 3с]`, `[УСКОРИТЬ]`,
`[ЗАМЕДЛИТЬ]` ; ES `[PAUSA 3 s]`, `[ACELERAR]`, `[DESACELERAR]` ; DE
`[PAUSE 3 s]`, `[BESCHLEUNIGEN]`, `[VERLANGSAMEN]` ; ZH `[暂停3秒]`, `[加速]`, `[减速]`).

Import `.txt` / `.md` / `.docx` — via le bouton d'import, par intent de partage
depuis une autre appli, ou collage depuis le presse-papiers.

![Éditeur](images/02-editor.png)

## Écran du prompteur

Compte à rebours 3-2-1, puis défilement à la vitesse du profil (WPM) avec des
micro-pauses sur la ponctuation. Le segment actif est surligné, la ligne de
focus est épinglée à la hauteur du profil, barre de progression à droite. Barre
supérieure : sortie, redémarrage, MIC (suivi vocal), WEB (télécommande web),
vitesse −/+ par pas de 10 WPM, police A-/A+, LOOP, profil, minuteur avec
estimation du temps restant. Après la sortie, la lecture reprend à la dernière
position.

![Écran du prompteur](images/03-prompter.png)

## Télécommande web

WEB, sur l'écran du prompteur, affiche un QR et une adresse de la forme
`http://<ip>:<port>/?t=<jeton>`. La même adresse et le même jeton servent pour
le panneau dans le navigateur du téléphone ou de l'ordinateur sur le même
réseau. La langue du panneau suit celle du navigateur (EN, RU, ES, FR, DE, ZH).
Commandes : play/pause, pas à pas par segments, vitesse, redémarrage, saut à un
segment. Le texte du script n'est jamais envoyé au panneau — seulement les
numéros et les premiers mots des segments.

![QR de la télécommande web](images/04-web-dialog.png)

![Panneau web](images/05-web-panel.png)

## Paramètres

Profils de lecture (vitesse, police, interligne, ligne de focus, expiration,
miroir NONE/X/Y/XY, inversion des couleurs), glossaire des termes pour le mode
vocal, attribution des touches de la télécommande BT (HID), sauvegarde et
restauration (archive `.zip`).

![Paramètres](images/06-settings.png)

## Fenêtre flottante

« Lire dans la vitre » depuis le menu du script — le prompteur au-dessus des
autres applis (nécessite l'autorisation « afficher par-dessus les autres
fenêtres »). Les commandes sont dans la tuile des réglages rapides (Android 13+) :
play/pause et vitesse. La fenêtre n'est cliquable que sur son propre panneau.

## Suivi vocal

MIC sur l'écran du prompteur : la reconnaissance vocale hors ligne
(Sherpa-ONNX, modèle russe en streaming) fait avancer le défilement au rythme de
la lecture ; une pause dans la voix arrête le défilement, toucher un segment est
une ancre manuelle. Le glossaire des paramètres augmente le poids des noms et
termes lors de la correspondance.
