# Architecture de Baka OS

## Frontières de confiance

Une seule application Android, `fr.baka.os`, réunit le lanceur et les modules. Le namespace Java historique `fr.mangavoice.app` permet de conserver MangaVoice. HyperOS garde le contrôle du verrouillage, des rôles et des permissions. Aucun accès root, flash, privilège système ou service d’accessibilité n’est requis.

| Entrée | Flux et autorisation | Point de contrôle |
|---|---|---|
| Accueil | Android résout `MAIN` + `HOME`. L’ouverture par icône fonctionne sans rôle. | L’utilisateur choisit son écran d’accueil dans Android. Utiliser uniquement les activités visibles avec `MAIN` + `LAUNCHER`. |
| Assistant | Texte, dictée sur appareil si disponible et synthèse française hors ligne. | La permission micro est révocable. Les commandes locales doivent rester utilisables sans modèle. Un texte généré ne vaut jamais autorisation d’agir. |
| Fichiers | Le sélecteur système fournit des URI pour les documents, chapitres et poids du modèle. | Traiter le nom, le type et la taille annoncés comme non fiables. Contrôler les octets lus. Un fournisseur choisi dans le sélecteur peut lui-même utiliser le réseau. |
| Partage vers MangaVoice | `MainActivity` reçoit les intents externes de texte et d’images. | Vérifier les URI, la longueur et le format avant import. Le navigateur et le service audio sont internes. |
| Lecture | Pages autorisées → OCR latin embarqué → passages ordonnés → chapitre privé → synthèse Android. | Le cache des images et le texte de la bibliothèque ont des durées de vie distinctes. Vérifier la suppression, la reprise et la perte du focus audio. |

L’application désactive la sauvegarde Android et le trafic en clair via son manifeste. Ces paramètres ne constituent ni un chiffrement applicatif ni un pare-feu pour les moteurs natifs. Les conditions réseau des SDK figurent dans les [notices](../THIRD_PARTY_NOTICES.md).

### Données conservées

- `BakaHomeActivity` associe favoris et dossiers aux identifiants des applications dans les préférences privées `home`.
- `BakaConversation` limite l’historique en mémoire à quatre échanges. `BakaNotes` sépare le mémo personnel de ce contexte. Le mémo, modifiable et supprimable, comporte au plus 4 000 caractères. Une copie exportée en texte via le sélecteur reste sous le contrôle du fournisseur choisi après effacement du mémo.
- `DocumentStore` enregistre uniquement le texte dans le répertoire privé `documents`. La limite est de 50 documents de 32 000 caractères chacun. La recherche parcourt ces fichiers. Le résumé porte sur le début du texte.
- `Library` conserve le titre et les passages dans les fichiers JSON privés du dossier `chapters`. La progression est séparée dans les préférences `progress`. Les fichiers d’origine appartiennent toujours à leur fournisseur.

### Assistant système et voix

Le [rôle HOME](https://developer.android.com/reference/android/app/role/RoleManager#ROLE_HOME) est indépendant du [rôle ASSISTANT](https://developer.android.com/reference/android/app/role/RoleManager#ROLE_ASSISTANT). La piste [VoiceInteractionService](https://developer.android.com/reference/android/service/voice/VoiceInteractionService) implique une sélection système distincte, une déclaration protégée par `BIND_VOICE_INTERACTION` et une session d’interaction. Elle reste hors du parcours actuel. Une écoute permanente et le réveil sous verrouillage nécessitent une étude appareil par appareil et un consentement distinct. La [dictée locale](https://developer.android.com/reference/android/speech/SpeechRecognizer#createOnDeviceSpeechRecognizer(android.content.Context)) existe à partir de l’API 31 si le fournisseur installé la prend en charge.

Le mode facultatif « Baka » exige une confirmation par phrase au premier plan sur téléphone déverrouillé. La session locale dure 30 secondes au plus et s’arrête en quittant l’écran. `BakaDictation` vérifie le premier mot du résultat, ignore les réponses tardives et propose le reste du texte à relire. Aucune commande ne part sur la seule reconnaissance du mot.

## Décisions de réutilisation

Revue statique du 27 décembre 2026 à partir de dépôts publics non archivés. Les dates correspondent aux commits examinés en UTC. Les mentions des dépendances viennent des sources et des manifestes. Ces trois applications n’ont été ni exécutées ni fusionnées avec Baka OS.

| Dépôt et activité observée | Provenance, licences, API et dépendances | Décision |
|---|---|---|
| [Omalauncher `56a03eb`](https://github.com/SimonSchubert/omalauncher/tree/56a03eb3ebb2277ad008358b962bc950344cbaa5), 27/12, localisation bulgare | Lanceur Kotlin/Compose, min 29, compilation 37.2, cible 37, ARM64. MIT pour le code propre. Les [composants tiers](https://github.com/SimonSchubert/omalauncher/blob/56a03eb3ebb2277ad008358b962bc950344cbaa5/THIRD_PARTY.md) incluent PRoot GPL-2.0, talloc LGPL-3.0 et sherpa-onnx Apache-2.0. | Le [manifeste](https://github.com/SimonSchubert/omalauncher/blob/56a03eb3ebb2277ad008358b962bc950344cbaa5/app/src/main/AndroidManifest.xml) demande notamment calendrier, contacts et appel. Pas de Linux invité ni de reprise de son interface. Réaliser les favoris et dossiers avec les API Android publiques. |
| [Lawnchair `fd6ef6d`](https://github.com/LawnchairLauncher/lawnchair/tree/fd6ef6d2a73d628e9bf8a3230bb5497b85b49f9f), 27/12, recherche dans l’espace privé | Dérivé de Launcher3 Android 16, branche bêta, licence racine Apache-2.0. Min 26, compilation 37.2, cible 37. Le [build](https://github.com/LawnchairLauncher/lawnchair/blob/fd6ef6d2a73d628e9bf8a3230bb5497b85b49f9f/build.gradle) inclut Compose, Room, des JAR SystemUI, Shizuku et libsu. | Le lanceur ordinaire et l’intégration des applications récentes sont distincts. QuickSwitch exige root selon le projet. Exclure les API cachées et l’intégration système. Limiter la recherche aux applications accessibles du profil courant. |
| [Buddy Android `744c05f`](https://github.com/ghorbelhamdi/buddy-android/tree/744c05febc473918022669442365357217099217), 26/12, version 3.1.0 | Assistant Java avec outils MCP, moteurs distants et option locale llama.cpp. Licence racine Apache-2.0, code et polices tiers à vérifier séparément. Compilation et cible 36. Les [éditions](https://github.com/ghorbelhamdi/buddy-android/blob/744c05febc473918022669442365357217099217/tools/editions.list) téléphone exigent l’API 30, Buddy MCP l’API 33. | L’édition complète peut inspecter et piloter l’écran par accessibilité. Le périmètre et les permissions dépassent les besoins du lanceur. Garder des commandes explicites et limitées via intents Android. |

## Moteur texte local

`LocalAiEngine` expose les capacités, le contexte de conversation, les fragments de réponse, les erreurs typées et l’annulation. `BakaTextEngine` limite les traitements à une inférence native simultanée par processus. Il vérifie la mémoire avant le chargement et surveille l’état thermique sur les versions compatibles. L’annulation pendant l’initialisation prend effet à la sortie de celle-ci. Le modèle est chargé depuis `getNoBackupFilesDir()` après contrôle de la taille et de l’empreinte par `ModelFile` à l’import. La vision reste une capacité distincte indisponible sur ce moteur.

Deux voies Android ARM64 ont été examinées.

- [LiteRT-LM](https://github.com/google-ai-edge/LiteRT-LM/tree/fc17a81321127fa4c75e377980af1991c6f475a2), activité le 21/12, Apache-2.0. Choix initial pour son [API JVM](https://github.com/google-ai-edge/LiteRT-LM/blob/fc17a81321127fa4c75e377980af1991c6f475a2/docs/api/kotlin/getting_started.md), ses callbacks et son annulation. L’AAR Android 0.21.0 annonce une API minimale de 24 et contient `liblitertlm_jni.so` pour `arm64-v8a` et `x86_64`. Sa classe `Engine` utilise le format Java 69, ce qui requiert JDK 25 pour compiler contre cette API. Les sources de l’application restent en Java 17.
- [llama.cpp](https://github.com/ggml-org/llama.cpp/blob/3c13a6e30951f860e91391cc898ed1407daa3c73/docs/android.md), activité le 27/12, MIT. Intéressant pour les modèles GGUF et le choix des quantifications. Le [module Android de démonstration](https://github.com/ggml-org/llama.cpp/blob/3c13a6e30951f860e91391cc898ed1407daa3c73/examples/llama.android/lib/build.gradle.kts) cible ARM64 et x86_64 avec NDK et CMake et fixe son minimum à 33. Une intégration compatible API 26 demanderait un travail JNI spécifique. Cette limite concerne l’exemple, pas nécessairement le moteur C++.

### Profil initial et vérification

Le candidat texte est [Qwen3 0.6B INT4, variante à réponse directe](https://huggingface.co/litert-community/Qwen3-0.6B-int4/tree/677c3daa175e7950962460ef052355a7f92e3049), Apache-2.0. Le [modèle d’origine](https://huggingface.co/Qwen/Qwen3-0.6B) est multilingue. L’export communautaire indique seulement l’anglais et le chinois dans ses métadonnées. Évaluer systématiquement la qualité en français. Aucune capacité de vision ne découle du chargement de ce fichier.

| Propriété | Valeur |
|---|---|
| Fichier | [`qwen3_0.6b_nothink_q4_block32_ekv1280.litertlm`](https://huggingface.co/litert-community/Qwen3-0.6B-int4/resolve/677c3daa175e7950962460ef052355a7f92e3049/qwen3_0.6b_nothink_q4_block32_ekv1280.litertlm) |
| Taille | 347 251 840 octets, environ 331 Mio, hors cache et exemplaire conservé dans les téléchargements |
| SHA-256 publié par [Hugging Face](https://huggingface.co/litert-community/Qwen3-0.6B-int4/blob/677c3daa175e7950962460ef052355a7f92e3049/qwen3_0.6b_nothink_q4_block32_ekv1280.litertlm) | `2df6821ec12702dafd33915e7a1a1adc7c4b053f3672fd9555dfaf3a114c4139` |
| Contexte | 1 280 jetons de cache KV au maximum. Réserver une marge pour le gabarit et la réponse. |

La taille du fichier ne prédit pas la mémoire de pointe. Sur Redmi, relever modèle, SoC, version de HyperOS, ABI et RAM libre avant de charger le moteur. Tester à froid puis à chaud avec la même consigne française courte. Mesurer temps au premier fragment, temps total, PSS avant et pendant l’inférence, espace après import et après suppression, température et autonomie sur un lot répété. Répéter hors connexion. Vérifier également l’annulation, le retour arrière, un fichier tronqué et une pression mémoire. Quand un prérequis manque, les commandes déterministes restent la solution de repli.

### Essai du moteur hors Android

Le 27/12/2026, sur Linux x86_64, le SHA-256 du fichier complet a été vérifié avant chargement par `litertlm-jvm:0.21.0` sous OpenJDK 25.0.5.1. Avec deux threads CPU, un contexte de 1 024 jetons, 96 jetons de réponse au maximum et le cache disque désactivé, le premier démarrage a pris 15 049 ms. Le pic résident du processus JVM mesuré via `VmHWM` a atteint 2 693 784 Kio, soit 2,57 Gio. Les temps suivants excluent l’initialisation et correspondent à deux conversations distinctes du même moteur.

| Test | Premier fragment | Total | Sortie observée |
|---|---:|---:|---|
| Capitale de la France | 1 653 ms | 2 362 ms | « La capitale de la France est Paris. » (9 fragments) |
| Résumé d’un trajet | 813 ms | 2 321 ms | « Le train part de Lyon à 8 heures et arrive à Paris à 10 heures. » (19 fragments) |

Un essai séparé a annulé une génération après le premier fragment avec `cancelProcess()`. Le callback a reçu une `CancellationException`. Une nouvelle conversation a répondu en français, mais de façon erronée sur la couleur du ciel par beau temps. Ce modèle peut inventer des informations simples. Ces essais vérifient l’export et le flux de réponses JVM. Ils ne mesurent ni l’APK, ni un processeur ARM, ni l’autonomie du Redmi. Un seuil de 3 Gio libres est une précaution à réévaluer sur appareil.

<details>
<summary>Reproduire le test de génération sur Linux avec JDK 25</summary>

Dans un dossier de test vide, enregistrer le fichier vérifié ci-dessus sous `qwen.litertlm`. Placer à côté [LiteRT-LM JVM 0.21.0](https://dl.google.com/dl/android/maven2/com/google/ai/edge/litertlm/litertlm-jvm/0.21.0/litertlm-jvm-0.21.0.jar) et les JAR Maven Central `gson:2.14.0`, `kotlin-stdlib:2.4.0`, `kotlin-reflect:2.4.0`, `kotlinx-coroutines-core-jvm:1.11.0`. Enregistrer cette sonde dans `Probe.java`.

```java
import com.google.ai.edge.litertlm.*;
import java.util.*;
import java.util.concurrent.*;
import java.nio.file.*;

class Probe implements MessageCallback {
  final long start = System.nanoTime();
  final CountDownLatch end = new CountDownLatch(1);
  int n;
  long ms() { return (System.nanoTime() - start) / 1_000_000; }
  public void onMessage(Message m) {
    String s = m.getContents().toString();
    if (s.isEmpty()) return;
    if (++n == 1) System.out.println("Premier fragment (ms) " + ms());
    System.out.print(s);
  }
  public void onDone() { end.countDown(); }
  public void onError(Throwable e) { e.printStackTrace(); end.countDown(); }
  public static void main(String[] args) throws Exception {
    Probe init = new Probe();
    var cfg = new EngineConfig(Path.of("qwen.litertlm").toAbsolutePath().toString(),
        new Backend.CPU(2, null), null, null, 1024, null, ":nocache");
    try (Engine e = new Engine(cfg)) {
      e.initialize();
      System.out.println("Initialisation (ms) " + init.ms());
      for (String prompt : args) try (Conversation c = e.createConversation(new ConversationConfig())) {
        Probe p = new Probe();
        c.sendMessageStream(prompt, p, Collections.emptyMap(), null, null, null, 96);
        if (!p.end.await(90, TimeUnit.SECONDS)) {
          c.cancelProcess();
          throw new TimeoutException();
        }
        System.out.printf("%n%d fragments en %d ms%n", p.n, p.ms());
        Files.readAllLines(Path.of("/proc/self/status")).stream()
            .filter(s -> s.startsWith("VmHWM")).forEach(System.out::println);
      }
    }
  }
}
```

```bash
echo '2df6821ec12702dafd33915e7a1a1adc7c4b053f3672fd9555dfaf3a114c4139  qwen.litertlm' | sha256sum --check || exit 1
javac --release 17 -encoding UTF-8 -cp '*' Probe.java
java --enable-native-access=ALL-UNNAMED -Djava.io.tmpdir="$PWD" -Xmx220m -cp '.:*' Probe \
  "Réponds en une phrase en français. Quelle est la capitale de la France ?" \
  "Réponds en français. Résume en une phrase : Le train part de Lyon à huit heures. Il arrive à Paris à dix heures."
```

Les réponses et les durées peuvent varier. Une exception, une sortie vide ou un délai dépassé indiquent un échec.

</details>

## MangaVoice et GeckoView

Le [canal stable Mozilla](https://maven.mozilla.org/maven2/org/mozilla/geckoview/geckoview/maven-metadata.xml) indiquait `162.0.20261218144139` le 27/12/2026. Vérification des POM et du fichier `META-INF/com/android/build/gradle/aar-metadata.properties` dans les AAR.

| Version examinée | Contraintes observées |
|---|---|
| 148.0.20260309125808 | Point de départ, AndroidX Core 1.17.0, compilation 36. |
| 153.0.20260810162159 | Dernière majeure examinée compatible sur le papier avec le SDK 36. AndroidX Core 1.18.0 exige 36. |
| 154.0.20260814215756 | L’AAR GeckoView exige déjà la plateforme 37.1. |
| 162.0.20261218144139 | L’AAR exige 37.2, appareil API 26 minimum. AndroidX Core 1.19.1 exige au moins SDK 37 et plugin Android 9.1.0. |

Compiler avec `platforms;android-37.2` permet d’actualiser le navigateur sans modifier la cible 35 ni le minimum 26. Les signatures Java de `onLocationChange`, `onLoadRequest`, `ensureBuiltIn`, `setMessageDelegate` et `onMessage` ont été comparées entre les sources 148, 153 et 162. Ce contrôle statique doit être complété par un essai du navigateur sur Android. Revoir la [liste des bulletins de sécurité](https://www.mozilla.org/security/known-vulnerabilities/firefox/) et le canal stable avant distribution.

L’extension embarquée observe les images du document HTTPS principal. Un lot stable de pages chargées peut encore être incomplet si le site utilise un chargement différé. Pour un chapitre connu, saisir le total attendu. La capture requiert confirmation, vérification de la session et du document, révision du lot, jeton temporaire, ordre et limites. Un canevas interdit par CORS doit interrompre la capture. Aucun site tiers n’est certifié compatible. Une source autorisée locale et le parcours web servent chacun à tester une partie différente de la chaîne.

### Sélection assistée et mémoire

Le bouton de chapitre entier conserve ses critères de complétude. En parallèle, la commande de zone porte sur une image chargée de la liste à révision constante ou sur la plus grande portion visible d’une image du document. La seconde voie utilise les coordonnées de la fenêtre visuelle et vérifie neuf points. Un élément superposé, une transformation CSS, un lecteur sur canevas ou une iframe peuvent empêcher l’aperçu. Le navigateur dessine l’image déjà chargée dans un canevas soumis à CORS. Aucune permission de capture d’écran ni récupération directe de l’URL source.

Après consentement, un jeton identifie un seul brouillon. Un défilement stabilisé peut déclencher une nouvelle proposition sur option. Une interruption arrête ce mode. L’extension limite le canevas à 2 350 000 pixels et 2 600 pixels par côté, avec refus des réductions sous 60 %. Elle transmet le JPEG par fragments de 72 Kio avec accusé de réception. Limites du lot temporaire privé de cette session de navigateur : 300 zones, 4 Mio par image, 100 Mio cumulés et 16 Mio d’espace libre de réserve. Le délai de 25 secondes est renouvelé à chaque fragment accepté. Le cadre se rapporte aux pixels JPEG malgré le zoom. Les coordonnées d’origine, les empreintes des JPEG et l’ordre des images permettent de signaler certains oublis, répétitions ou retours. Des recouvrements partiels peuvent encore répéter du texte.

La validation finale transmet l’identifiant du cache, le titre, le total et les rectangles au lecteur. Le décodage régional séquentiel concerne les captures et l’OCR local JPEG, PNG et WebP. Les bandes font normalement au plus 1 440 × 1 600 pixels après échantillonnage. Un cadre large de 2 600 pixels ou moins et très fin peut garder sa largeur pour préserver le minimum de 32 pixels de ML Kit. Le budget des pixels ARGB reste de 8,79 Mio par bande hors décodeur, moteur ML Kit et navigateur. Le recouvrement de 256 pixels est partagé par le centre des blocs. Le texte proche d’une jonction reste à contrôler. Les images du cache sont supprimées en fin de conversion ou lors de l’abandon du lot. Une interruption brutale du processus peut laisser des fichiers dans le cache Android.

Les captures Gecko passent exclusivement par l’OCR local. Pour les fichiers importés ou partagés, l’utilisateur peut configurer un serveur de vision HTTPS puis cocher l’envoi pour chaque chapitre. Cette option envoie au serveur les images, le texte OCR et du contexte issu des passages précédents. Désactiver l’option empêche de nouveaux envois. Cela ne supprime pas les données déjà reçues par le serveur. En cas d’échec de la narration, le texte OCR reste le repli.

### Écoute hors connexion

Le chapitre préparé contient les dialogues, leurs pages et les corrections. Le service utilise une voix française locale installée. Une file en mémoire (`ChapterQueue`) conserve au plus un chapitre suivant choisi par l’utilisateur. Seule la fin naturelle du dernier passage déclenche la suite à la position mémorisée. Un arrêt, une erreur ou une modification de la cible annulent le choix. La révision de la file protège aussi contre un ancien sélecteur resté ouvert et contre le démarrage tardif d’un import après changement de lecture. Aucun téléchargement de chapitre en arrière-plan.

Le service publie la progression sans changer la révision du sélecteur. L’interface montre le numéro de page, le passage et son locuteur. Seule la position se conserve dans les préférences de lecture. Le texte en cours est retiré de l’affichage après un arrêt ou une erreur. La fin de lecture est signalée après le dernier retour `onDone` de la synthèse. Une interruption du moteur n’est pas assimilée à une fin naturelle.

Dans la CI, les JPEG CC0 générés par le canevas Chromium sont inclus exclusivement dans les ressources du paquet de tests. L’instrumentation les présente au même point de retour que le lecteur GeckoView et vérifie les passages, les événements de la synthèse Android et l’enchaînement. Le moteur du profil de test est indépendant de l’APK distribuée.
