# NoteDécode — évaluation du moteur OMR Android

Date de vérification : 16 décembre 2026

## Décision provisoire

Évaluer HOMR comme premier candidat pour une preuve de faisabilité Android hors ligne. Ne pas intégrer le code d'Andromr dans l'application : Andromr sert de référence technique et démontre qu'un pipeline HOMR peut être exécuté sur Android, mais sa propre application est sous AGPL-3.0.

La cible NoteDécode reste une application native Kotlin/Jetpack Compose. Le moteur OMR devra être encapsulé derrière une interface Android indépendante de l'interface utilisateur. Aucun appel réseau ne sera requis pour analyser une partition déjà importée.

## Ce que les sources confirment

- HOMR transforme des images ou PDF de partitions en MusicXML.
- Son pipeline comprend une segmentation structurelle, la reconstruction des portées, puis une reconnaissance par transformeur.
- Les sorties documentées comprennent les hauteurs, altérations, durées, silences, tuplets et certains signes d'expression.
- Les positions associées aux notes dans le MusicXML sont approximatives, pas des coordonnées pixel exactes.
- HOMR indique des limites sur certains symboles (par exemple lignes d'octave, clés d'octave, ligatures et glissandos selon son tableau de couverture).
- Andromr est une application Android existante utilisant LiteRT pour la segmentation et l'encodeur, ONNX Runtime pour le décodeur, avec une couche d'inférence Java. Son développeur indique environ 30 secondes par page sur des téléphones récents et recommande au moins 4 Go de RAM. Ce sont des indications amont, pas des mesures de NoteDécode.

## Licence : conditions à respecter avant toute distribution

- Le code du dossier `homr/` est AGPL-3.0 avec une permission additionnelle permettant son utilisation dans une application fermée, à condition notamment de garder le code HOMR et ses modifications sous AGPL et d'en publier le code source.
- Les mentions légales de l'application doivent afficher : « Uses homr (https://github.com/liebharc/homr), licensed under AGPL-3.0 ».
- Le code d'entraînement et les autres éléments hors du dossier `homr/` ne bénéficient pas de cette permission additionnelle.
- Les poids des modèles sont indiqués sous CC BY-SA 4.0. La FAQ HOMR indique qu'ils peuvent être distribués inchangés dans une application fermée avec attribution, mais signale une question juridique encore ouverte concernant la transmission éventuelle des licences des jeux de données aux poids entraînés.
- La FAQ HOMR précise que l'usage commercial est possible sous AGPL si ses conditions sont respectées, mais que les licences des données d'entraînement doivent être évaluées séparément.

**Conséquence :** ne pas embarquer les poids dans NoteDécode ni publier une version distribuable du moteur avant d'avoir vérifié les fichiers de licence exacts, les dépendances Android/ONNX/LiteRT et les licences des jeux de données. En cas de distribution commerciale, faire valider ce point juridiquement.

## Architecture d'intégration proposée

1. Conserver l'interface Android native en Kotlin.
2. Définir un contrat `OmrEngine` indépendant de l'interface :
   - entrée : fichier image ou page rasterisée, options de traitement et annulation ;
   - sortie : MusicXML, journal de diagnostic, durée de traitement et avertissements ;
   - erreurs explicites : format non pris en charge, mémoire insuffisante, modèle indisponible, page illisible, échec de reconnaissance.
3. Étudier une intégration native des modèles et de l'inférence Java/LiteRT/ONNX Runtime plutôt que d'embarquer toute l'application Python/Kivy d'Andromr.
4. Garder le traitement en arrière-plan avec progression, annulation et reprise page par page.
5. Convertir les PDF en images de page localement, puis envoyer chaque page au moteur.
6. Parser MusicXML dans un modèle musical interne. Conserver les incertitudes et avertissements ; ne jamais présenter une note douteuse comme certaine.
7. Ajouter ensuite l'association SATB et le lecteur piano, qui consommera le même modèle musical.

## Preuve de faisabilité obligatoire

Avant de choisir définitivement HOMR, produire un APK de test et mesurer sur un appareil Android réel :

- taille de l'APK et taille des modèles installés ;
- mémoire maximale et stabilité ;
- temps par page sur partition simple et partition chorale dense ;
- fonctionnement en mode avion ;
- précision séparée pour hauteurs, altérations, durées, silences et nombre de portées ;
- comportement sur PDF propre, photo inclinée, faible contraste et partition multipage.

Jeu de test minimal : une partition SATB nette, une photo inclinée, une photo de contraste moyen et un PDF de plusieurs pages. Les résultats doivent être comparés à une transcription MusicXML de référence.

## Critère de décision

Retenir HOMR seulement si :
- l'intégration Android est maintenable sans serveur ;
- les conditions de licence sont acceptables pour le mode de distribution de NoteDécode ;
- la mémoire, la taille et les performances sont adaptées aux téléphones visés ;
- les résultats sur partitions chorales sont suffisamment fiables ou peuvent être corrigés clairement dans l'application.

Sinon, comparer un second moteur ou construire une chaîne de reconnaissance plus limitée, sans promettre une lecture musicale complète.

## Sources consultées

- HOMR : https://github.com/liebharc/homr
- FAQ licence HOMR : https://github.com/liebharc/homr/blob/main/LICENSE_FAQ.md
- Andromr : https://github.com/aicelen/Andromr
- Fiche Google Play Andromr : https://play.google.com/store/apps/details?id=com.aicelen.andromr

Aucun code HOMR/Andromr ni poids de modèle n'est copié dans cette branche à ce stade.
