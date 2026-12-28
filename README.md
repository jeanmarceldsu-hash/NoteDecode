# NoteDécode

Application Android native de déchiffrage de partitions chorales — développement expérimental.

## État du dépôt

- `main` conserve le prototype web historique.
- `android-foundation` contient l'application Android Kotlin / Jetpack Compose.
- Import PDF et images depuis le téléphone, bibliothèque locale persistante et affichage PDF/image sont disponibles.
- Après reconnaissance, une feuille de lecture blanche présente les événements musicaux extraits par portée, avec durée et signalement des éléments à vérifier.
- Un premier pipeline OMR expérimental est intégré : détection géométrique de portées à cinq lignes, recadrage horizontal, inférence ONNX locale et décodage CTC des sous-symboles Humdrum-kern.
- Le modèle SATB lit une portée à la fois. L'identification fiable des systèmes/voix, la conversion musicale complète et la correction interactive restent à construire et à valider sur des partitions réelles. La première version vise une lecture visuelle fiable et un résultat présenté sur une feuille claire ; l'audio est hors périmètre initial.
- La reconnaissance actuelle n'est pas certifiée pour les scans ou photos inclinées ; vérifier chaque résultat.

## Moteur OMR

Le modèle public-domain de `alexanderalber/satb-line-omr` est distribué sous licence MIT. Le modèle est récupéré et vérifié par SHA-256 pendant la compilation ; l'APK embarque ensuite le fichier pour une inférence hors ligne.

Le contrat du modèle est documenté dans `model-public-domain/model-io.json` du projet source : entrée float32 `[1, 1, 128, width]`, encre inversée (encre proche de 1, papier proche de 0), sortie CTC avec classe 0 réservée au blanc.

## Ouvrir le projet Android

Ouvrir la racine du dépôt dans Android Studio et laisser Gradle synchroniser le projet. Le module Android se trouve dans `app/`.

Voir `ANDROID_MIGRATION.md` et `OMR_ENGINE_EVALUATION.md` pour l'architecture, les licences et les limites.

## Principe

L'application cible est autonome : import, affichage, analyse visuelle, bibliothèque et vérification des résultats doivent fonctionner localement, sans serveur obligatoire. La priorité est de rendre ce parcours fiable avant d'ajouter des fonctions avancées.
