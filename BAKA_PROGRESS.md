# Suivi de Baka OS

## 29 décembre 2026 · alpha05 · fiabilisation de la validation et mode léger

- `baf99dfcd2f1306f1eacd1e3c6360c5ab0953bd3` · [run 52586040771](https://github.com/yanisfounas12346-alt/nouveau-depot/actions/runs/52586040771). L’émulateur retrouve Nexus Launcher et les deux changements d’accueil réussissent. 37 tests JVM, 13 contrôles JS et 8 scénarios Chromium réussis. Lint sans erreur, 86 avertissements. Sur Android, 10 réussites sur 11. Le test de lecture par bandes, la synthèse française et l’enchaînement réussissent. Échec de `AssistedCaptureTest.onlyApprovedBoxesReachTheReader`, sans détail dans le résumé initial.
- Correctifs à vérifier. Dialogues défilables, attente des actions de validation et ciblage de chaque boîte de dialogue dans Espresso, traces d’échec XML enrichies. Conservation du lot en rotation courante, confirmation avant actualisation ou ouverture, protection des cadres fins de 32 pixels lors de la réduction. Option persistante de désactivation de Qwen sans effacer le fichier et indication dans l’assistant. Les commandes et l’OCR local restent indépendants.
- La totalité des suites doit être rejouée sur ce commit. Après succès, validation manuelle indispensable sur Redmi pour la mémoire, les interactions GeckoView, le découpage et l’écoute réelle. Aucun résultat de performance physique à ce stade.

## 29 décembre 2026 · alpha05 · initialisation de l’émulateur

- `e95214cfa4867b3ff13833bdd2ad4ae167e7433b` · [run 52584609609](https://github.com/yanisfounas12346-alt/nouveau-depot/actions/runs/52584609609). Compilation, tests JVM, lint, signature, 13 contrôles JS et 8 scénarios Chromium réussis, dont 15 images chargées et un témoin différé. Échec avant instrumentation. À 18 h 26 UTC, le journal indique `Accueil initial com.google.android.googlesdksetup/.DefaultActivity`. Cette activité d’initialisation temporaire a disparu avant le contrôle suivant. Le script attendait donc son retour après eSpeak.
- Correction isolée. Exclure aussi sdksetup puis confirmer deux fois le lanceur actif et résolu. Garder l’écran de l’émulateur allumé, tracer les activités lors d’un échec et rejouer la suite entière. La vérification de la voix locale, le changement de lanceur dans les deux sens et les tests précédents restent obligatoires.
- À vérifier après le run correctif. Protection du lot en cas de rotation ou d’actualisation, rectangles très fins et commande de désactivation du modèle texte pour les petits appareils.

## 29 décembre 2026 · alpha05 · validation des zones

- Alpha04 `25080dbf7f6a79f9fd294ad0dde8dac559e6b42f`, [CI réussie](https://github.com/yanisfounas12346-alt/nouveau-depot/actions/runs/52269717554). 33 tests JVM, 9 tests Android, 13 contrôles JavaScript et 4 scénarios Chromium. Départ alpha05 au SHA `3fa73363f7415d5a420fb3dfc3f935ca0f85c980` avec le plan priorisé et [CI réussie](https://github.com/yanisfounas12346-alt/nouveau-depot/actions/runs/52467501217).
- Retour Redmi. La capture montre 15 images candidates chargées avec un élément incertain et le bouton de chapitre grisé. Un autre essai a dépassé le délai de capture. Le modèle texte facultatif est trop lourd pour la mémoire disponible selon l’utilisateur. Le navigateur et la détection sont observés. L’OCR et l’écoute web restent à confirmer.
- Incrément en cours. Sélection manuelle visible ou par numéro, aperçus après défilement sur option, cadre et zoom, validation individuelle et finale, ordre et alertes, transfert fractionné, cache borné, OCR local par bandes et indication des zones sans texte. Le lot complet garde ses contrôles. Aucun modèle génératif nécessaire pour l’OCR.
- Vérification initiale. 13 contrôles de classification et de préparation exécutés sous V8. Suite Chromium étendue, tests JVM de géométrie, tests Android des dialogues, de la lecture partielle et des jonctions ajoutés. Vérifier la compilation, le lint, les scénarios Chromium, l’émulateur et l’APK sur le [run de ce commit](https://github.com/yanisfounas12346-alt/nouveau-depot/actions/workflows/baka-os-apk.yml?query=branch%3Abaka-os) et confronter le SHA à celui du fichier `commit.txt` de l’archive.
- Prochaine étape obligatoire après CI. [Protocole Redmi](docs/TEST_PLAN.md#alpha05--zones-ocr) sur contenu autorisé, avec mémoire, qualité des petites lettres et des bulles coupées, interruptions, ordre et écoute. Le coût total du navigateur et de ML Kit n’est pas mesuré sur l’appareil. Les restrictions du site peuvent bloquer la lecture des pixels.

## Historique vérifié les 27 et 28 décembre 2026

- `b9038d79f649610e6625a7379772aaea01476bfa` · premier lanceur facultatif et MangaVoice intégré. [CI réussie](https://github.com/yanisfounas12346-alt/nouveau-depot/actions/runs/52097088289).
- `f13c058b7d54b0f32c3ab2ee9deb81cc8266125b` · recherche accessible, compteur, état vide et clavier masqué. [CI réussie](https://github.com/yanisfounas12346-alt/nouveau-depot/actions/runs/52139713359). Intégré avant alpha02. La recherche du tiroir gère aussi les accents.

- `3995bd8a2f8de6df49fa189c9adade59a53936f6` · [run 52144883845](https://github.com/yanisfounas12346-alt/nouveau-depot/actions/runs/52144883845). Compilation, tests JVM et web, lint, signature et [archive APK](https://github.com/yanisfounas12346-alt/nouveau-depot/actions/runs/52144883845/artifacts/17990855438) réussis. APK extraite et vérifiée, SHA-256 `6c6501174257e7adb871082340408027ff9e29d3ec399f5cc45a7e6a2f6b87e9`. Échec de démarrage avant les tests Android. L’émulateur 37.3.10 ne trouvait pas `baka35.ini`. L’incrément suivant fixe les répertoires du profil et vérifie leur contenu avant le démarrage.

- `b1e7652cae0c4ff10d96259dceef823bd0870aa8` · [run 52145909517](https://github.com/yanisfounas12346-alt/nouveau-depot/actions/runs/52145909517). Émulateur Android 15 démarré, cinq tests Android réussis sur six. [Rapports](https://github.com/yanisfounas12346-alt/nouveau-depot/actions/runs/52145909517/artifacts/17991225471). La recherche du tiroir avait une hauteur nulle. L’élément d’espacement de la barre occupait toute la hauteur. L’alpha03 corrige la mesure et vérifie aussi la visibilité de la grille.

## Alpha03 · branche baka-os

Nouvel accueil illustré, correctif du tiroir et des favoris, dictée avec préfixe facultatif et enchaînement local à la demande. L’arrêt ou l’annulation empêche un démarrage différé de la lecture après un import. ExifInterface passe à 1.4.2. La CI vérifie aussi la sélection et la restauration de l’accueil sur un émulateur jetable, même en cas d’échec de l’instrumentation. Tout échec reste bloquant.

- `7d78854e0d20d84cf9a73de18f2d64f92f87b4a7` · [CI réussie](https://github.com/yanisfounas12346-alt/nouveau-depot/actions/runs/52147419462), [APK](https://github.com/yanisfounas12346-alt/nouveau-depot/actions/runs/52147419462/artifacts/17990114134) et [rapports](https://github.com/yanisfounas12346-alt/nouveau-depot/actions/runs/52147419462/artifacts/17991746289) téléchargés et contrôlés. SHA-256 APK `7e6cec10bed9016e90def17888fef70582ff0d4f2e786a5b181bf4c2aa5a3361`. Sept tests Android sur sept et 32 tests JVM sur 32, sans test ignoré. Lint sans erreur, 58 avertissements. Le tiroir, la restauration de la recherche et le retour sont fonctionnels sur API 35. L’extension en navigation privée démarre et refuse une adresse HTTP. L’installation et le lancement de Baka comme HOME ont réussi. L’accueil initial était encore `com.android.settings/.FallbackHome` au moment de la mesure. Ce retour ne démontre donc pas une restauration du lanceur habituel.

## Alpha04 · 28 décembre 2026

Date en français même si l’émulateur utilise l’anglais. Le lecteur indique la page, le passage, le personnage et le début du texte, conserve l’état de pause et signale les erreurs. La CI attend désormais un véritable lanceur système actif avant la sélection. Elle installe une voix française uniquement sur le profil de test. Deux nouveaux tests Android couvrent l’accès aux modules et le parcours des images capturées dans Chromium jusqu’à la synthèse Android et l’enchaînement. Le retour des images du navigateur est injecté par le test. La navigation complète sur un site autorisé dans GeckoView reste à évaluer.

- `2a5848d755c6cb6090617bdd6de07272bd523db8` · [run 52266882900](https://github.com/yanisfounas12346-alt/nouveau-depot/actions/runs/52266882900), [rapports](https://github.com/yanisfounas12346-alt/nouveau-depot/actions/runs/52266882900/artifacts/18038042637). APK extraite, SHA-256 `1514ec855aa32cad7a7d801af10393a825a1761e53056ef31e8670959bce057f`, signature v2 contrôlée. Compilation, lint, tests JVM et web réussis. Huit tests Android sur neuf réussis. L’AVD est passé de Nexus Launcher à Baka puis à Nexus Launcher, avec vérification de l’activité active. Le test de lecture a atteint la fin du second chapitre, avec six synthèses eSpeak dans le journal. Le test des modules a trouvé le bon taux horaire, mais Espresso n’a pas pu faire défiler la vue pour afficher le résultat en entier.

### Correctif de visibilité des résultats

Les marges des barres système et du clavier entourent maintenant la zone défilante. Après un calcul, le clavier se ferme et le résultat ou l’erreur apparaît dans la partie visible de l’écran. Dès la modification d’une hypothèse, l’ancien résultat disparaît. L’instrumentation contrôle aussi ce cas. Le test de défilement d’origine reste actif.

- `1e3feb8670a51b7fc0a12ccab90c0ea85fc363a7` · [run 52268356298](https://github.com/yanisfounas12346-alt/nouveau-depot/actions/runs/52268356298), [rapports](https://github.com/yanisfounas12346-alt/nouveau-depot/actions/runs/52268356298/artifacts/18038043592). Compilation, lint, contrôles web et 33 tests JVM réussis. Huit tests Android sur neuf réussis. Le résultat est désormais visible, avec une marge de 18 € et un taux de 12 €/h. Après avoir remplacé 90 par 0, Espresso cherchait encore le champ portant la valeur 90 pour fermer le clavier. Le rapport XML montre que le champ de durée contenait déjà 0. Le correctif sépare la fermeture du clavier du sélecteur initial et contrôle la nouvelle valeur. Le scénario de refus de la durée nulle reste obligatoire.

Le SHA de cet incrément est donné par `git log -1 --format=%H -- BAKA_PROGRESS.md`. Chaque archive CI de cette version inclut le SHA dans `commit.txt` et l’empreinte du binaire. Les contrôles locaux ci-dessous précèdent l’envoi. Consulter la [CI de la branche](https://github.com/yanisfounas12346-alt/nouveau-depot/actions/workflows/baka-os-apk.yml?query=branch%3Abaka-os) pour le résultat distant du même SHA.

| Brique | État | Preuves et prochaine vérification |
|---|---|---|
| Accueil, recherche, favoris, dossiers, réglages | Accueil, recherche et retour au lanceur système testés en intégration sur API 35 (2a5848d) | Index et filtrage testés sur JVM. Vérifier les gestes, les dossiers et le retour HyperOS. |
| MangaVoice | OCR, correction, synthèse et enchaînement testés en intégration sur API 35 (2a5848d) | Archive inversée, deux pages, quatre dialogues ordonnés. Deux JPEG capturés sur Chromium, pause, reprise en arrière-plan et fin du chapitre suivant depuis sa position mémorisée. Aucun son évalué à l’oreille. Vérifier le parcours complet sur le [chapitre original](tests/fixtures/chapitre/), de l’OCR à la reprise audio écran éteint. |
| Extension de découverte | Testée en intégration sous Chromium | Deux JPEG, refus CORS, doublon et mutation finale. Le pont Gecko est simulé. Démarrage de GeckoView 162 et extension privée testés sur API 35 (7d78854). |
| Moteur texte, mémo et assistant | Mémo et annulation de la préparation d’appel testés en intégration sur API 35 (b1e7652) | Commandes, erreurs et annulation testées sur JVM. Deux réponses françaises avec le moteur Linux et erreur factuelle sur un autre essai. [Mesures](docs/ARCHITECTURE.md). Tester l’import sur téléphone, la mémoire et le micro. |
| Documents | Testée en intégration sur API 35 (b1e7652) | OCR, stockage, recherche et suppression. Valider le résumé sur téléphone. |
| Opportunités | Compilée | Calcul des frais, des pertes et du tarif horaire testé sur JVM. Retester la visibilité du résultat et des erreurs sur Android. Aucun suivi commercial en ligne. |
| Dictée avec préfixe « Baka » | Compilée | Quatre tests JVM. Une seule phrase, sur demande, au premier plan. Micro réel à tester. |
| Vision embarquée, écoute permanente et préchargement web | Non démarrés | Le lecteur permet déjà une correction manuelle des passages, personnages et émotions. |

### Vérifications locales

- `node tests/chapter-discovery.test.cjs` a passé 13 contrôles. `CAPTURE_DIR=tests/fixtures/capture CHROMIUM=/usr/bin/chromium node tests/chapter-browser.test.cjs` a passé 4 scénarios Playwright.
- `gradle :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug` a réussi. 33 tests JVM réussis. Lint a signalé 0 erreur et 58 avertissements, surtout des chaînes françaises à externaliser.
- `apksigner verify --verbose --print-certs` a validé la signature debug v2. `aapt dump badging` confirme `fr.baka.os`, version 4, API 26 minimum, cible 35, ARM64 et x86_64. Bibliothèques natives compressées dans l’APK.
- Pas de KVM sur la machine de compilation locale. Le workflow prévoit un émulateur API 35. Aucun résultat physique Redmi disponible.

### Suite

Vérifier le run lié au SHA envoyé et traiter tout échec avant un autre incrément. Suivre le [protocole](docs/TEST_PLAN.md) avec le modèle exact du Redmi et les versions Android et HyperOS. Contrôler en priorité le retour au lanceur d’origine, les quatre dialogues dans l’ordre et la reprise avec une voix française hors ligne. Mesurer la mémoire libre, la température et la batterie avant d’ajuster le seuil de 3 Gio de RAM disponible pour l’IA.
