# Waxy Manager — 0.1.0-alpha

Gestionnaire Android indépendant pour les applications de Waxy. Interface native originale, sans publicité, compte obligatoire, root, Shizuku, ni dépendance tierce embarquée. Package `com.waxy.manager`, Android 8 (API 26) minimum, cible API 35. 

## Téléchargement

- [Waxy Manager v0.1.0 Alpha — APK signé](https://github.com/Howaitorufu/WaxyManager/releases/tag/v0.1.0-alpha)
- SHA-256 de l’APK : `51656d6cbff10a0417b6a5aba07a7ece573806fe37486e62742921fce375afed`

**Préversion expérimentale** : compilation et tests locaux réussis ; validation sur appareil à effectuer.

## Utilisation

1. Installer l'APK signé de Waxy Manager.
2. Ouvrir le catalogue : **WaxyTV** pointe vers le dépôt public `Howaitorufu/WaxyTV`. La version de la dernière Release contenant un APK est lue sur GitHub ; le numéro de version dans le code source n'est pas assimilé à une publication.
3. **Actualiser GitHub** récupère les Releases publiées et recherche automatiquement les dépôts publics de ce propriétaire dont le nom commence par Waxy (jusqu'à 16 parmi les 100 derniers modifiés, forks et dépôts archivés exclus). Les nouveaux dépôts sont ajoutés uniquement s'ils contiennent un APK dans une Release. Tout autre dépôt public peut être ajouté manuellement par « + Ajouter ». Changer le propriétaire GitHub dans Réglages.
4. Le manager examine les 30 dernières Releases, ignore les brouillons, et choisit la dernière date de publication parmi celles qui contiennent un APK. Le réglage « Inclure les versions alpha et bêta » est activé par défaut ; le désactiver pour les Releases stables uniquement. Une Release sans APK ne devient pas une version téléchargeable.
5. Le catalogue affiche la version installée (si le package est connu et visible à Android), la version GitHub, le statut des mises à jour (comparaison des tags numériques courants, dont alpha/bêta/RC), les notes de version et l'âge de la vérification. Pour un package inconnu le manager l'identifie lors du premier téléchargement/import. Les tags non comparables sont signalés et ne produisent pas de statut inventé.
6. Appuyer sur Télécharger. Si la Release présente plusieurs APK, choisir le fichier approprié. Le téléchargement est cancellable avec progression. L'APK est conservé dans l'espace privé de l'application et peut être installé, partagé ou supprimé dans « APK locaux ». Un lien HTTPS direct et l'import d'un APK depuis le téléphone sont aussi disponibles.
7. Si nécessaire, autoriser l'installation d'applications depuis Waxy Manager. Android demande confirmation et applique ses vérifications normales. L'application n'installe jamais silencieusement et ne désinstalle jamais une application à la place de l'utilisateur.
8. Waxy Automation v0.1.4-alpha est incluse hors ligne comme fichier APK signé, vérifié par SHA-256. Lors de sa publication dans un dépôt Waxy Automation, le manager peut découvrir et relier le dépôt par nom normalisé, ou l'utilisateur peut configurer « Source ». Aucune URL privée temporaire n'est intégrée.
9. Waxy Manager pourra lui-même apparaître dans le catalogue une fois son dépôt public WaxyManager publié avec un APK. L'installateur Android effectuera la mise à jour normale, à signature identique.

## Publication GitHub (local-first)

- Conserver d'abord le projet source, l'APK signé testé et la sauvegarde de signature localement.
- Pour chaque application, créer ou utiliser son propre dépôt GitHub public, idéalement avec un nom commençant par Waxy (par ex. `Howaitorufu/WaxyManager` ou `Howaitorufu/Waxy-Automation`). Ne pas publier de secrets, de clés privées ni de fichiers de configuration contenant des identifiants.
- Créer une **Release** publiée avec un tag correspondant au versionName (ex. `v0.1.0-alpha`), cocher « pre-release » s'il s'agit d'une version expérimentale et joindre l'APK signé final comme asset de Release. Un simple commit, tag Git ou artefact Actions temporaire ne suffit pas.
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
