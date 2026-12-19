# MediSnap Vigilance — Audit, Couverture Prescrire 2026 & Rapport de Recette

**Application :** MediSnap (`com.aistudio.medisnap.medapp`)  
**Auteur / Propriétaire :** DrComputer60290 (`drcomputer60290@gmail.com`)  
**Date du rapport :** 2026-12-18  

---

## 1. Matrice d'audit des exigences (Prompt 01 + Prompt 02)

| Domaine | État | Preuve / Implémentation | Limites honnêtes |
| :--- | :---: | :--- | :--- |
| Catalogue hors-ligne Prescrire Bilan 2026 (108 UE / 89 FR) | **Réalisé** | `app/src/main/assets/vigilance_prescrire_2026_snapshot.json` (`v2026.1.0`), `BundledVigilanceData.loadCatalogFromAssets`, `VigilanceRepository.ensureBundledSeeded` | Aucun accès serveur temps réel sans déploiement Functions par le propriétaire |
| Historique des retraits sans suppression | **Réalisé** | `isActive = false` + notice dédiée dans `AlertDetailScreen` + filtre `Historique retraits (2)` | 2 retraits 2026 inclus dans le snapshot |
| Référentiel BDPM réel (CIS / CIP13) | **Réalisé** | 89/89 entrées France reliées via `CIS_bdpm.txt` / `CIS_CIP_bdpm.txt` + `BdpmAdapter` URL officielle corrigée | Mise à jour BDPM distante soumise au déploiement Cloud Functions |
| Validation atomique d'instantané & Rollback | **Réalisé** | `VigilanceRepository.applyValidatedCatalogSnapshot`, `publishAtomicCatalogUpdate`, `rollbackPrescrireCatalogSnapshot` (`functions/src/index.ts`) | Déploiement Firebase Functions non exécutable en container |
| Fiches catalogue structurées & accessibilité | **Réalisé** | `PharmaceuticalFormThumbnail`, `PriorityBadge` cliquable + `PriorityExplanationDialog`, `+N info(s) pour cette substance`, filtres confirmé/à vérifier/retraits | — |
| Correspondances directes sur Accueil & Médicaments | **Réalisé** | `DashboardScreen` (*Programme du jour* + carte Vigilance étendue) & `MedicationsScreen` via `PersonalMedicationVigilanceBadge` | — |
| Règle de prudence & zéro badge vert « sans danger » | **Réalisé** | Couleurs sémantiques `Color.kt`, rétrogradation `POSSIBLE_MATCH` -> `UNKNOWN` (*À vérifier*), avertissement médical permanent | — |
| APK de test latéral installable | **Réalisé** | `buildType vigilanceTest` -> `public/downloads/MediSnap-Vigilance-Accueil-test.apk` (`com.aistudio.medisnap.medapp.vigilance.test`) | Signé Debug V2 ; non testable sur téléphone réel dans le container |
| Dépôt GitHub `DRCOMPUTER60290/medisnap` | **Non disponible ici** | Workspace dépourvu de dossier `.git` et d'identifiants GitHub | Commit & push à effectuer manuellement par le propriétaire |
| Play Console / AAB production | **Bloqué hors container** | Absence du keystore d'upload `my-upload-key.jks` et d'accès Play Console | Signature AAB, `versionCode` et publication à faire sur le poste du propriétaire |

---

## 2. Rapport de couverture — Bilan officiel Prescrire 2026 & BDPM

- **Document officiel de référence :** *Pour mieux soigner : des médicaments à écarter : bilan 2026* (Revue Prescrire, Tome 44 N° 506, Décembre 2025 — `https://www.prescrire.org/portals/0/Pdf/Bilan/Pour_mieux-soigner_des_medicaments_a_ecarter__bilan_2026.pdf`).
- **Explication exacte du chiffre « 89 médicaments » vs « 108 spécialités » :**
  - Le bilan officiel Prescrire 2026 recense **108 spécialités / substances à écarter au total dans l'Union européenne** (en comptant le nintédanib une seule fois malgré deux noms commerciaux *Ofev* et *Vargatef*, note *a* du PDF).
  - Parmi ces 108 entrées UE, **89 sont commercialisées en France** (ce qui correspond exactement aux « 89 médicaments » mentionnés dans `https://youtube.com/shorts/iWvTgb3Sh8M`) et **19 ne sont pas commercialisées en France** (étiquetées `UE (non commercialisé en France)`).
  - **2 spécialités retirées du bilan 2026** sont conservées à titre historique avec `isActive = false` (*Acide obéticholique*, *Piracétam*).
  - **Suppression des exemples inventés :** l'ancienne note synthétique `prescrire_2026_trimebutine_note` absente du bilan officiel 2026 a été retirée et purgée au démarrage lors de la montée de version.
- **Compléments ANSM officiels :**
  - `ansm_suspension_pholcodine_officiel` (*CRITICAL*, décision officielle ANSM/UE).
  - `ansm_tension_amoxicilline_2026` (*AVAILABILITY*, tension d'approvisionnement).
  - `ansm_info_paracetamol_surdosage` (*INFORMATION*, bon usage hépatique).

---

## 3. Cahier de recette exécutable (C01–C22)

| ID | Scénario vérifié | Moyen de preuve | Statut |
| :--- | :--- | :--- | :---: |
| C01 | Chargement du snapshot Prescrire 2026 (108 actives UE, 89 FR, 19 non-FR, 2 retraits, zéro invention, disclaimer présent) | `VigilanceComplementsAcceptanceTest` (`C01`) | **PASS** |
| C02 | Amorçage Room hors ligne sans connexion Google + conservation des états lus/masqués | `VigilanceComplementsAcceptanceTest` (`C02`) & `VigilanceNotificationAndSyncTest` | **PASS** |
| C03 | Appariement local CIS/CIP13 confirmé, DCI à vérifier, et absence d'alerte sur Doliprane seul | `DrugMatchingEngineTest`, `MedicationIdentifierTest`, `VigilanceComplementsAcceptanceTest` | **PASS** |
| C04 | Recalcul réactif automatique lors d'ajout / édition / suppression de médicament | `VigilanceViewModel` (`medications.distinctUntilChanged().drop(1)`) & `C02/C04` | **PASS** |
| C05 | Comptage distinct par médicament concerné vs total d'alertes dans `VigilanceDashboardSummary` | `VigilanceViewModel.dashboardSummary` & `C02/C05` | **PASS** |
| C06 | Filtres *Dans mes médicaments*, *Correspondance à vérifier*, *Historique retraits*, recherche sans accent / casse | `VigilanceComplementsAcceptanceTest` (`C06`) | **PASS** |
| C07 | Sémantique 5 priorités + rétrogradation `UNKNOWN` (*À vérifier*) sur correspondance incertaine + `PriorityExplanationDialog` | `VigilanceComplementsAcceptanceTest` (`C06`/`C07`) | **PASS** |
| C08 | Rétroaction directe sur `DashboardScreen` (*Programme du jour* + carte Vigilance étendue + bouton *Mes médicaments concernés*) | `VigilanceComplementsAcceptanceTest` (`C07/C08`) & `captureDashboardBadgesScreenshot` | **PASS** |
| C09 | Rétroaction directe sur `MedicationsScreen` sans aucun badge vert « sans danger » | `VigilanceComplementsAcceptanceTest` (`C08/C09/C12`) & `captureMedicationsBadgesScreenshot` | **PASS** |
| C10 | `AlertDetailScreen` : vignette forme, séparation Prescrire vs ANSM/EMA, avis de retrait historique, fiches liées | `VigilanceComplementsAcceptanceTest` (`C10`) & `captureAlertDetailScreenshot` | **PASS** |
| C11 | Rejet atomique de snapshot vide/corrompu sans effacement du cache local | `VigilanceComplementsAcceptanceTest` (`C11`) & `functions/test/collector.test.mjs` | **PASS** |
| C12 | État dégradé/hors-ligne affichant la dernière date vérifiée | `VigilanceComplementsAcceptanceTest` (`C12`) | **PASS** |
| C13 | Thème sombre, échelle police `1.3f`, cibles tactiles `>= 48.dp` et descriptions d'accessibilité | `VigilanceComplementsAcceptanceTest` (`C10/C13`) | **PASS** |
| C14 | Zéro fuite PII vers le cloud (règles et modèles Firestore sans table médicaments) | Inspection `FirestoreModels.kt` & `firestore.rules` | **PASS** |
| C15 | Compatibilité migration Room `v1 -> v2` & chiffrement sauvegarde `.medisnap` v3 | `AppDatabaseMigrationTest`, `CryptoSyncV3CompatibilityTest` | **PASS** |
| C16 | Scan IA & déblocage pré-enregistrement (`AiScanScreen`) | `AiScanScreenTest`, `MedicationIdentifierTest` | **PASS** |
| C17 | Navigation Compose principale & lancement `MainActivity` | `MainActivityLaunchTest`, `VigilanceUiTest` | **PASS** |
| C18 | Génération de captures visuelles (`catalog_list.png`, `alert_detail.png`, `dashboard_badges.png`, `medications_badges.png`) | `VigilanceScreenshotsTest` (`recordRoborazziDebug`) | **PASS** |
| C19 | Collecteur Node/TS : sanitisation anti-injection, déduplication `contentHash`, backoff & quota | `node --test functions/test/collector.test.mjs` (7/7) | **PASS** |
| C20 | Diff d'éditions Prescrire & plan atomique de rollback | `collector.test.mjs` (tests 6 & 7) | **PASS** |
| C21 | Génération & vérification binaire de `MediSnap-Vigilance-Accueil-test.apk` (`assembleVigilanceTest`) | `aapt2 dump badging`, `apksigner verify`, `sha256sum` | **PASS** |
| C22 | Installation USB / test manuel sur appareil Android réel & soumission Play Console | — | **À exécuter par le propriétaire** |

---

## 4. APK de test latéral (`MediSnap-Vigilance-Accueil-test.apk`)

- **Chemin workspace :** `public/downloads/MediSnap-Vigilance-Accueil-test.apk` (copié depuis `app/build/outputs/apk/vigilanceTest/app-vigilanceTest.apk`)
- **Identifiant de package :** `com.aistudio.medisnap.medapp.vigilance.test`
- **Libellé lanceur Android :** `MediSnap Vigilance Test`
- **Version :** `versionCode = 1`, `versionName = "1.0-vigilance-test"`, `minSdk = 24`, `targetSdk = 36`
- **Signature :** APK Signature Scheme v2 (`CN=Android Debug`, SHA-1 `916bf2bde74b03391dd3ee1d2abf30da5d5ad422`)
- **Empreinte SHA-256 :** `bd71605068dbdc417188c2190fb3cbf684f88f8fa09d4dcffd505afe050429c8`
- **Coexistence garantie :** L'identifiant `.vigilance.test`, son `FileProvider` (`com.aistudio.medisnap.medapp.vigilance.test.fileprovider`) et sa base Room isolée permettent l'installation sur un téléphone possédant déjà l'application Play Store `com.aistudio.medisnap.medapp` sans écraser les données existantes.

---

## 5. Audit Google Play Console & Notes de version (`fr-FR`)

**Fiche Play Console cible :** `https://play.google.com/console/u/2/developers/4652607001020208533/app/4972379179316838428/app-dashboard`

### Points à contrôler avant l'envoi de l'AAB de production
1. **Keystore d'upload absent ici :** Fournir `my-upload-key.jks` et les variables `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD` sur votre machine avant `./gradlew :app:bundleRelease`.
2. **`versionCode` :** Actuellement à `1` dans `app/build.gradle.kts`. Vérifiez le `versionCode` de la version publiée le `2026-11-17` dans Play Console et incrémentez strictement au-dessus (ex. `versionCode` précédent + 1, `versionName` ex. `"2.1.0"`).
3. **Permissions sensibles (`AndroidManifest.xml`) :** Vérifier le maintien de la justification de `USE_EXACT_ALARM` / `SCHEDULE_EXACT_ALARM` (rappels de prises médicamenteuses critiques). Aucune permission de stockage large (`READ_MEDIA_IMAGES` / `READ_EXTERNAL_STORAGE`) n'est demandée (utilisation du Photo Picker Android).
4. **Déclaration Sécurité des données & Catégorie Santé :**
   - Traitements personnels, lots et profils : stockage local sur l'appareil (zéro envoi Firestore).
   - Connexion Google (optionnelle) : lecture publique de la veille médicamenteuse.
   - Avertissement médical permanent visible dans les fiches et le résumé.

### Notes de version prêtes pour Google Play (`fr-FR`, 467 caractères)
```text
Nouveau : MediSnap Vigilance
• Catalogue hors ligne complet issu du bilan Prescrire 2026 (108 fiches UE dont 89 en France avec correspondance BDPM) et alertes officielles ANSM.
• Alertes visuelles directement dans votre programme du jour et la liste Mes Médicaments, avec niveaux de certitude clairs (« À vérifier » en cas de doute).
• Vérification de numéros de lot hors ligne et contrôle 100 % sur votre appareil : vos traitements ne quittent jamais votre téléphone.
```

---

## 6. Actions manuelles restant à la charge du propriétaire

1. Initialiser/pousser les modifications vers `https://github.com/DRCOMPUTER60290/medisnap`.
2. Installer `public/downloads/MediSnap-Vigilance-Accueil-test.apk` sur votre téléphone Android (`adb install public/downloads/MediSnap-Vigilance-Accueil-test.apk`) pour validation manuelle sans toucher à votre installation Play Store.
3. Déployer le backend public Firebase si souhaité (`cd functions && npm install && npm run build && firebase deploy --only functions`).
4. Incrémenter `versionCode` / `versionName`, signer le bundle `./gradlew :app:bundleRelease` avec votre `my-upload-key.jks` et soumettre la mise à jour sur Play Console.
