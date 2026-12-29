# Baka OS · 0.1.0-alpha05

Lanceur Android facultatif en français, avec assistant, documents et lecteur MangaVoice. L’application `fr.baka.os` fonctionne aussi depuis son icône. Android 8 ou ultérieur et système 64 bits ARM64 ou x86_64 requis. La compatibilité avec chaque modèle Redmi reste à mesurer.

## Lire uniquement les zones validées

1. Dans **MangaVoice → Navigateur · zones OCR**, ouvrir une page HTTPS que tu es autorisé à traiter. L’OCR fonctionne sans Qwen. Dans **Baka → Gérer le modèle**, cocher **Mode léger · désactiver Qwen** pour conserver les commandes locales sans charger le modèle de texte. Ce réglage conserve le fichier. **Supprimer la copie de Baka** libère son espace de stockage.
2. Centrer une image puis toucher **Zone OCR**. Pour examiner une image chargée entière, choisir son numéro dans **Pages détectées**. Une image incertaine ailleurs peut bloquer la lecture du lot complet. Les deux parcours de sélection restent accessibles.
3. Toucher **Voir l’aperçu**. Glisser les coins pour garder les bulles entières. **Zoom +** agrandit l’aperçu, **Tout** rétablit le cadre initial. **Valider** ajoute une zone, **Rejeter** efface l’essai. Un deuxième appui confirme un risque de lacune ou de chevauchement.
4. Faire défiler à la main et recommencer. Avec l’option d’aperçu après défilement, attendre l’arrêt du mouvement. Chaque zone reste à valider. **Mes zones** affiche l’ordre et permet de retirer la dernière sélection.
5. Choisir **Mes zones → Valider et lire** pour lancer l’OCR local et la voix française. Chaque zone correspond à un numéro dans le chapitre. Contrôler le texte et les erreurs de lecture dans **Texte**.

La sélection est temporaire. Terminer le lot avant de quitter le lecteur. **Actualiser** et **Ouvrir** demandent confirmation avant d’effacer les extraits. Android peut mettre fin à la session sous pression mémoire. Pour les très longues images, travailler en plusieurs extraits et vérifier les jonctions. Le navigateur doit pouvoir lire les pixels de l’image. Si le site les bloque, utiliser l’import d’un fichier autorisé. Aucun test sur un site tiers ni sur un Redmi physique ne confirme encore ce parcours.

## Essayer sur un téléphone

1. Dans [GitHub Actions](https://github.com/yanisfounas12346-alt/nouveau-depot/actions/workflows/baka-os-apk.yml?query=branch%3Abaka-os), choisir le run du commit visé sur `baka-os`. Télécharger **Baka-OS-APK** puis extraire le ZIP. Comparer `commit.txt` et l’empreinte de l’APK avec `app-debug.apk.sha256`. GitHub peut demander une connexion.
2. Ouvrir `app-debug.apk` depuis le gestionnaire de fichiers. Si Android le demande, autoriser cette source pour l’installation puis retirer l’autorisation. Respecter les restrictions de l’appareil.
3. Ouvrir **Baka OS** comme application. Essayer la recherche, **Organiser**, puis **MangaVoice**. Les favoris créent des raccourcis. Le même nom de dossier regroupe plusieurs applications.
4. Si cet accueil convient, choisir **Réglages → Choisir Baka comme accueil** et accepter le rôle Android. Aucun root ni flash requis.
5. Pour revenir à HyperOS, utiliser **Réglages → Revenir au lanceur d’origine** puis sélectionner le lanceur système. Autre accès possible dans les réglages Android des applications par défaut, rubrique écran d’accueil. Vérifier la touche Accueil avant de désinstaller Baka OS via les informations de l’application.

La désinstallation efface les données privées, les chapitres, les documents et le modèle importé. Conserver les originaux et exporter le mémo utile avant toute suppression. Deux APK de débogage signées avec des clés différentes ne se mettent pas à jour l’une sur l’autre. En cas de conflit, conserver l’installation et vérifier le certificat et la provenance.

## Premiers essais

- **Baka** comprend « heure », « ouvre Photos », « réglages » et « aide ». La dictée démarre sur demande avec un moteur local compatible dès Android 12. L’option **Dire « Baka » puis une demande** écoute une seule phrase, pendant 30 secondes au maximum. Relire le texte avant de l’envoyer. Le micro est révocable dans les autorisations Android. Les brouillons et le clavier téléphonique passent par une confirmation puis par l’application système. Le mémo est enregistré explicitement et exportable.
- **Modèle facultatif**. Ouvrir **Baka → Gérer le modèle**. Le navigateur propose Qwen3 0,6B INT4, 331 Mio sous Apache 2.0. Revenir dans Baka et sélectionner le fichier. L’application vérifie sa taille et son empreinte avant installation. Compter environ 700 Mio pour les deux copies et au moins 3 Gio de RAM disponible au lancement. Les réponses peuvent contenir des erreurs. Les commandes locales restent disponibles sans modèle.
- **Documents** extrait le texte d’une image choisie, jusqu’à 16 Mio. Relire avant d’enregistrer. Recherche locale dans 50 textes au maximum. Le résumé facultatif traite seulement le début du texte.
- **MangaVoice** accepte images, CBZ et ZIP autorisés. Installer une voix française hors ligne dans Android. Importer le chapitre de test, vérifier les passages via **Texte**, corriger si besoin puis écouter. Le lecteur affiche la page, le passage, le personnage et le début du texte pendant l’écoute et les pauses. Pendant la lecture ou une pause, **Choisir le chapitre suivant** permet d’enchaîner une seule fois sur un chapitre déjà importé à sa position enregistrée. Annuler le choix ou arrêter la lecture pour y renoncer. La capture web HTTPS repose sur GeckoView et respecte CORS. La détection peut manquer des pages différées. Aucun site tiers validé.
- **Opportunités** simule le coût et la marge d’une prestation de transcription. Le barème est sourcé et daté. Le tarif, la demande et le temps de travail sont des hypothèses. Aucune vente automatique.

## Confidentialité et limites

L’OCR embarqué traite les images sur le téléphone. ML Kit peut envoyer des métriques techniques à Google. Les fournisseurs de fichiers, les navigateurs et les moteurs vocaux sont des logiciels distincts. Pour les fichiers MangaVoice, un serveur de vision HTTPS configuré manuellement peut recevoir les images, le texte et du contexte si l’option est cochée pour cet import. Les captures Gecko suivent le parcours OCR local. Effacer l’adresse et le modèle dans les réglages de MangaVoice pour oublier le serveur.

La vision locale, l’identification automatique persistante des personnages, l’écoute permanente et le préchargement web de chapitres restent à développer. La qualité audio, le verrouillage de l’écran et les performances sous HyperOS demandent un essai physique. Voir [le suivi](BAKA_PROGRESS.md), [le protocole de test](docs/TEST_PLAN.md), [les décisions techniques](docs/ARCHITECTURE.md) et [les licences](THIRD_PARTY_NOTICES.md).

Le [protocole de validation](docs/TEST_PLAN.md) distingue le test de l’extension privée Gecko, la capture dans Chromium et l’écoute sur émulateur. Les tests Android nécessitent un profil jetable, les deux JPEG générés par Playwright et une voix française hors connexion.

## Compiler et signer

Utiliser JDK 25 pour les classes de LiteRT-LM, sources Java 17, Gradle 9.6.1, plugin Android 9.5.3, SDK 37.2 et cible 35. Depuis la branche `baka-os` uniquement, avec `ANDROID_HOME` configuré et Node.js installé, exécuter les commandes suivantes.

```bash
sdkmanager 'platform-tools' 'platforms;android-37.2' 'build-tools;36.0.0' 'build-tools;37.0.0'
node tests/chapter-discovery.test.cjs
gradle --no-daemon :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug
apksigner verify --verbose --print-certs app/build/outputs/apk/debug/app-debug.apk
```

Pour une future version signée, utiliser **Build → Generate Signed Bundle / APK → APK** dans Android Studio, choisir le module `app`, un keystore privé hors du dépôt, puis la variante `release`. Conserver clé, alias et sauvegarde des mots de passe dans un coffre privé. Vérifier le certificat avec `apksigner`. Pour chaque mise à jour, conserver le même identifiant et la même clé, augmenter `versionCode` et tester la migration sur un profil dédié. Une clé de production différente de la clé debug exige une stratégie de migration des données. Aucune publication automatique.
