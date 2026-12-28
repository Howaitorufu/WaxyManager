# Waxy Manager — Android & Windows

Gestionnaire Android indépendant pour les applications de Waxy. Interface native originale, sans publicité, compte obligatoire, root, Shizuku, ni dépendance tierce embarquée. Package `com.waxy.manager`, Android 8 (API 26) minimum, cible API 35. 

## Téléchargement

- [Waxy Manager Windows v0.1.0 Alpha — EXE x64 portable](https://github.com/Howaitorufu/WaxyManager/releases/tag/windows-v0.1.0-alpha)
- [Documentation et code source Windows](windows/README.md)
- Les Releases Windows utilisent le préfixe `windows-` et distribuent des EXE ; les Releases Android restent des APK.

- [Waxy Manager Android v0.1.1 Alpha — APK signé](https://github.com/Howaitorufu/WaxyManager/releases/tag/v0.1.1-alpha)
- SHA-256 de l’APK : `26b55a210126c1a0c57e42737599ab2cbe66f0b2398fcbdd6169d47c180787fc`

**Préversion expérimentale** : compilation et tests locaux réussis ; validation sur appareil à effectuer.

## Nouveautés v0.1.1 Alpha

- Détection des applications Waxy déjà installées lors du lancement, de la synchronisation et au retour dans l'application. Les icônes réelles et versions Android sont affichées. Une application à jour propose **Ouvrir**, même si son APK n'est pas stocké dans le manager.
- Waxy Manager disparaît du catalogue et de « APK locaux ». Un bouton dédié conduit à la section de mises à jour dans Réglages, avec annonce automatique si une version plus récente est disponible, choix Mettre à jour / Plus tard / Ignorer cette version.
- Boutons de mise à jour et de downgrade sur les applications reliées à GitHub. Versions publiées historiques : jusqu'à 300 Releases, chargées à la demande ; sélection de la version et de l'APK. Aliases identiques dédupliqués par SHA-256. Les choix alpha/stable sont affichés.
- Android refuse généralement les downgrades d'APK non système en place. L'APK ancien est téléchargé et contrôlé (package, certificat, versionCode) ; le manager n'effectue aucune désinstallation automatique. L'utilisateur doit sauvegarder ses données, désinstaller lui-même si nécessaire, puis revenir installer l'APK. Pour rétrograder Waxy Manager lui-même, exporter l'APK avant de désinstaller manuellement le manager. L'historique en ligne d'une application non publiée sur GitHub reste indisponible.
- Conservation du package et du certificat de v0.1.0 ; versionCode 2. Migration des entrées existantes sans suppression du catalogue. Détection via les applications accessibles par la catégorie LAUNCHER et les packages Waxy déjà connus ; pas de permission QUERY_ALL_PACKAGES.
- 23 tests JVM réussis (comparaison de versions, transferts, historique, filtrage, migration), structure APK, alignement, package et signature vérifiés. Les interactions sur appareil restent à tester.

## Utilisation

1. Installer l'APK signé de Waxy Manager.
2. Ouvrir le catalogue : **WaxyTV** pointe vers le dépôt public `Howaitorufu/WaxyTV`. La version de la dernière Release contenant un APK est lue sur GitHub ; le numéro de version dans le code source n'est pas assimilé à une publication.
3. **Actualiser GitHub** récupère les Releases publiées et recherche automatiquement les dépôts publics de ce propriétaire dont le nom commence par Waxy (jusqu'à 16 parmi les 100 derniers modifiés, forks et dépôts archivés exclus). Les nouveaux dépôts sont ajoutés uniquement s'ils contiennent un APK dans une Release. Tout autre dépôt public peut être ajouté manuellement par « + Ajouter ». Changer le propriétaire GitHub dans Réglages.
4. Le manager examine les 30 dernières Releases, ignore les brouillons, et choisit la dernière date de publication parmi celles qui contiennent un APK. Le réglage « Inclure les versions alpha et bêta » est activé par défaut ; le désactiver pour les Releases stables uniquement. Une Release sans APK ne devient pas une version téléchargeable.
5. Le catalogue affiche la version installée (si le package est connu et visible à Android), la version GitHub, le statut des mises à jour (comparaison des tags numériques courants, dont alpha/bêta/RC), les notes de version et l'âge de la vérification. Pour un package inconnu le manager l'identifie lors du premier téléchargement/import. Les tags non comparables sont signalés et ne produisent pas de statut inventé.
6. Appuyer sur Télécharger. Si la Release présente plusieurs APK, choisir le fichier approprié. Le téléchargement est cancellable avec progression. L'APK est conservé dans l'espace privé de l'application et peut être installé, partagé ou supprimé dans « APK locaux ». Un lien HTTPS direct et l'import d'un APK depuis le téléphone sont aussi disponibles.
7. Si nécessaire, autoriser l'installation d'applications depuis Waxy Manager. Android demande confirmation et applique ses vérifications normales. L'application n'installe jamais silencieusement et ne désinstalle jamais une application à la place de l'utilisateur.
8. Waxy Automation v0.1.4-alpha est incluse hors ligne comme fichier APK signé, vérifié par SHA-256. Lors de sa publication dans un dépôt Waxy Automation, le manager peut découvrir et relier le dépôt par nom normalisé, ou l'utilisateur peut configurer « Source ». Aucune URL privée temporaire n'est intégrée.
9. Waxy Manager possède son propre bouton de mise à jour dans Réglages. L’installateur Android effectuera la mise à jour normale à signature identique.

## Publication GitHub (local-first)

- Conserver d'abord le projet source, l'APK signé testé et la sauvegarde de signature localement.
- Pour chaque application, créer ou utiliser son propre dépôt GitHub public, idéalement avec un nom commençant par Waxy (par ex. `Howaitorufu/WaxyManager` ou `Howaitorufu/Waxy-Automation`). Ne pas publier de secrets, de clés privées ni de fichiers de configuration contenant des identifiants.
- Créer une **Release** publiée avec un tag correspondant au versionName (ex. `v0.1.1-alpha`), cocher « pre-release » s'il s'agit d'une version expérimentale et joindre l'APK signé final comme asset de Release. Un simple commit, tag Git ou artefact Actions temporaire ne suffit pas.
- À chaque nouveau build : incrémenter versionCode, mettre à jour versionName, conserver le même package et le certificat de signature, valider localement, publier la nouvelle Release. Le manager l'affichera lors de la prochaine synchronisation, sans recompiler le manager.
- Le dépôt public contient les sources de cette version. Les APK signés sont distribués dans les Releases ; les clés de signature restent privées.

## Sécurité et limites

- Le manager ne requiert que INTERNET et REQUEST_INSTALL_PACKAGES. Il utilise un ContentProvider privé en lecture seule avec octroi temporaire de lecture pour installer/partager.
- Téléchargement HTTPS uniquement, redirections HTTPS, limites de taille (512 Mio), vérification taille lorsque connue et SHA-256 publié par GitHub lorsque disponible. Le package et le certificat sont contrôlés, mémorisés après sélection du premier APK, comparés avec l'application installée si elle est visible et la rétrogradation est refusée. La validation cryptographique finale est celle de l'installateur Android. L'utilisateur doit faire confiance aux dépôts qu'il ajoute. Les rotations de clés nécessitent une adaptation future.
- Les dépôts privés, authentification GitHub, split APK (APKS/XAPK), installation silencieuse, téléchargement garanti en arrière-plan et mise à jour automatique sans confirmation ne sont pas pris en charge.
- La synchronisation automatique est faite au lancement au plus toutes les 10 minutes ; le bouton permet de demander une nouvelle vérification. L'API GitHub publique peut appliquer des quotas ; la dernière information est conservée en cas d'erreur réseau. 
- Les tests JVM vérifient la comparaison de versions, le transfert et la validation d'URLs. Le manifeste, l'APK intégré, la structure ZIP et la signature du manager sont vérifiés. Le code est compilé avec SDK 36. Aucun téléphone ou émulateur n'est connecté : les appels réseau réels depuis l'application, l'interface et l'installation restent à valider sur appareil. Le dépôt WaxyTV est confirmé public ; la Release actuellement publiée n'a pas été vérifiée en direct depuis ce runtime.

## Compilation

SDK Android 36, Build Tools 36.0.0, Java ou Eclipse ECJ pour le script shell.
Définir ANDROID_HOME (ou ANDROID_SDK_ROOT), WAXY_KEYSTORE et WAXY_KEYPASS dans l'environnement ; définir ECJ_JAR si javac absent ; lancer `./build.sh`. Le script signe avec l'alias `waxy-manager`. Les fichiers Gradle permettent l'ouverture du projet dans Android Studio, mais Gradle n'a pas servi à la compilation de cet APK. Ne pas publier le keystore ou son mot de passe.

Tests : `python3 tests/static_check.py` après compilation ; `VersionTest.java`, `TransferTest.java` peuvent être compilés et exécutés avec les classes du build et android.jar.
