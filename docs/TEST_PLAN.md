# Protocole de validation de Baka OS

Consigner les résultats dans [BAKA_PROGRESS.md](../BAKA_PROGRESS.md). Pour chaque essai, relever la date, le SHA complet, l’origine de l’APK, son empreinte SHA-256, l’appareil, la version Android et le résultat observé. Utiliser les états **réussi**, **échoué**, **bloqué** ou **non exécuté**. Joindre une trace anonymisée en cas d’échec. Indiquer l’étape exacte atteinte, notamment le dernier passage lu.

## 1. Contrôles sur le même commit

Depuis la racine de la branche `baka-os`, utiliser le JDK, Gradle et les paquets SDK du [workflow Baka OS](../.github/workflows/baka-os-apk.yml). Le poste de test doit aussi disposer de Node.js et de Python 3.

```bash
git status --short --branch
git rev-parse HEAD
node tests/chapter-discovery.test.cjs
mkdir -p tests/fixtures/capture
CAPTURE_DIR=tests/fixtures/capture node tests/chapter-browser.test.cjs
gradle --no-daemon :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug
apksigner verify --verbose --print-certs app/build/outputs/apk/debug/app-debug.apk
sha256sum app/build/outputs/apk/debug/app-debug.apk
python3 tests/fixtures/chapitre/cbz.py Retour-au-port.cbz
python3 -m zipfile -t Retour-au-port.cbz
```

Le rapport JUnit est dans `app/build/reports/tests/testDebugUnitTest/index.html`. Consulter aussi `app/build/reports/lint-results-debug.html`. Sur GitHub Actions, ouvrir le run de ce SHA, contrôler le résultat de chaque étape et télécharger l’artefact `Baka-OS-APK`. Vérifier l’APK extraite avec `apksigner` et relever sa propre empreinte. Les clés de débogage peuvent différer entre machines et entre compilations CI.

Pour tester la découverte dans un navigateur, utiliser Node.js avec le module `playwright` et son Chromium installé, puis exécuter `node tests/chapter-browser.test.cjs`. Pour un Chromium déjà disponible, définir `CHROMIUM` avec le chemin de son exécutable. Les requêtes sont interceptées localement. Les quatre cas attendus sont la transmission de deux JPEG, le blocage des doublons, l’interruption pour refus CORS et l’interruption après modification du document. La messagerie native Gecko est simulée dans ce test.

## 2. Émulateur Android

Utiliser d’abord un émulateur x86_64 API 35 sur un profil de test vide et déverrouillé. Si possible, reprendre les tests sur API 26 pour le seuil de compatibilité et sur une version Android récente pour les rôles et les marges système. Laisser uniquement l’émulateur de test connecté pendant l’instrumentation. Les tests exigent un profil sans mémo et sans chapitre. Ils manipulent un mémo de démonstration et des textes temporaires. Préparer les deux JPEG avec la commande Playwright de la section 1 avant de compiler le paquet de tests. Installer et choisir sur ce profil une voix TTS française locale. L’émulateur de la CI utilise eSpeak NG 1.52.0. Sur un autre profil jetable, une voix différente peut modifier la durée du test.

Le script `tests/ci-emulator.sh` est réservé aux machines hébergées par GitHub et s’arrête hors de cet environnement. Il attend un lanceur actif distinct de l’activité transitoire FallbackHome, initialise la voix locale, exécute les tests et réinstalle l’APK archivée. Il sélectionne les deux accueils tour à tour, vérifie le composant Android résolu et l’activité réellement active, puis conserve `home.png` dans les rapports. La sélection via la boîte de dialogue et le retour HyperOS demandent encore un essai manuel.

```bash
adb devices -l
adb shell getprop ro.product.cpu.abilist
adb shell getprop ro.build.version.sdk
gradle --no-daemon :app:connectedDebugAndroidTest
```

Vérifier le nombre de cas effectivement exécutés et les échecs dans `app/build/reports/androidTests/connected/`. Conserver les rapports XML de `app/build/outputs/androidTest-results/connected/`. La tâche `assembleDebugAndroidTest` produit le paquet de tests. Leur exécution requiert une cible Android.

| Suite | Contrôles à retrouver dans le rapport |
|---|---|
| ModulesIntegrationTest | Depuis la carte Baka puis les raccourcis Documents et Opportunités, valider le retour à l’accueil, un calcul, le retrait du résultat périmé après modification puis le refus d’une durée nulle. |
| MangaPlaybackTest | Transmettre les JPEG du canevas Chromium au point de retour Android du navigateur. Vérifier les quatre passages, la pause au deuxième, la reprise, l’enchaînement à la position mémorisée du chapitre suivant et la remise à zéro après la fin des deux lectures. |
| HomeIntegrationTest | Tiroir, recherche vide de résultats, maintien de la requête après recréation, retour à l’accueil, ouverture du lecteur et menu de sélection du lanceur. |
| AssistantIntegrationTest | Saisie clavier, annulation d’un appel préparé, permission micro inchangée, mémo après recréation, modification et effacement. La confirmation préalable de dictée est testée si le moteur local est disponible et le micro refusé. |
| DocumentsIntegrationTest | OCR ML Kit sur la première image originale, enregistrement et recherche d’un texte, résultat vide, suppression confirmée. |
| MangaChapterTest | Archive inversée, tri des pages, OCR ML Kit, ordre des quatre passages, relecture, correction, refus d’une correction obsolète et suppression de la progression. |
| GeckoIntegrationTest | Démarrage du moteur privé et de l’extension embarquée, rejet d’une adresse HTTP et capture désactivée sans pages. |

Le test audio emploie le moteur TTS du système et attend les callbacks de fin de synthèse du service de lecture. L’activité passe à l’arrière-plan après la reprise. La sortie sonore de l’émulateur est désactivée. Évaluer la prononciation, le volume, la latence perçue et le verrouillage sur un téléphone. La jonction entre le navigateur et l’application est réalisée par le test. La capture par une session Gecko réelle avec le site ouvert reste à essayer.

Terminer par un lancement depuis l’icône et les parcours ci-dessous. Pour vérifier manuellement une APK sur un émulateur vierge, utiliser `adb install chemin/vers/app-debug.apk` puis `adb shell am start -W -n fr.baka.os/fr.mangavoice.app.BakaHomeActivity`. Une erreur de signature impose de vérifier la provenance et le certificat avant toute opération sur une installation existante.

## 3. Accueil et retour au lanceur système

1. Ouvrir Baka OS depuis son icône. Vérifier l’heure, la date, la recherche, les contrôles de navigation et l’accès aux réglages Android. Au premier lancement, le clavier reste masqué.
2. Ouvrir la recherche. Essayer une partie d’un nom réellement présent, sa variante sans accents ou en majuscules et une chaîne absente. Contrôler le compteur et l’état vide. Ouvrir une application, revenir, fermer le clavier et effacer la recherche.
3. Via **Organiser**, mettre deux applications en favori, les ranger sous le même nom de dossier, puis rouvrir le lanceur. Vérifier chaque raccourci. Retirer un favori et déplacer une application dans un autre dossier. Le dossier vide disparaît après le retrait du dernier membre.
4. Ouvrir successivement Baka, MangaVoice, Documents et Opportunités. Vérifier les retours matériel, gestuel et à l’écran, notamment après une recherche. Refaire le parcours en portrait, en paysage, avec une grande police puis TalkBack. Vérifier le focus, les libellés, les boutons et l’absence de chevauchement avec le clavier, les barres et l’encoche.
5. Repérer le lanceur système dans les applications par défaut. Dans **Réglages → Choisir Baka comme accueil**, annuler le premier choix et vérifier que l’ancien accueil fonctionne toujours. Sur le profil de test, accepter ensuite le rôle proposé par Android. Appuyer sur Accueil depuis une autre application et depuis un module Baka.
6. Dans **Réglages → Revenir au lanceur d’origine**, sélectionner le lanceur système. Vérifier le retour depuis deux applications. Si HyperOS masque ce choix, essayer le menu système des applications par défaut et consigner le chemin et la restriction exacts. Effectuer cette vérification avant toute désinstallation.

## 4. MangaVoice, de la page à l’écoute

Le chapitre original **Retour au port**, sous CC0, est dans [tests/fixtures/chapitre](../tests/fixtures/chapitre/). Les entrées du CBZ sont volontairement inversées. L’ordre attendu, de droite à gauche sur chaque page, est le suivant.

| Page | Premier passage | Deuxième passage |
|---|---|---|
| 1 | La nuit tombe. | Tu vois la lune ? |
| 2 | Elle brille déjà ! | Rentrons au port. |

### Import et lecture hors ligne

1. Copier le CBZ et les deux PNG dans le dossier de test local. Installer une voix Android française hors ligne si disponible. Laisser les champs du serveur de narration vides. Couper les données et le Wi-Fi.
2. Dans **MangaVoice → Importer un chapitre**, sélectionner le CBZ, le nommer et confirmer. Contrôler les deux pages puis les quatre passages dans **Texte**. Noter les écarts de ponctuation, d’accents, de découpage et d’ordre avant correction. Refaire le test avec les deux images individuelles et le partage Android.
3. Corriger un passage, son personnage et son émotion, enregistrer et rouvrir. Contrôler la persistance. Vérifier le refus d’un texte vide. Avec une seule voix locale installée, plusieurs personnages peuvent partager le même timbre.
4. Toucher **Écouter**, puis **Pause** pendant le deuxième passage. Tester précédent et suivant en pause, revenir au deuxième, quitter puis rouvrir le chapitre. Confirmer la reprise au passage mémorisé et le retour au début après lecture complète.
5. Ralentir la voix pour le test de verrouillage. Démarrer la lecture au premier plan, verrouiller l’écran et essayer les commandes multimédias proposées par Android. Vérifier la réaction à une perte de focus audio. Relever les interruptions propres à HyperOS, la présence de la notification et le comportement après déverrouillage normal. Répéter hors connexion après redémarrage de l’application.
6. Sur un profil dépourvu de voix française locale, vérifier le message de récupération et l’accès au texte. Tester aussi un ZIP vide, une image corrompue, un import annulé, une rotation pendant l’OCR et un nouvel import après erreur. Contrôler l’absence de chapitre partiel, de blocage et de fermeture inattendue. Supprimer uniquement les chapitres de test après confirmation.

7. Préparer deux exemplaires du chapitre avec des titres différents. Sur le second, mémoriser une position intermédiaire. Pendant la lecture du premier, sélectionner le second et vérifier la reprise à sa position puis l’arrêt. Refaire le test en annulant le choix, puis en arrêtant la lecture avant la fin. Vérifier également qu’une transcription partagée dont on annule l’import ne démarre aucune lecture.

### GeckoView sur Android

Utiliser une origine HTTPS de test autorisée, avec certificat valide, qui sert ensemble `index.html`, `page-1.png` et `page-2.png`. Les URL internes de Playwright ne sont résolues que pendant le test Chromium. En l’absence d’une origine contrôlée, marquer ce parcours bloqué et réaliser le parcours CBZ.

1. Dans **Navigateur Firefox (test)**, essayer une adresse HTTP et vérifier son refus. Ouvrir l’URL HTTPS de la fixture. Faire défiler les deux pages et attendre un lot stable. Contrôler les dimensions et le nombre via **Pages détectées**.
2. Toucher **Écouter les pages chargées**, annuler et contrôler la bibliothèque. Recommencer en saisissant trois pages attendues. La capture doit être refusée. Réessayer avec deux et confirmer. Vérifier le retour au lecteur, l’ordre du texte, la lecture et la reprise hors connexion.
3. Sur des variantes contrôlées, introduire une image en double, une page en attente, une mutation pendant la capture et une image d’une seconde origine sans autorisation CORS. Attendre un refus ou une interruption sans import partiel. Tester aussi l’annulation de la capture. Conserver les protections du navigateur.
4. Si un serveur de test HTTPS autorisé est disponible, vérifier avec ses journaux que l’import local et le parcours Gecko ne lui adressent aucune page par défaut. Pour tester l’option de narration, utiliser uniquement les images CC0 et accepter explicitement l’envoi à l’import. Simuler une indisponibilité, vérifier le repli OCR puis contrôler que le prochain import redemande le choix. Vider les deux champs du serveur.

## 5. Assistant, documents et simulation

| Parcours | Manipulation et comportement attendu |
|---|---|
| Commandes locales | En mode avion et sans modèle, saisir « heure », « date », « aide », « cherche Photos », « réglages » et « MangaVoice ». Vérifier l’heure et la date de l’appareil, le tiroir filtré et les destinations. Une question libre indique l’absence du modèle. |
| Actions sensibles | Saisir « appelle 0100000000 », « SMS 0100000000 essai » et « mail test@example.org essai ». Vérifier le destinataire et annuler chaque préparation. Sur émulateur, on peut ouvrir le composeur après confirmation puis le fermer sans action. Aucun appel ni envoi ne doit partir. |
| Dictée | Vérifier le repli clavier si la reconnaissance locale est indisponible. Sur appareil compatible API 31+, refuser la permission système, vérifier le clavier, puis autoriser la dictée et la démarrer explicitement. Contrôler l’indicateur micro, la transcription modifiable avant envoi, l’arrêt manuel, la sortie de l’écran et la révocation depuis Android. |
| Phrase avec « Baka » | Tester le refus et l’accord explicite. Dire « Baka, quelle heure est-il ? » puis essayer sans le premier mot lors d’une autre session. Seule la première demande doit être proposée à la relecture. Vérifier l’arrêt au bout de 30 secondes au plus et en verrouillant l’écran. |
| Voix et mémo | Tester **Lire la réponse** hors connexion. Écrire un mémo fictif, le corriger, le rouvrir, effacer le fil puis vérifier que le mémo persiste. Exporter le texte dans un dossier local et le relire. Confirmer la suppression du mémo puis vérifier que l’export reste indépendant. |
| Modèle local | Dans **Gérer le modèle**, vérifier source, licence, taille, empreinte et RAM disponible avant tout téléchargement. Annuler un import, puis fournir un fichier incorrect. Après import du fichier exact, tester hors connexion une question courte, l’annulation, une seconde requête et la suppression de la copie de Baka. Si la RAM est insuffisante, vérifier le message et le retour aux commandes locales. |
| Documents | Importer le premier PNG, annuler l’aperçu, recommencer et corriger le texte avant sauvegarde. Chercher « LUNE », puis une chaîne absente. Vérifier la suppression confirmée. Tester une image dépassant 16 Mio et l’accès au résumé avec puis sans modèle. Comparer le résumé avec le début du texte, qui constitue l’extrait transmis au moteur local. |
| Opportunités | Avec 25 € facturés, 2 € de frais et 90 minutes, attendre 20 € après commission, 18 € de marge, 12 €/h et 2,50 € de seuil de couverture des frais. Essayer zéro minute et des coûts supérieurs aux recettes. Vérifier le message de saisie et la perte affichée. |

## 6. Mesures sur Redmi

Relever le modèle exact, le SoC, la RAM physique et disponible, le stockage libre, les versions Android et HyperOS, le moteur vocal et la langue installée. Garder luminosité, volume, connectivité et réglages d’économie d’énergie identiques pour les comparaisons. Ne pas provoquer de surchauffe.

- Chronométrer trois démarrages à froid et trois retours à chaud. Noter la médiane, le maximum, les blocages et le délai avant que la recherche réponde.
- Relever la mémoire au repos, pendant l’OCR, pendant la génération et après fermeture de chaque module. Pour l’IA, chronométrer de l’envoi au premier fragment puis à la fin de la réponse. Vérifier la qualité du français et toute erreur factuelle.
- Comparer deux périodes de même durée, par exemple quinze minutes au repos et quinze minutes d’écoute répétée écran verrouillé. Noter le pourcentage de batterie initial et final, la chauffe et les interruptions. Répéter sur batterie, sans câble de charge. Comparer le stockage avant import, après conversion puis après suppression.

Si le débogage USB est déjà autorisé sur le matériel de test, ces commandes complètent les observations. Relever les différences entre les processus de l’application et du navigateur.

```bash
adb shell dumpsys meminfo fr.baka.os
adb shell dumpsys gfxinfo fr.baka.os framestats
adb shell dumpsys battery
adb shell dumpsys thermalservice
```

Suspendre la qualification en cas de crash reproductible, de blocage du retour au lanceur système, d’action sensible sans confirmation, de transfert inattendu de contenu ou de perte de données. Documenter les étapes, l’état initial et le résultat attendu avant de retester la correction sur le même matériel.

## Alpha05 · zones OCR

- Exécuter les suites existantes et vérifier les quatre scénarios Chromium supplémentaires sur les PNG CC0. Pour 15 images chargées et un témoin différé, le lot reste incomplet et une seule zone visible arrive avec un JPEG valide. Vérifier également l’image entière choisie en deuxième position, le refus CORS et le retrait de l’image en cours de capture.
- Contrôler ZonePlanTest sur JVM et les deux nouveaux tests Android. AssistedCaptureTest simule les messages Gecko et manipule les vrais dialogues, le fichier et le résultat d’activité. StripOcrTest fait lire à ML Kit une grande image synthétique, avec texte de 32 pixels dans le recouvrement, mot hors cadre, contrôle de l’ordre, rectangle invalide et annulation.
- Dans les réglages du modèle, cocher le mode léger et rouvrir l’assistant. Vérifier la commande MangaVoice et la réponse à une question libre. Sur matériel compatible, décocher pour réactiver le fichier installé. Vérifier que le fichier est conservé.
- Sur Redmi physique, relever RAM disponible et pic par processus avec les outils Android si autorisés, durée, chauffe et taille du cache. Refaire trois lots sans Qwen, dont un avec une vingtaine de zones. Tester le changement d’application pendant un transfert, la perte de connexion après chargement, l’annulation, le refus des doublons, le retrait, la rotation et le nettoyage du cache. Vérifier que le compteur et les actions restent lisibles avec gros caractères.
- Déplacer les coins, zoomer et revenir à la vue entière. Comparer les textes attendus au début, à la jonction et à la fin de deux bandes, puis couper exprès une bulle et noter toute omission ou répétition. Essayer une zone blanche, une lacune, un retour arrière et une zone répétée. Vérifier qu’aucune lecture ne démarre avant la confirmation finale. Sur contenu autorisé, documenter séparément détection, aperçu, cadre validé, OCR, correction, voix française hors ligne et reprise. Ne pas conclure à la compatibilité du site sur la base de la seule détection.
