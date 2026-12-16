# NoteDécode — migration Android hors ligne

## Décisions produit validées

NoteDécode est une application **Android uniquement**, avec traitement local et fonctionnement hors ligne. Le prototype web de la branche `main` est conservé intact pendant la migration.

- **Public cible** : chefs de chœur et choristes travaillant sur des partitions SATB.
- **Objectifs prioritaires** : préparer les répétitions de chorale **et** apprendre à lire/comprendre la musique.
- **Son de lecture** : piano pour les quatre pupitres — Soprano, Alto, Ténor et Basse. Chaque pupitre doit pouvoir être écouté seul, puis les quatre ensemble. Pas de synthèse de voix chantées dans le périmètre initial.
- **Entrées** : PDF et photographies prises ou importées, y compris les images inclinées et de qualité moyenne.
- **Principe de confiance** : toute note ou affectation de pupitre incertaine doit être signalée et pouvoir être corrigée par l'utilisateur.

## Parcours fonctionnel cible

1. Importer une partition PDF ou une photo depuis l'appareil photo ou la galerie.
2. Préparer l'image : recadrage, correction de perspective et d'inclinaison, amélioration du contraste et réduction du bruit.
3. Reconnaître la notation musicale : portées, clés, notes et octaves, armure, altérations, silences, durées, mesures et rythme.
4. Identifier les pupitres Soprano, Alto, Ténor et Basse. Demander une confirmation lorsque la mise en page ou la reconnaissance est ambiguë.
5. Afficher la partition reconnue et permettre de corriger une note douteuse.
6. Lire au piano chaque pupitre séparément ou les quatre ensemble, avec lecture/pause, tempo réglable, volume par pupitre et répétition d'un passage.
7. Proposer un mode apprentissage qui aide à comprendre les notes, les clés, les altérations, les rythmes et les relations entre les portées.
8. Enregistrer sur l'appareil la partition originale, les données MusicXML et les corrections.

## Architecture cible

- **Interface** : Kotlin + Jetpack Compose.
- **Import** : Storage Access Framework (`ACTION_OPEN_DOCUMENT`) pour PDF, JPEG et PNG.
- **Bibliothèque** : copie des documents dans le stockage privé de l'application; aucune permission générale de stockage.
- **Prétraitement** : détection des pages, correction de perspective/inclinaison, contraste et réduction du bruit.
- **OMR** : moteur local embarqué, export MusicXML.
- **Interprétation musicale** : modèle de notes, clés, armure, métrique, altérations et durées.
- **SATB** : association des portées aux pupitres Soprano, Alto, Ténor et Basse, avec validation humaine si ambigu.
- **Audio** : moteur de lecture/synthèse piano local, lecture par pupitre ou ensemble.
- **Apprentissage** : explications et repères visuels associés aux notes et éléments de notation.
- **Données** : partitions originales, MusicXML et corrections conservés sur l'appareil.

## Étude du moteur OMR

Le candidat prioritaire à évaluer est **HOMR**. L'application Android open source Andromr démontre un chemin d'exécution hors ligne sur téléphone : LiteRT pour la segmentation et l'encodeur, ONNX Runtime pour le décodeur, avec une couche d'inférence Java. Elle annonce environ 30 secondes par page sur des téléphones récents et recommande au moins 4 Go de RAM. Ces chiffres sont des indications du projet, pas encore des mesures réalisées sur NoteDécode.

Références :
- Andromr : https://github.com/aicelen/Andromr
- HOMR : https://github.com/liebharc/homr

### Point de licence à résoudre avant intégration

La licence doit être examinée composant par composant. HOMR indique une licence AGPL-3.0 pour son code, avec une permission additionnelle concernant le code du dossier `homr/` pour les applications à code source fermé; le code d'entraînement reste soumis à l'AGPL-3.0. Les poids des modèles ont une licence CC BY-SA 4.0. Andromr est publié sous AGPL-3.0. Il faut vérifier les textes de licence complets, les dépendances, les poids et les conditions d'utilisation des données d'entraînement avant toute intégration ou distribution de NoteDécode. Cette branche ne contient donc aucun code ni poids de modèle repris de ces projets.

Audiveris est conservé comme référence de comparaison, mais son application de bureau dépend notamment de composants Swing/JFreeChart et ne constitue pas un moteur Android prêt à embarquer.

## État de l'étude OMR (16 décembre 2026)

HOMR est retenu comme premier candidat à une preuve de faisabilité Android hors ligne, mais pas encore comme moteur définitivement adopté. Andromr démontre une exécution Android locale de HOMR, avec LiteRT et ONNX Runtime. Les performances annoncées par le projet ne sont pas encore mesurées sur NoteDécode. Les conditions de licence du code, des poids et des données d'entraînement doivent être vérifiées avant intégration ou distribution. Aucun code ni poids de ces projets n'est copié dans cette branche. Voir [OMR_ENGINE_EVALUATION.md](OMR_ENGINE_EVALUATION.md) pour l'analyse et les critères de décision.

## Jalons de développement

1. **Fondation Android** — projet Gradle/Kotlin, import local et bibliothèque persistante.
2. **Preuve OMR sur appareil** — construire un APK de test avec un moteur et ses modèles intégrés; mesurer mémoire, durée, taille APK et précision.
3. **Prétraitement photo** — perspective, rotation, contraste et pages multiples.
4. **MusicXML** — parser et afficher les notes reconnues.
5. **SATB** — détection des pupitres et corrections guidées.
6. **Piano** — lecture d'une note, d'une voix puis de l'ensemble.
7. **Mode apprentissage et répétition** — explications, tempo, solo/muet par pupitre et répétition de mesures.
8. **Validation** — partitions chorales imprimées, photos inclinées et scans de qualité moyenne.

## Critères de qualité

- Aucun envoi réseau nécessaire pour importer et analyser une partition déjà disponible sur l'appareil.
- La lecture piano fonctionne hors ligne pour chaque pupitre et pour l'ensemble.
- L'application ne présente jamais une reconnaissance incertaine comme certaine.
- Les erreurs de note, de rythme et d'affectation SATB sont mesurées séparément.
- Une partition importée reste disponible après fermeture et redémarrage de l'application.
- Les fonctions d'apprentissage et de répétition servent toutes deux les objectifs prioritaires.
- Le prototype web de `main` reste inchangé tant que la version Android n'est pas validée.
