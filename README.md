# Face Swap Camera — Android

Projet Android indépendant destiné à un usage personnel avec tes propres photos.

## État actuel — prototype technique
- Caméra frontale CameraX.
- Détection et suivi du visage en direct avec ML Kit.
- Import d'une photo de référence.
- Superposition ovale de démonstration pour valider le flux caméra et l'alignement.

**Ce prototype n'est pas encore un deepfake réaliste.** Il ne reproduit pas encore fidèlement la bouche, les yeux, les expressions et les rotations 3D. L'enregistrement MP4 avec audio n'est pas encore intégré. Ces fonctions nécessitent un moteur de transfert facial temps réel et une étape de validation sur l'appareil.

## Compiler l'APK
GitHub Actions lance automatiquement une compilation à chaque push sur `main`, ou manuellement depuis l'onglet Actions. Le fichier `app-debug.apk` est publié comme artefact de la compilation.

## Confidentialité
Ne téléverse pas tes photos de visage dans le dépôt GitHub. Importe-les directement dans l'application sur ton téléphone.
