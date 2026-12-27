# Suivi de Baka OS

## Historique vérifié le 27 décembre 2026

- `b9038d79f649610e6625a7379772aaea01476bfa` · premier lanceur facultatif et MangaVoice intégré. [CI réussie](https://github.com/yanisfounas12346-alt/nouveau-depot/actions/runs/52097088289).
- `f13c058b7d54b0f32c3ab2ee9deb81cc8266125b` · recherche accessible, compteur, état vide et clavier masqué. [CI réussie](https://github.com/yanisfounas12346-alt/nouveau-depot/actions/runs/52139713359). Intégré avant alpha02. La recherche du tiroir gère aussi les accents.

- `3995bd8a2f8de6df49fa189c9adade59a53936f6` · [run 52144883845](https://github.com/yanisfounas12346-alt/nouveau-depot/actions/runs/52144883845). Compilation, tests JVM et web, lint, signature et [archive APK](https://github.com/yanisfounas12346-alt/nouveau-depot/actions/runs/52144883845/artifacts/17990855438) réussis. APK extraite et vérifiée, SHA-256 `6c6501174257e7adb871082340408027ff9e29d3ec399f5cc45a7e6a2f6b87e9`. Échec de démarrage avant les tests Android. L’émulateur 37.3.10 ne trouvait pas `baka35.ini`. L’incrément suivant fixe les répertoires du profil et vérifie leur contenu avant le démarrage.

- `b1e7652cae0c4ff10d96259dceef823bd0870aa8` · [run 52145909517](https://github.com/yanisfounas12346-alt/nouveau-depot/actions/runs/52145909517). Émulateur Android 15 démarré, cinq tests Android réussis sur six. [Rapports](https://github.com/yanisfounas12346-alt/nouveau-depot/actions/runs/52145909517/artifacts/17991225471). La recherche du tiroir avait une hauteur nulle. L’élément d’espacement de la barre occupait toute la hauteur. L’alpha03 corrige la mesure et vérifie aussi la visibilité de la grille.

## Alpha03 · branche baka-os

Nouvel accueil illustré, correctif du tiroir et des favoris, dictée avec préfixe facultatif et enchaînement local à la demande. L’arrêt ou l’annulation empêche un démarrage différé de la lecture après un import. ExifInterface passe à 1.4.2. La CI vérifie aussi la sélection et la restauration de l’accueil sur un émulateur jetable, même en cas d’échec de l’instrumentation. Tout échec reste bloquant.

Le SHA de cet incrément est donné par `git log -1 --format=%H -- BAKA_PROGRESS.md`. Chaque archive CI de cette version inclut le SHA dans `commit.txt` et l’empreinte du binaire. Les contrôles locaux ci-dessous précèdent l’envoi. Consulter la [CI de la branche](https://github.com/yanisfounas12346-alt/nouveau-depot/actions/workflows/baka-os-apk.yml?query=branch%3Abaka-os) pour le résultat distant du même SHA.

| Brique | État | Preuves et prochaine vérification |
|---|---|---|
| Accueil, recherche, favoris, dossiers, réglages | Compilée | Index et filtrage testés sur JVM. Essayer le rôle HOME, les gestes et le retour HyperOS. |
| MangaVoice | OCR et bibliothèque testés en intégration sur API 35 (b1e7652) | Archive inversée, deux pages, quatre dialogues ordonnés. Enchaînement de deux chapitres compilé et logique testée sur JVM. Vérifier le parcours complet sur le [chapitre original](tests/fixtures/chapitre/), de l’OCR à la reprise audio écran éteint. |
| Extension de découverte | Testée en intégration sous Chromium | Deux JPEG, refus CORS, doublon et mutation finale. Le pont Gecko est simulé. Vérifier séparément GeckoView 162 sur Android. |
| Moteur texte, mémo et assistant | Mémo et annulation de la préparation d’appel testés en intégration sur API 35 (b1e7652) | Commandes, erreurs et annulation testées sur JVM. Deux réponses françaises avec le moteur Linux et erreur factuelle sur un autre essai. [Mesures](docs/ARCHITECTURE.md). Tester l’import sur téléphone, la mémoire et le micro. |
| Documents | Testée en intégration sur API 35 (b1e7652) | OCR, stockage, recherche et suppression. Valider le résumé sur téléphone. |
| Opportunités | Compilée | Un scénario daté, calcul des frais, des pertes et du tarif horaire testé. Aucun suivi commercial en ligne. |
| Dictée avec préfixe « Baka » | Compilée | Quatre tests JVM. Une seule phrase, sur demande, au premier plan. Micro réel à tester. |
| Vision embarquée, écoute permanente et préchargement web | Non démarrés | Le lecteur permet déjà une correction manuelle des passages, personnages et émotions. |

### Vérifications locales

- `node tests/chapter-discovery.test.cjs` a passé 13 contrôles. `CHROMIUM=/usr/bin/chromium node tests/chapter-browser.test.cjs` a passé 4 scénarios Playwright.
- `gradle :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug` a réussi. 32 tests JVM réussis. Lint a signalé 0 erreur et 58 avertissements, surtout des chaînes françaises à externaliser.
- `apksigner verify --verbose --print-certs` a validé la signature debug v2. `aapt dump badging` confirme `fr.baka.os`, version 3, API 26 minimum, cible 35, ARM64 et x86_64. Bibliothèques natives compressées dans l’APK.
- Pas de KVM sur la machine de compilation locale. Le workflow prévoit un émulateur API 35. Aucun résultat physique Redmi disponible.

### Suite

Vérifier le run lié au SHA envoyé et traiter tout échec avant un autre incrément. Suivre le [protocole](docs/TEST_PLAN.md) avec le modèle exact du Redmi et les versions Android et HyperOS. Contrôler en priorité le retour au lanceur d’origine, les quatre dialogues dans l’ordre et la reprise avec une voix française hors ligne. Mesurer la mémoire libre, la température et la batterie avant d’ajuster le seuil de 3 Gio de RAM disponible pour l’IA.
