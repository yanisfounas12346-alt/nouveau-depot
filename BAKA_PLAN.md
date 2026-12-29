# Baka OS — plan de développement
Objectif : surcouche Android premium, sans root, sans bootloader déverrouillé, sans effacement, HyperOS conservé. APK distincte de MangaVoice (fr.baka.os). Ne jamais modifier main ni mangavoice. Base : MangaVoice alpha04, compilation réussie, fonctionnement réel non validé. GeckoView ancien réservé au test : mettre à jour avant usage courant.
## Étapes et portes de validation
1. Socle lanceur, liste des applications, accès MangaVoice, CI build/lint.
2. Interface premium, navigation, réglages, retour au lanceur d'origine, accessibilité.
3. Auditer licences et compatibilité Omalauncher/Lawnchair/Buddy avant toute réutilisation. Préférer composants minimaux compatibles.
4. Moteur IA local mutualisé, benchmarks sur appareil, sans API payante obligatoire.
5. Mémoire locale avec effacement, assistant français, permissions explicites. Écran verrouillé : respecter Android.
6. Actions Android via API officielles et consentement, confirmations avant actions sensibles. Pas de contournement de sécurité.
7. MangaVoice : tester pages autorisées, OCR, narration, hors ligne, CORS respecté. Mise à niveau GeckoView.
8. Opportunités : sources légitimes, résultats vérifiés, pas de promesses de revenus ou dépenses automatiques.
9. Sécurité, performances, autonomie, tests d'intégration et manuels sur Redmi.
10. APK candidate, documentation, tests utilisateur, finalisation.
## Règles d'itération
Vérifier CI correspondant au SHA courant. Si en cours, ne pas empiler de modifications. Si échec, corriger la cause et relancer, sans désactiver les tests. Si succès, avancer d'un incrément vérifiable. Un test de compilation ne prouve pas le fonctionnement sur téléphone. Consigner commit, tests, limites, prochaine étape dans BAKA_PROGRESS.md. Arrêter lorsque la validation manuelle est indispensable ou le projet terminé. Ne pas dépenser d'argent ni publier hors dépôt sans accord.

## Alpha05 — priorité approuvée le 29 décembre 2026
Retour Redmi : navigateur et découverte fonctionnels, lecture activée, capture interrompue par délai dépassé ; OCR/audio web non validés.
Capture assistée pour contenus autorisés : zone sélectionnable, défilement manuel, capture sur commande puis automatique optionnelle, aperçu, annulation, compteur, progression, cache disque borné et traitement séquentiel. Résolution native, zoom local, bandes chevauchantes, ordre, doublons et lacunes ; signaler les textes illisibles sans invention. Respecter CORS, protections et droits ; conserver import local et direct autorisé. Tester grandes pages originales, petits caractères, interruptions, doublons, bulles coupées et mémoire. Validation physique Redmi obligatoire avant de déclarer le parcours fonctionnel.
Après validation : format manga→roman→audio local versionné, références aux planches, dialogues fidèles, narration, personnages, émotions, confiance, voix, mémoire interchapitres, correction manuelle, tests anti-hallucination, préchargement autorisé, vision locale et multivoix. Auditer licences et conditions avant collecte.

## Alpha06 — MangaVoice Lite (priorité remplaçant Alpha05)
Retour physique Redmi : Alpha05 refusée, navigateur visible mais aucune lecture ni voix. Cause non établie. CI précédente verte ne vaut pas validation physique.
Objectif : préparer un chapitre avant conduite, puis écouter hors connexion via Bluetooth, écran verrouillé. Parcours isolé sans Qwen ni GeckoView requis. Import CBZ/images et HTTP direct uniquement pour sources autorisées. Streaming disque borné, décodage régional par bandes chevauchantes, OCR latin local séquentiel hors UI, ordre et lacunes explicites. Synthèse française en fichiers audio, Media3 avec session, notification et reprise. Libérer ressources avant lecture. Diagnostic exportable et tests indépendants voix/OCR. Auditer Mihon/Yomihon et licences des modèles avant réutilisation; aucune intégration AnimeSamaApi sans autorisation et compatibilité vérifiées. Mesurer PSS total et par processus, pics RAM, jank, temps, erreurs et batterie; fixtures originales grandes images, faible RAM, interruptions et 60 min de lecture. Narration premium reportée. Validation physique Redmi obligatoire; aucun résultat inventé. Préserver main et mangavoice, aucun contournement ni dépense.
Premier incrément : inventaire des composants existants, tests voix et OCR indépendants, puis import local borné avant toute source HTTP.
