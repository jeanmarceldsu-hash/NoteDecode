# NoteDécode — migration Android hors ligne

## Décision produit

NoteDécode devient une application Android installable. Le traitement des partitions, la bibliothèque et la lecture doivent fonctionner sur l'appareil, sans compte ni serveur obligatoire. Le prototype web de la branche `main` est conservé intact.

## Architecture cible

- **Interface** : Kotlin + Jetpack Compose.
- **Import** : Storage Access Framework (`ACTION_OPEN_DOCUMENT`) pour PDF, JPEG et PNG.
- **Bibliothèque** : copie des documents dans le stockage privé de l'application; aucune permission générale de stockage.
- **Prétraitement** : détection des pages, correction de perspective/inclinaison, contraste et réduction du bruit.
- **OMR** : moteur local embarqué, export MusicXML.
- **Interprétation musicale** : modèle de notes, clés, armure, métrique, altérations et durées.
- **SATB** : association des portées aux pupitres Soprano, Alto, Ténor et Basse, avec validation humaine si ambigu.
- **Audio** : synthèse piano locale, lecture par pupitre ou ensemble.
- **Données** : partitions originales, MusicXML et corrections conservés sur l'appareil.

## Étude du moteur OMR

Le candidat prioritaire à évaluer est **HOMR**. L'application Android open source Andromr démontre un chemin d'exécution hors ligne sur téléphone : LiteRT pour la segmentation et l'encodeur, ONNX Runtime pour le décodeur, avec une couche d'inférence Java. Elle annonce environ 30 secondes par page sur des téléphones récents et recommande au moins 4 Go de RAM.

Références :
- Andromr : https://github.com/aicelen/Andromr
- HOMR : https://github.com/liebharc/homr

### Point de licence à résoudre avant intégration

Andromr et HOMR sont publiés sous AGPL-3.0. Il ne faut pas copier leur code, leurs modèles ou leurs composants dans NoteDécode sans vérifier les obligations de redistribution et de fourniture du code source correspondant. Cette branche ne contient donc aucun code ni poids de modèle repris de ces projets. Une décision de licence et un audit précis des dépendances sont requis avant l'intégration.

Audiveris est conservé comme référence de comparaison, mais son application de bureau dépend notamment de composants Swing/JFreeChart et ne constitue pas un moteur Android prêt à embarquer.

## Jalons

1. **Fondation Android** — projet Gradle/Kotlin, import local et bibliothèque persistante.
2. **Preuve OMR sur appareil** — construire un APK de test avec un moteur et ses modèles intégrés; mesurer mémoire, durée, taille APK et précision.
3. **Prétraitement photo** — perspective, rotation, contraste et pages multiples.
4. **MusicXML** — parser et afficher les notes reconnues.
5. **SATB** — détection des pupitres et corrections guidées.
6. **Piano** — lecture d'une note, d'une voix puis de l'ensemble.
7. **Validation** — partitions chorales imprimées, photos inclinées et scans de qualité moyenne.

## Critères de qualité

- Aucun envoi réseau nécessaire pour analyser une partition déjà disponible.
- L'application ne présente jamais une reconnaissance incertaine comme certaine.
- Les erreurs de note, de rythme et d'affectation SATB sont mesurées séparément.
- Une partition importée reste disponible après fermeture et redémarrage de l'application.
- Le prototype web de `main` reste inchangé tant que la version Android n'est pas validée.
