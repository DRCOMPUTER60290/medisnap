# Architecture MediSnap Vigilance

## 1. Principe de souveraineté et confidentialité (Zéro PII Cloud)

- **Sur l'appareil uniquement (Room + SharedPreferences + Keystore)** : liste des médicaments de l'utilisateur, posologies, historiques de prise, numéros de lot personnels, dates de péremption, profils famille, correspondances locales (`vigilance_alert_matches`) et état lu/masqué des alertes.
- **Dans Firebase Firestore (données strictement publiques)** : alertes sanitaires normalisées (`vigilance_alerts`), état des sources publiques (`vigilance_sources`), index public des spécialités (`drug_references_public`), file de relecture humaine (`vigilance_review_queue`), journaux de collecte (`vigilance_sync_logs`) et budget Gemini (`vigilance_config`).
- **Notifications push FCM** : topic public `vigilance_public_updates` contenant uniquement `{ "action": "SYNC_VIGILANCE", "priorityHint": "..." }` sans aucun nom de médicament ni identifiant patient. L'application déclenche une synchronisation et effectue le rapprochement localement.

---

## 2. Collecte Cloud Functions (`/functions/`) — Non déployée par défaut

| Source | Fréquence recommandée | Méthode | Remarques |
| :--- | :---: | :--- | :--- |
| ANSM | 1h | Flux RSS / pages sécurité & ruptures | Prioritaire pour rappels de lots et ruptures |
| EMA | 6h | Flux RSS / sécurité européenne | Décisions européennes |
| Revue Prescrire | 24h | Bilan annuel PDF 2026 & synthèses publiques | Séparé réglementairement (`INDEPENDENT_EVALUATION`) |
| BDPM | 24h | Fichiers TSV officiels (CIS, CIP, compo) | Référentiel CIS / CIP13 / DCI / voie |
| HAS | 24h | Flux RSS recommandations & avis CT | Mises à jour de bonne pratique |
| Data.gouv.fr | 24h | API ouverte jeux de données santé | Vérification croisée des jeux BDPM |
| PubMed / NCBI | 7j (168h) | E-utilities API JSON | Signaux pharmacovigilance (`SCIENTIFIC_SIGNAL`) |
| VIDAL | Optionnel (désactivé) | Connecteur API authentifié | Activé uniquement avec contrat/clé autorisée |

### Coût estimé Cloud Functions / Scheduler / Gemini
- Pour 1 appel ANSM/h + 5 sources/jour + 1 appel PubMed/semaine (~1 100 exécutions/mois) : reste généralement dans le **palier gratuit Google Cloud** (Cloud Functions v2 + Cloud Scheduler 3 jobs gratuits puis 0,10 $/job/mois) ; le budget quotidien de jetons Gemini est plafonné via `vigilance_config/global` avec disjoncteur automatique (`circuitBreakerOpen`).
- **Déploiement manuel requis après autorisation** :
  ```bash
  cd functions && npm install && npm run build
  firebase deploy --only functions,firestore:rules,firestore:indexes
  ```

---

## 3. Règles d'appariement local (`DrugMatchingEngine`)

1. **Identifiants exacts** : CIP13 (`34009...`) puis CIS (8 chiffres) -> `CONFIRMED_MATCH`.
2. **Principe actif / nom commercial** : correspondance normalisée (`substanceId` / DCI / nom commercial).
3. **Séparation stricte par voie d'administration** : ex. Diclofénac voie orale (`Comprimé`) vs voie cutanée (`Gel` / Voltarène Emulgel) -> `NO_MATCH` (`ROUTE_MISMATCH`).
4. **Rappels ciblés par lot** :
   - Lot présent sur l'alerte mais absent chez l'utilisateur -> `POSSIBLE_MATCH` avec demande de vérification du lot.
   - Lot présent et correspondant -> `CONFIRMED_MATCH`.
   - Lot présent et non visé -> `NO_MATCH` (`BATCH_EXCLUDED`).

---

## 4. Limites réglementaires & Checklist de validation avant mise en production

- **Statut réglementaire** : outil d'aide à l'information et au suivi personnel ; ne constitue **pas** un Dispositif Médical (DM) au sens du règlement (UE) 2017/745 (MDR), sous réserve de conserver des libellés strictement informatifs et non prescriptifs.
- **RGPD / HDS** : les données de santé restent exclusivement sur l'appareil (ou sur le serveur WebDAV souverain choisi par l'utilisateur avec chiffrement E2EE AES-256-GCM). Si une synchronisation cloud de données patient est ajoutée ultérieurement, un hébergement **HDS** et une AIPD dédiée seront obligatoires.
- **Checklist humaine / clinique pré-production** :
  - [ ] Validation par un pharmacien des fiches initiales `BundledVigilanceData` et de la séparation Prescrire / ANSM.
  - [ ] Vérification juridique des conditions d'utilisation et licences (Prescrire, BDPM, PubMed, VIDAL si activé).
  - [ ] Relecture des alertes classées `GEMINI_EXTRACTED_PENDING_REVIEW` dans `vigilance_review_queue` avant publication aux patients.
  - [ ] Configuration de l'alerte e-mail administrateur (`drcomputer60290@gmail.com`) et des secrets Cloud Functions avant `firebase deploy --only functions`.
