# Baka OS — composants tiers

Inventaire des dépendances directes de l’application et des outils de test au 28 décembre 2026. Pour les décisions techniques et les contrôles sur téléphone, consulter [l’architecture](docs/ARCHITECTURE.md).

## Composants de l’application

### GeckoView

Mozilla et contributeurs, `org.mozilla.geckoview:geckoview:162.0.20261218144139`. Moteur de navigation distribué sous [Mozilla Public License 2.0](https://www.mozilla.org/MPL/2.0/) avec composants sous d’autres licences. Le [POM de Mozilla](https://maven.mozilla.org/maven2/org/mozilla/geckoview/geckoview/162.0.20261218144139/geckoview-162.0.20261218144139.pom) indique la [révision source correspondante](https://hg.mozilla.org/releases/mozilla-release/rev/b9752a64d66f3a56ba7c6ae2811da23650f41a50). Les [sources Java de l’AAR](https://maven.mozilla.org/maven2/org/mozilla/geckoview/geckoview/162.0.20261218144139/geckoview-162.0.20261218144139-sources.jar) sont également publiées.

L’archive `assets/omni.ja` de l’AAR contient les notices du moteur dans `chrome/toolkit/content/global/license.html` et celles des ressources PDF.js sous `chrome/pdfjs/content/web/`. Les conserver et rendre l’accès au code source correspondant explicite lors de la redistribution. L’extension de détection est propre à MangaVoice. L’intégration n’implique aucune approbation par Mozilla.

### OCR Google ML Kit

Google, `com.google.mlkit:text-recognition:16.0.1`, modèle latin [intégré à l’application](https://developers.google.com/ml-kit/vision/text-recognition/android). Le [POM](https://dl.google.com/dl/android/maven2/com/google/mlkit/text-recognition/16.0.1/text-recognition-16.0.1.pom) renvoie aux [conditions ML Kit](https://developers.google.com/ml-kit/terms) et, par incorporation, aux [conditions des API Google](https://developers.google.com/terms).

Google indique que l’analyse des images et le résultat de l’OCR restent sur l’appareil. Le SDK peut contacter Google pour des mises à jour et transmettre des métriques d’utilisation et de performance. Informer les utilisateurs de cette collecte et vérifier les obligations de consentement et de déclaration applicables avant distribution. Ce point est distinct de la navigation HTTPS et de tout éventuel traitement par un serveur choisi par l’utilisateur.

### AndroidX ExifInterface

Google et contributeurs AndroidX, `androidx.exifinterface:exifinterface:1.4.2`, Apache 2.0. Le module Documents utilise l’orientation EXIF pour les photos importées. [Versions et sources](https://developer.android.com/jetpack/androidx/releases/exifinterface).

### LiteRT-LM

Google et contributeurs, `com.google.ai.edge.litertlm:litertlm-android:0.21.0`, [Apache License 2.0](https://github.com/google-ai-edge/LiteRT-LM/blob/v0.21.0/LICENSE). Le [POM Android](https://dl.google.com/dl/android/maven2/com/google/ai/edge/litertlm/litertlm-android/0.21.0/litertlm-android-0.21.0.pom) déclare notamment LiteRT YNNPACK et GPU 2.5.0, Kotlin Reflect, coroutines et Gson. La tâche Gradle `copyLiteRtNotices` reprend `LICENSE` et `THIRD_PARTY_NOTICE.txt` de l’[AAR officiel](https://dl.google.com/dl/android/maven2/com/google/ai/edge/litertlm/litertlm-android/0.21.0/litertlm-android-0.21.0.aar) dans les ressources `assets/litert-lm/`. Conserver ces deux fichiers avec le binaire distribué.

## Poids facultatifs

Les poids du modèle texte sont importés séparément. [Qwen3-0.6B](https://huggingface.co/Qwen/Qwen3-0.6B), équipe Qwen, et [conversion INT4 LiteRT Community](https://huggingface.co/litert-community/Qwen3-0.6B-int4/tree/677c3daa175e7950962460ef052355a7f92e3049), sous [Apache License 2.0](https://huggingface.co/Qwen/Qwen3-0.6B/blob/main/LICENSE). La révision, la taille et l’empreinte du fichier sont indiquées dans [l’architecture](docs/ARCHITECTURE.md#profil-initial-et-vérification). Les voix Android et packs de dictée sont fournis séparément par le système ou le moteur installé par l’utilisateur.

## Dépendances de test

La CI utilise sur l’émulateur jetable l’[APK officiel eSpeak NG 1.52.0](https://github.com/espeak-ng/espeak-ng/releases/tag/1.52.0) pour sa synthèse française hors ligne. [Sources et licence GPL version 3 ou ultérieure](https://github.com/espeak-ng/espeak-ng/tree/1.52.0). Le script vérifie le SHA-256 `741b46abf84d843f9b0cce80136f60ffee9b9fe591601b9701aa2a9ff99c9ddf`, la signature Android et la présence du dictionnaire français. Aucun composant eSpeak n’est intégré à Baka OS ni redistribué dans ses archives.

- Playwright 1.62.1, [Microsoft](https://github.com/microsoft/playwright), Apache 2.0. Le test Chromium emploie les pages CC0 du dépôt.
- JUnit 4.13.2, [Eclipse Public License 1.0](https://github.com/junit-team/junit4/blob/r4.13.2/LICENSE-junit.txt).
- AndroidX Test Runner 1.7.0, extension JUnit 1.3.0 et Espresso Core 3.7.0, [AndroidX Test](https://github.com/android/android-test), Apache License 2.0.

## Dépôts consultés sans incorporation

Aucun code, thème, logo ou binaire des projets ci-dessous n’est repris. Les liens donnent la licence racine de la révision examinée. Les avis des composants tiers restent à contrôler séparément en cas de réutilisation future.

- [Omalauncher](https://github.com/SimonSchubert/omalauncher/blob/56a03eb3ebb2277ad008358b962bc950344cbaa5/LICENSE), © 2026 Simon Schubert et contributeurs, MIT, [exceptions](https://github.com/SimonSchubert/omalauncher/blob/56a03eb3ebb2277ad008358b962bc950344cbaa5/THIRD_PARTY.md).
- [Lawnchair](https://github.com/LawnchairLauncher/lawnchair/blob/fd6ef6d2a73d628e9bf8a3230bb5497b85b49f9f/LICENSE.txt), © 2005–2008 The Android Open Source Project et © 2024 Lawnchair, Apache-2.0.
- [Buddy Android](https://github.com/ghorbelhamdi/buddy-android/blob/744c05febc473918022669442365357217099217/LICENSE), Apache-2.0.
- [llama.cpp](https://github.com/ggml-org/llama.cpp/blob/3c13a6e30951f860e91391cc898ed1407daa3c73/LICENSE), © 2023–2026 The ggml authors, MIT.

## Avant diffusion

Générer le graphe réel avec `gradle :app:dependencies --configuration releaseRuntimeClasspath`, relever les versions résolues et contrôler les licences de chaque dépendance transitive et bibliothèque native. Vérifier les avis après empaquetage de l’APK signée et les mettre à disposition de l’utilisateur. Cet inventaire couvre les dépendances directes et les choix d’intégration. La revue exhaustive d’une version de distribution reste à effectuer.
