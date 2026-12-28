# Waxy Manager — Windows v0.1.0-alpha

Application de bureau Windows 10/11 x64 (portable, sans installation ni compte GitHub). Le dépôt commun est **Howaitorufu/WaxyManager**. Android et Windows possèdent des canaux de publication distincts.

## Utilisation
1. Exécuter `Waxy-Manager-Windows-v0.1.0-alpha-x64.exe`.
2. Cliquer sur Actualiser GitHub si nécessaire. Le manager découvre tous les dépôts publics non archivés du compte Howaitorufu dont le nom commence par Waxy. Seules les Releases avec fichiers Windows compatibles sont proposées.
3. Détecter les logiciels lit les clés de désinstallation Windows (utilisateur et machine, vues 32/64 bits) et les portables précédemment enregistrés. La correspondance avec le dépôt utilise le nom normalisé ou l'identité mémorisée ; les logiciels non reconnus par le registre ne sont pas déclarés installés automatiquement.
4. Télécharger, Mettre à jour, Downgrade ouvrent la liste des Releases puis des fichiers. Les installateurs EXE/MSI/MSIX sont lancés sur confirmation. Pour un EXE réellement portable, l'onglet Téléchargements permet de l'enregistrer avec le bouton Portable. Une archive ZIP Windows peut être extraite et enregistrée si son exécutable est identifiable.
5. Le manager lui-même est absent du catalogue. Réglages propose sa mise à jour et les versions antérieures. Le remplacement de son EXE exige un SHA-256 officiel GitHub, sauvegarde le précédent et redémarre le manager. L'annonce au lancement permet d'accepter, différer ou ignorer la version.
6. Aucun programme n'est désinstallé automatiquement. Un retour à une ancienne version peut nécessiter une désinstallation ou un export des données. Les versions portables sont conservées séparément.

## Publier une application Windows
- Dépôt public `Howaitorufu/WaxyNom`, Release publiée, tag de version numérique comme `v1.2.3` (préversion marquée si alpha/bêta).
- Joindre le vrai EXE/MSI/MSIX Windows ou ZIP explicitement nommé Windows/Win/portable/x64. Les APK, archives sources et versions Linux/Mac sont exclus. Privilégier un nom comme `WaxyNom-v1.2.3-windows-x64.exe`.
- Pour Waxy Manager Windows, utiliser exclusivement le tag `windows-v0.1.0-alpha` (puis `windows-v0.1.1-alpha` etc.) et un asset `Waxy-Manager-Windows-v0.1.0-alpha-x64.exe`. Ne pas remplacer les anciens tags Android contenant les APK.
- Aucune mise à jour du code du manager n'est nécessaire pour découvrir les nouveaux dépôts. GitHub limite les requêtes publiques anonymes. Le catalogue précédent est conservé en cas de problème réseau.

## Compilation reproductible
Go 1.25.5, aucun paquet tiers embarqué. Depuis ce dossier :
```powershell
go test ./...
$env:GOOS="windows"
$env:GOARCH="amd64"
$env:CGO_ENABLED="0"
go build -buildvcs=false -trimpath -ldflags="-s -w -H windowsgui" -o Waxy-Manager-Windows-v0.1.0-alpha-x64.exe .
```
Le fichier resource_windows_amd64.syso contient le manifeste et l'icône Waxy. Pour le régénérer : `go install github.com/akavel/rsrc@v0.10.2`, puis `rsrc -arch amd64 -ico waxy-manager.ico -manifest app.manifest -o resource_windows_amd64.syso`.

## Sécurité / limites Alpha
- Téléchargement HTTPS depuis le dépôt officiel, validation du chemin, taille exacte, SHA-256 GitHub si présent et type de fichier. Si GitHub ne fournit pas de digest, un avertissement est affiché avant ouverture ; l'auto-remplacement du manager est refusé. Un hash ne remplace pas Authenticode. Ce premier EXE n'est pas signé Authenticode : SmartScreen peut avertir.
- Données et téléchargements conservés sous `%LOCALAPPDATA%\WaxyManager`. Aucun droit administrateur requis par le manager, aucune télémétrie.
- Windows x64 uniquement ; pas de test d'installation ni d'exécution graphique sur Windows réel dans l'environnement de compilation Linux. Les tests Go et le format PE sont vérifiés. Catalogue initial potentiellement vide tant qu'aucun autre logiciel Windows n'est publié.
