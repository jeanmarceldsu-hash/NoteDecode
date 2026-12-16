# NoteDécode

Application Android de déchiffrage de partitions chorales — développement en cours.

## État du dépôt

- `main` conserve le prototype web historique.
- `android-foundation` contient le démarrage de la version Android native en Kotlin / Jetpack Compose.
- L'import PDF/JPG/PNG et la bibliothèque locale persistante constituent la première fondation.
- Le contrat Kotlin `OmrEngine` prépare l'intégration d'un moteur OMR local, sans moteur de reconnaissance embarqué pour le moment.
- L'analyse SATB et la lecture piano ne sont pas encore intégrées.

## Ouvrir le projet Android

Ouvrir la racine du dépôt dans Android Studio et laisser Gradle synchroniser le projet. Le module Android se trouve dans `app/`.

Voir [ANDROID_MIGRATION.md](ANDROID_MIGRATION.md) pour l'architecture, l'étude du moteur OMR hors ligne, les points de licence et les jalons.

## Principe

La cible est une application Android autonome : l'import, l'analyse, la bibliothèque et la lecture doivent fonctionner localement, sans serveur obligatoire.
