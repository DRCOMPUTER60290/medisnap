# Changelog — MediSnap

## [2.1.0] — MediSnap Vigilance Compléments & Catalogue Prescrire 2026 (2026-12-18)

### Ajouté & Amélioré
- **Catalogue officiel complet hors-ligne Prescrire Bilan 2026 (`vigilance_prescrire_2026_snapshot.json`, v2026.1.0)** :
  - **108 fiches actives UE** dont **89 spécialités/substances commercialisées en France** (reliées à de véritables codes CIS/CIP13 BDPM) et **19 non commercialisées en France**, plus **2 retraits historiques 2026** (`isActive = false`, acide obéticholique et piracétam), complétées par 3 alertes officielles ANSM (dont suspension d'AMM Pholcodine).
- **Contrôle atomique & Rollback éditions** :
  - Validation atomique d'instantané côté Cloud Functions (`publishAtomicCatalogUpdate`, `rollbackPrescrireCatalogSnapshot`, `diffCatalogEditions`) et côté Android (`VigilanceRepository.applyValidatedCatalogSnapshot`), rejetant tout instantané vide/corrompu sans effacer le cache existant.
- **UX Catalogue, Priorités & Correspondances personnelles directes** :
  - Fiches enrichies (`PharmaceuticalFormThumbnail`, périmètre FR/UE, compteur `+N info(s) pour cette substance`, badge de priorité cliquable ouvrant `PriorityExplanationDialog`), filtres séparés `"Dans mes médicaments"` / `"Correspondance à vérifier"` / `"Historique retraits"`, recherche insensible aux accents et à la casse.
  - Rétroaction directe sur `DashboardScreen` (*Programme du jour* + compteurs distincts confirmés / à vérifier + raccourci `"Mes médicaments concernés"`) et sur `MedicationsScreen`, sans aucun badge vert `"sans danger"`.
  - Recalcul automatique des correspondances dès l'ajout, la modification ou la suppression d'un médicament.
- **APK de test latéral (`vigilanceTest`)** : `public/downloads/MediSnap-Vigilance-Accueil-test.apk` (`com.aistudio.medisnap.medapp.vigilance.test`), installable côte à côte avec l'application de production.
- **Recette & Captures** : Suite `VigilanceComplementsAcceptanceTest` (C01–C14), tests collecteur (`functions/test/collector.test.mjs`, 7/7) et captures `VigilanceScreenshotsTest`.

## [2.0.0] — MediSnap Vigilance (2026-12-18)

### Ajouté
- **Module MediSnap Vigilance (Local-First + Cloud Public Zéro-PII)** :
  - Base de données publique Firestore (`vigilance_alerts`, `vigilance_sources`, `drug_references_public`, `vigilance_review_queue`, `vigilance_sync_logs`, `vigilance_config`) protégée par `firestore.rules` et testée via `firestore.test.js`.
  - Collecteur serveur Cloud Functions v2 (`/functions/`) : ANSM, Revue Prescrire (*Médicaments à écarter*, bilan 2026), BDPM, EMA, HAS, Data.gouv.fr, PubMed et connecteur VIDAL conditionnel, avec analyse structurée Gemini, protection anti-prompt-injection, déduplication par `contentHash`, backoff exponentiel, disjoncteur de quota et file de validation humaine.
  - Migration Room `v1 -> v2` (`MIGRATION_1_2`) sans perte de données, ajout des tables `drug_reference`, `drug_reference_versions`, `vigilance_sources`, `vigilance_alerts`, `vigilance_alert_matches`.
  - Extension de `CryptoSyncEngine` (`CURRENT_VERSION = 3`) rétrocompatible avec les archives `.medisnap` v1 et v2.
  - Identification pharmaceutique locale `MedicationIdentifier` (GS1 DataMatrix `(01)`/`(17)`/`(10)`, CIP13, CIS, DCI/forme/voie) et moteur d'appariement `DrugMatchingEngine` (séparation stricte par voie d'administration et vérification des numéros de lot).
  - Extension du scanner `AiScanScreen` & `GeminiScannerService` pour extraire CIS/CIP13/lot/péremption/voie et afficher une vérification Vigilance non bloquante.
  - Notifications sur 6 canaux Android (`VigilanceNotificationManager`) avec confidentialité sur écran verrouillé et heures silencieuses, `WorkManager` (`VigilanceSyncWorker`), écouteur FCM public (`VigilanceMessagingService`) et deep link `medisnap://vigilance/alert/{alertId}`.
  - Écrans Compose : `VigilanceScreen`, `AlertDetailScreen`, `VigilanceSettingsScreen`, `VigilanceAdminScreen`, carte Vigilance sur `DashboardScreen` et badge de navigation.
- **Tests automatisés** : `MedicationIdentifierTest`, `DrugMatchingEngineTest`, `AppDatabaseMigrationTest`, `CryptoSyncV3CompatibilityTest`, `VigilanceNotificationAndSyncTest`, `VigilanceUiTest`, `firestore.test.js`, `functions/test/collector.test.mjs`.
