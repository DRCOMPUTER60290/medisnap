package com.example.vigilance.data

import android.content.Context
import com.example.vigilance.model.AlertCategory
import com.example.vigilance.model.AlertPriority
import com.example.vigilance.model.DrugReferenceEntity
import com.example.vigilance.model.SourceHealthStatus
import com.example.vigilance.model.VerificationStatus
import com.example.vigilance.model.VigilanceAlertEntity
import com.example.vigilance.model.VigilanceSourceEntity
import com.example.vigilance.model.VigilanceSourceType
import com.example.vigilance.model.toPipeString
import org.json.JSONArray
import org.json.JSONObject

data class CatalogSnapshotMetadata(
    val snapshotVersion: String = "2026.1.0",
    val editionYear: Int = 2026,
    val sourceName: String = "Revue Prescrire — Tome 44 N° 506 (Décembre 2025)",
    val sourceUrl: String = BundledVigilanceData.PRESCRIRE_BILAN_2026_URL,
    val verifiedAtIso: String = "2026-12-18T00:00:00Z",
    val expectedTotalEuCount: Int = 108,
    val expectedFranceCount: Int = 89,
    val withdrawnHistoryCount: Int = 2,
    val coverageNote: String = ""
)

data class LoadedBundledCatalog(
    val metadata: CatalogSnapshotMetadata,
    val alerts: List<VigilanceAlertEntity>,
    val bdpmReferences: List<DrugReferenceEntity>,
    val loadedFromAssets: Boolean
)

object BundledVigilanceData {

    const val SNAPSHOT_ASSET_PATH = "vigilance_prescrire_2026_snapshot.json"
    const val BUNDLED_SNAPSHOT_VERSION = "2026.1.0"

    const val PRESCRIRE_BILAN_2026_URL =
        "https://www.prescrire.org/portals/0/Pdf/Bilan/Pour_mieux-soigner_des_medicaments_a_ecarter__bilan_2026.pdf"

    const val MEDICAL_DISCLAIMER =
        "Information issue de sources officielles ou scientifiques. Ne modifiez et n'interrompez jamais votre traitement sans l'avis d'un médecin ou d'un pharmacien."

    fun loadCatalogFromAssets(context: Context?): LoadedBundledCatalog {
        if (context == null) {
            return LoadedBundledCatalog(
                metadata = CatalogSnapshotMetadata(
                    snapshotVersion = "starter-fallback",
                    expectedTotalEuCount = starterAlerts.count { it.sourceType == VigilanceSourceType.PRESCRIRE.name },
                    expectedFranceCount = starterAlerts.count { it.sourceType == VigilanceSourceType.PRESCRIRE.name }
                ),
                alerts = starterAlerts,
                bdpmReferences = bdpmStarterReferences,
                loadedFromAssets = false
            )
        }
        return runCatching {
            val rawJson = context.assets.open(SNAPSHOT_ASSET_PATH).bufferedReader().use { it.readText() }
            parseSnapshotJson(rawJson)
        }.getOrElse {
            LoadedBundledCatalog(
                metadata = CatalogSnapshotMetadata(snapshotVersion = "starter-fallback"),
                alerts = starterAlerts,
                bdpmReferences = bdpmStarterReferences,
                loadedFromAssets = false
            )
        }
    }

    fun parseSnapshotJson(rawJson: String): LoadedBundledCatalog {
        val root = JSONObject(rawJson)
        val metaObj = root.optJSONObject("metadata") ?: JSONObject()
        val entriesArr = root.optJSONArray("entries") ?: JSONArray()
        val refsArr = root.optJSONArray("bdpmReferences") ?: JSONArray()
        val nowMs = System.currentTimeMillis()

        val parsedEntries = buildList {
            for (i in 0 until entriesArr.length()) {
                val obj = entriesArr.optJSONObject(i) ?: continue
                val alertId = obj.optString("alertId").trim()
                val title = obj.optString("title").trim()
                val sourceType = obj.optString("sourceType").trim()
                if (alertId.isEmpty() || title.isEmpty() || sourceType.isEmpty()) continue

                val summaryBody = obj.optString("summary").trim()
                val fullSummary = if (summaryBody.contains(MEDICAL_DISCLAIMER)) {
                    summaryBody
                } else {
                    "$summaryBody\n\n$MEDICAL_DISCLAIMER"
                }

                val regulatoryStatus = obj.optString("regulatoryStatus", "INDEPENDENT_EVALUATION").let {
                    if (sourceType == VigilanceSourceType.PRESCRIRE.name && it == "OFFICIAL_DECISION") {
                        "INDEPENDENT_EVALUATION"
                    } else it
                }

                add(
                    VigilanceAlertEntity(
                        alertId = alertId,
                        sourceId = obj.optString("sourceId", "prescrire_fr"),
                        sourceName = obj.optString("sourceName", "Revue Prescrire"),
                        sourceType = sourceType,
                        sourceUrl = obj.optString("sourceUrl", PRESCRIRE_BILAN_2026_URL),
                        sourceDocumentId = obj.optString("sourceDocumentId", alertId),
                        sourcePublicationDate = obj.optLong("sourcePublicationDate", 1764547200000L),
                        sourceUpdateDate = obj.optLong("sourceUpdateDate", 1764547200000L),
                        fetchedAt = nowMs,
                        title = title,
                        originalTitle = obj.optString("originalTitle", title),
                        summary = fullSummary,
                        evidenceReferencesPipe = obj.optString("sourceUrl", PRESCRIRE_BILAN_2026_URL),
                        category = AlertCategory.fromRaw(obj.optString("category", AlertCategory.DRUG_AVOID.name)).name,
                        priority = AlertPriority.fromRaw(obj.optString("priority", AlertPriority.WARNING.name)).name,
                        regulatoryStatus = regulatoryStatus,
                        medicationNamesPipe = obj.optJSONArray("medicationNames").toStringList().toPipeString(),
                        activeIngredientsPipe = obj.optJSONArray("activeIngredients").toStringList().toPipeString(),
                        substanceIdsPipe = obj.optJSONArray("substanceIds").toStringList().toPipeString(),
                        cisCodesPipe = obj.optJSONArray("cisCodes").toStringList().toPipeString(),
                        cip13CodesPipe = obj.optJSONArray("cip13Codes").toStringList().toPipeString(),
                        strengthsPipe = obj.optJSONArray("strengths").toStringList().toPipeString(),
                        pharmaceuticalFormsPipe = obj.optJSONArray("pharmaceuticalForms").toStringList().toPipeString(),
                        administrationRoutesPipe = obj.optJSONArray("administrationRoutes").toStringList().toPipeString(),
                        reportedRisks = obj.optString("reportedRisks"),
                        officialInstructions = obj.optString("officialInstructions"),
                        geographicScope = obj.optString("geographicScope", "France / UE"),
                        verificationStatus = VerificationStatus.fromRaw(
                            obj.optString("verificationStatus", VerificationStatus.OFFICIAL_VERIFIED.name)
                        ).name,
                        contentHash = obj.optString("contentHash", alertId),
                        revisionNumber = obj.optInt("revisionNumber", 1).coerceAtLeast(1),
                        createdAt = nowMs,
                        updatedAt = nowMs,
                        isActive = obj.optBoolean("isActive", true),
                        isRead = false,
                        isDismissed = false,
                        therapeuticDomain = obj.optString("therapeuticDomain"),
                        prescrireYear = obj.optInt("prescrireYear", 2026),
                        prescrireStatusChange = obj.optString("prescrireStatusChange")
                    )
                )
            }
        }

        if (parsedEntries.isEmpty()) {
            throw IllegalStateException("Instantané Prescrire vide ou invalide.")
        }

        val parsedRefs = buildList {
            for (i in 0 until refsArr.length()) {
                val obj = refsArr.optJSONObject(i) ?: continue
                val cis = obj.optString("cisCode").trim()
                val commercialName = obj.optString("commercialName").trim()
                if (cis.isEmpty() || commercialName.isEmpty()) continue
                add(
                    DrugReferenceEntity(
                        cisCode = cis,
                        commercialName = commercialName,
                        activeIngredient = obj.optString("activeIngredient"),
                        substanceId = obj.optString("substanceId"),
                        dosage = obj.optString("dosage"),
                        unit = obj.optString("unit"),
                        pharmaceuticalForm = obj.optString("pharmaceuticalForm"),
                        administrationRoute = obj.optString("administrationRoute"),
                        laboratory = obj.optString("laboratory"),
                        commercializationStatus = obj.optString("commercializationStatus", "Commercialisée"),
                        ammStatus = obj.optString("ammStatus", "Autorisation active"),
                        genericGroup = obj.optString("genericGroup"),
                        cip7Code = obj.optString("cip7Code"),
                        cip13Code = obj.optString("cip13Code"),
                        noticeUrl = obj.optString("noticeUrl"),
                        rcpUrl = obj.optString("rcpUrl"),
                        versionTag = "BDPM-2026.1"
                    )
                )
            }
        }

        val activeEuCount = parsedEntries.count { it.isActive }
        val franceCount = metaObj.optInt(
            "extractedFranceCount",
            parsedEntries.count { it.isActive && !it.geographicScope.contains("non commercialisé", ignoreCase = true) }
        )
        val withdrawnCount = parsedEntries.count { !it.isActive }

        val metadata = CatalogSnapshotMetadata(
            snapshotVersion = metaObj.optString("snapshotVersion", BUNDLED_SNAPSHOT_VERSION),
            editionYear = metaObj.optInt("editionYear", 2026),
            sourceName = metaObj.optString("sourceName", "Revue Prescrire — Tome 44 N° 506 (Décembre 2025)"),
            sourceUrl = metaObj.optString("sourceUrl", PRESCRIRE_BILAN_2026_URL),
            verifiedAtIso = metaObj.optString("verifiedAtIso", "2026-12-18T00:00:00Z"),
            expectedTotalEuCount = metaObj.optInt("extractedActiveCount", activeEuCount),
            expectedFranceCount = franceCount,
            withdrawnHistoryCount = metaObj.optInt("withdrawnHistoryCount", withdrawnCount),
            coverageNote = metaObj.optString("coverageNote")
        )

        val mergedAlerts = (parsedEntries + ansmStarterAlerts).distinctBy { it.alertId }
        val mergedRefs = (bdpmStarterReferences + parsedRefs).distinctBy { it.cisCode }

        return LoadedBundledCatalog(
            metadata = metadata,
            alerts = mergedAlerts,
            bdpmReferences = mergedRefs,
            loadedFromAssets = true
        )
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return buildList {
            for (i in 0 until length()) {
                val item = optString(i).trim()
                if (item.isNotEmpty()) add(item)
            }
        }
    }

    val defaultSources: List<VigilanceSourceEntity> = listOf(
        VigilanceSourceEntity(
            sourceId = "ansm_fr",
            name = "ANSM — Agence nationale de sécurité du médicament",
            sourceType = VigilanceSourceType.ANSM.name,
            officialUrl = "https://ansm.sante.fr/informations-de-securite",
            enabled = true,
            frequencyHours = 1,
            status = SourceHealthStatus.HEALTHY.name
        ),
        VigilanceSourceEntity(
            sourceId = "prescrire_fr",
            name = "Revue Prescrire — Médicaments à écarter",
            sourceType = VigilanceSourceType.PRESCRIRE.name,
            officialUrl = PRESCRIRE_BILAN_2026_URL,
            enabled = true,
            frequencyHours = 24,
            status = SourceHealthStatus.HEALTHY.name
        ),
        VigilanceSourceEntity(
            sourceId = "bdpm_fr",
            name = "BDPM — Base de Données Publique des Médicaments",
            sourceType = VigilanceSourceType.BDPM.name,
            officialUrl = "https://base-donnees-publique.medicaments.gouv.fr/",
            enabled = true,
            frequencyHours = 24,
            status = SourceHealthStatus.HEALTHY.name
        ),
        VigilanceSourceEntity(
            sourceId = "ema_eu",
            name = "EMA — Agence européenne des médicaments",
            sourceType = VigilanceSourceType.EMA.name,
            officialUrl = "https://www.ema.europa.eu/en/human-regulatory-overview/post-authorisation/pharmacovigilance-post-authorisation",
            enabled = true,
            frequencyHours = 6,
            status = SourceHealthStatus.HEALTHY.name
        ),
        VigilanceSourceEntity(
            sourceId = "has_fr",
            name = "HAS — Haute Autorité de Santé",
            sourceType = VigilanceSourceType.HAS.name,
            officialUrl = "https://www.has-sante.fr/",
            enabled = true,
            frequencyHours = 24,
            status = SourceHealthStatus.HEALTHY.name
        ),
        VigilanceSourceEntity(
            sourceId = "datagouv_fr",
            name = "Data.gouv.fr — Jeux de données publics santé",
            sourceType = VigilanceSourceType.DATAGOUV.name,
            officialUrl = "https://www.data.gouv.fr/datasets/base-publique-des-medicaments/",
            enabled = true,
            frequencyHours = 24,
            status = SourceHealthStatus.HEALTHY.name
        ),
        VigilanceSourceEntity(
            sourceId = "pubmed_ncbi",
            name = "PubMed / NCBI — Signaux pharmacovigilance",
            sourceType = VigilanceSourceType.PUBMED.name,
            officialUrl = "https://pubmed.ncbi.nlm.nih.gov/",
            enabled = true,
            frequencyHours = 168,
            status = SourceHealthStatus.HEALTHY.name
        ),
        VigilanceSourceEntity(
            sourceId = "vidal_fr",
            name = "VIDAL — Connecteur API autorisé (si activé)",
            sourceType = VigilanceSourceType.VIDAL.name,
            officialUrl = "https://www.vidal.fr/",
            enabled = false,
            frequencyHours = 24,
            status = SourceHealthStatus.PAUSED.name
        )
    )

    val bdpmStarterReferences: List<DrugReferenceEntity> = listOf(
        DrugReferenceEntity(
            cisCode = "60234100",
            commercialName = "DOLIPRANE 1000 mg, comprimé",
            activeIngredient = "Paracétamol",
            substanceId = "sub_paracetamol",
            dosage = "1000 mg",
            unit = "mg",
            pharmaceuticalForm = "Comprimé",
            administrationRoute = "Orale",
            laboratory = "Opella Healthcare France",
            commercializationStatus = "Commercialisée",
            ammStatus = "Autorisation active",
            genericGroup = "PARACÉTAMOL 1000 mg",
            cip7Code = "3595583",
            cip13Code = "3400935955838",
            noticeUrl = "https://base-donnees-publique.medicaments.gouv.fr/affichageDoc.php?specid=60234100&typedoc=N",
            rcpUrl = "https://base-donnees-publique.medicaments.gouv.fr/affichageDoc.php?specid=60234100&typedoc=R"
        ),
        DrugReferenceEntity(
            cisCode = "60234101",
            commercialName = "DOLIPRANE 500 mg, comprimé",
            activeIngredient = "Paracétamol",
            substanceId = "sub_paracetamol",
            dosage = "500 mg",
            unit = "mg",
            pharmaceuticalForm = "Comprimé",
            administrationRoute = "Orale",
            laboratory = "Opella Healthcare France",
            commercializationStatus = "Commercialisée",
            ammStatus = "Autorisation active",
            genericGroup = "PARACÉTAMOL 500 mg",
            cip7Code = "3595577",
            cip13Code = "3400935955777",
            noticeUrl = "https://base-donnees-publique.medicaments.gouv.fr/affichageDoc.php?specid=60234101&typedoc=N",
            rcpUrl = "https://base-donnees-publique.medicaments.gouv.fr/affichageDoc.php?specid=60234101&typedoc=R"
        ),
        DrugReferenceEntity(
            cisCode = "64728192",
            commercialName = "AMOXICILLINE BIOGARAN 500 mg, gélule",
            activeIngredient = "Amoxicilline",
            substanceId = "sub_amoxicilline",
            dosage = "500 mg",
            unit = "mg",
            pharmaceuticalForm = "Gélule",
            administrationRoute = "Orale",
            laboratory = "Biogaran",
            commercializationStatus = "Commercialisée",
            ammStatus = "Autorisation active",
            genericGroup = "AMOXICILLINE 500 mg",
            cip7Code = "3401122",
            cip13Code = "3400934011221",
            noticeUrl = "https://base-donnees-publique.medicaments.gouv.fr/affichageDoc.php?specid=64728192&typedoc=N",
            rcpUrl = "https://base-donnees-publique.medicaments.gouv.fr/affichageDoc.php?specid=64728192&typedoc=R"
        ),
        DrugReferenceEntity(
            cisCode = "66418912",
            commercialName = "KARDEGIC 75 mg, poudre pour solution buvable en sachet-dose",
            activeIngredient = "Acétylsalicylate de DL-lysine",
            substanceId = "sub_aspirine_cardio",
            dosage = "75 mg",
            unit = "mg",
            pharmaceuticalForm = "Sachet",
            administrationRoute = "Orale",
            laboratory = "Sanofi Winthrop Industrie",
            commercializationStatus = "Commercialisée",
            ammStatus = "Autorisation active",
            genericGroup = "ACIDE ACÉTYLSALICYLIQUE 75 mg",
            cip7Code = "3360624",
            cip13Code = "3400933606244",
            noticeUrl = "https://base-donnees-publique.medicaments.gouv.fr/affichageDoc.php?specid=66418912&typedoc=N",
            rcpUrl = "https://base-donnees-publique.medicaments.gouv.fr/affichageDoc.php?specid=66418912&typedoc=R"
        ),
        DrugReferenceEntity(
            cisCode = "68230150",
            commercialName = "SPASFON 80 mg, comprimé enrobé",
            activeIngredient = "Phloroglucinol",
            substanceId = "sub_phloroglucinol",
            dosage = "80 mg",
            unit = "mg",
            pharmaceuticalForm = "Comprimé",
            administrationRoute = "Orale",
            laboratory = "Teva Santé",
            commercializationStatus = "Commercialisée",
            ammStatus = "Autorisation active",
            genericGroup = "PHLOROGLUCINOL 80 mg",
            cip7Code = "3098608",
            cip13Code = "3400930986080",
            noticeUrl = "https://base-donnees-publique.medicaments.gouv.fr/affichageDoc.php?specid=68230150&typedoc=N",
            rcpUrl = "https://base-donnees-publique.medicaments.gouv.fr/affichageDoc.php?specid=68230150&typedoc=R"
        ),
        DrugReferenceEntity(
            cisCode = "61294033",
            commercialName = "AUGMENTIN 1 g/125 mg ADULTES, poudre pour suspension buvable en sachet-dose",
            activeIngredient = "Amoxicilline / Acide clavulanique",
            substanceId = "sub_amox_clav",
            dosage = "1 g / 125 mg",
            unit = "mg",
            pharmaceuticalForm = "Sachet",
            administrationRoute = "Orale",
            laboratory = "GlaxoSmithKline",
            commercializationStatus = "Commercialisée",
            ammStatus = "Autorisation active",
            genericGroup = "AMOXICILLINE / ACIDE CLAVULANIQUE 1g/125mg",
            cip7Code = "3464322",
            cip13Code = "3400934643224"
        ),
        DrugReferenceEntity(
            cisCode = "65110920",
            commercialName = "DICLOFÉNAC MYLAN 50 mg, comprimé gastro-résistant",
            activeIngredient = "Diclofénac",
            substanceId = "sub_diclofenac",
            dosage = "50 mg",
            unit = "mg",
            pharmaceuticalForm = "Comprimé",
            administrationRoute = "Orale",
            laboratory = "Viatris Santé",
            commercializationStatus = "Commercialisée",
            ammStatus = "Autorisation active",
            genericGroup = "DICLOFÉNAC 50 mg",
            cip7Code = "3511092",
            cip13Code = "3400935110923"
        ),
        DrugReferenceEntity(
            cisCode = "65110999",
            commercialName = "VOLTARÈNE EMULGEL 1 %, gel",
            activeIngredient = "Diclofénac",
            substanceId = "sub_diclofenac",
            dosage = "1 %",
            unit = "%",
            pharmaceuticalForm = "Gel",
            administrationRoute = "Cutanée",
            laboratory = "Haleon France",
            commercializationStatus = "Commercialisée",
            ammStatus = "Autorisation active",
            genericGroup = "DICLOFÉNAC TOPIQUE 1%",
            cip7Code = "3321984",
            cip13Code = "3400933219840"
        ),
        DrugReferenceEntity(
            cisCode = "63087101",
            commercialName = "MOTILIUM 10 mg, comprimé pelliculé",
            activeIngredient = "Dompéridone",
            substanceId = "sub_domperidone",
            dosage = "10 mg",
            unit = "mg",
            pharmaceuticalForm = "Comprimé",
            administrationRoute = "Orale",
            laboratory = "Janssen-Cilag",
            commercializationStatus = "Commercialisée",
            ammStatus = "Autorisation active",
            genericGroup = "DOMPÉRIDONE 10 mg",
            cip7Code = "3234112",
            cip13Code = "3400932341122"
        ),
        DrugReferenceEntity(
            cisCode = "67123456",
            commercialName = "IBUPROFÈNE BIOGARAN 400 mg, comprimé pelliculé",
            activeIngredient = "Ibuprofène",
            substanceId = "sub_ibuprofene",
            dosage = "400 mg",
            unit = "mg",
            pharmaceuticalForm = "Comprimé",
            administrationRoute = "Orale",
            laboratory = "Biogaran",
            commercializationStatus = "Commercialisée",
            ammStatus = "Autorisation active",
            genericGroup = "IBUPROFÈNE 400 mg",
            cip7Code = "3612345",
            cip13Code = "3400936123456"
        )
    )

    val ansmStarterAlerts: List<VigilanceAlertEntity> = listOf(
        VigilanceAlertEntity(
            alertId = "ansm_suspension_pholcodine_officiel",
            sourceId = "ansm_fr",
            sourceName = "ANSM",
            sourceType = VigilanceSourceType.ANSM.name,
            sourceUrl = "https://ansm.sante.fr/informations-de-securite/suspension-des-autorisations-de-mise-sur-le-marche-des-medicaments-a-base-de-pholcodine",
            sourceDocumentId = "ansm-pholcodine-suspension",
            sourcePublicationDate = 1773500000000L,
            sourceUpdateDate = 1773500000000L,
            fetchedAt = System.currentTimeMillis(),
            title = "Décision ANSM : Suspension d'AMM et retrait des spécialités à base de pholcodine",
            originalTitle = "Suspension des AMM et rappel de lots — Pholcodine",
            summary = "Décision officielle ANSM / Commission européenne : suspension des autorisations de mise sur le marché et rappel de lots des sirops antitussifs à base de pholcodine en raison d'un risque de réaction anaphylactique croisée aux curares.\n\n$MEDICAL_DISCLAIMER",
            evidenceReferencesPipe = "https://ansm.sante.fr/informations-de-securite/suspension-des-autorisations-de-mise-sur-le-marche-des-medicaments-a-base-de-pholcodine",
            category = AlertCategory.WITHDRAWAL_SUSPENSION.name,
            priority = AlertPriority.CRITICAL.name,
            regulatoryStatus = "OFFICIAL_DECISION",
            medicationNamesPipe = listOf("Pholcodine", "Biocalyptol", "Dimétane sans sucre").toPipeString(),
            activeIngredientsPipe = listOf("Pholcodine").toPipeString(),
            substanceIdsPipe = listOf("sub_pholcodine").toPipeString(),
            cisCodesPipe = listOf("60000002").toPipeString(),
            cip13CodesPipe = emptyList<String>().toPipeString(),
            strengthsPipe = emptyList<String>().toPipeString(),
            pharmaceuticalFormsPipe = listOf("Sirop").toPipeString(),
            administrationRoutesPipe = listOf("Orale").toPipeString(),
            reportedRisks = "Risque de choc anaphylactique per-anesthésique aux curares.",
            officialInstructions = "Ne plus utiliser les spécialités contenant de la pholcodine ; rapportez les flacons en pharmacie.",
            geographicScope = "France / UE",
            verificationStatus = VerificationStatus.OFFICIAL_VERIFIED.name,
            contentHash = "seed_ansm_pholcodine_suspension",
            therapeuticDomain = "Pneumologie / ORL"
        ),
        VigilanceAlertEntity(
            alertId = "ansm_tension_amoxicilline_2026",
            sourceId = "ansm_fr",
            sourceName = "ANSM",
            sourceType = VigilanceSourceType.ANSM.name,
            sourceUrl = "https://ansm.sante.fr/disponibilites-des-produits-de-sante/medicaments",
            sourceDocumentId = "ansm-tension-amox-2026",
            sourcePublicationDate = 1773500000000L,
            sourceUpdateDate = 1773500000000L,
            fetchedAt = System.currentTimeMillis(),
            title = "Tension d'approvisionnement : Amoxicilline formes orales",
            originalTitle = "Disponibilité des spécialités à base d'amoxicilline",
            summary = "Suivi renforcé de la disponibilité des formes orales d'amoxicilline en officine. Les pharmaciens peuvent délivrer des alternatives adaptées selon les protocoles officiels.\n\n$MEDICAL_DISCLAIMER",
            evidenceReferencesPipe = "https://ansm.sante.fr/disponibilites-des-produits-de-sante/medicaments",
            category = AlertCategory.SUPPLY_TENSION.name,
            priority = AlertPriority.AVAILABILITY.name,
            regulatoryStatus = "OFFICIAL_DECISION",
            medicationNamesPipe = listOf("Amoxicilline", "Amoxicilline Biogaran").toPipeString(),
            activeIngredientsPipe = listOf("Amoxicilline").toPipeString(),
            substanceIdsPipe = listOf("sub_amoxicilline").toPipeString(),
            cisCodesPipe = listOf("64728192").toPipeString(),
            cip13CodesPipe = listOf("3400934011221").toPipeString(),
            strengthsPipe = listOf("500 mg", "1 g").toPipeString(),
            pharmaceuticalFormsPipe = listOf("Gélule", "Comprimé", "Suspension buvable").toPipeString(),
            administrationRoutesPipe = listOf("Orale").toPipeString(),
            reportedRisks = "Risque de délai ou de délivrance fractionnée en pharmacie.",
            officialInstructions = "Vérifiez la disponibilité auprès de votre pharmacie sans interrompre l'antibiothérapie prescrite.",
            geographicScope = "France",
            verificationStatus = VerificationStatus.OFFICIAL_VERIFIED.name,
            contentHash = "seed_ansm_tension_amox_2026",
            therapeuticDomain = "Infectiologie"
        ),
        VigilanceAlertEntity(
            alertId = "ansm_info_paracetamol_surdosage",
            sourceId = "ansm_fr",
            sourceName = "ANSM",
            sourceType = VigilanceSourceType.ANSM.name,
            sourceUrl = "https://ansm.sante.fr/dossiers-thematiques/paracetamol",
            sourceDocumentId = "ansm-info-paracetamol",
            sourcePublicationDate = 1771000000000L,
            sourceUpdateDate = 1771000000000L,
            fetchedAt = System.currentTimeMillis(),
            title = "Sécurité d'emploi : Paracétamol 1000 mg — règle de bon usage hépatique",
            originalTitle = "Bon usage du paracétamol : éviter le cumul de spécialités",
            summary = "Rappel ANSM : vérifier la présence cachée de paracétamol en cas d'association avec d'autres médicaments contre le rhume ou la douleur, et respecter l'intervalle entre les prises.\n\n$MEDICAL_DISCLAIMER",
            evidenceReferencesPipe = "https://ansm.sante.fr/dossiers-thematiques/paracetamol",
            category = AlertCategory.SAFETY_WARNING.name,
            priority = AlertPriority.INFORMATION.name,
            regulatoryStatus = "OFFICIAL_COMMUNICATION",
            medicationNamesPipe = listOf("Doliprane", "Paracétamol").toPipeString(),
            activeIngredientsPipe = listOf("Paracétamol").toPipeString(),
            substanceIdsPipe = listOf("sub_paracetamol").toPipeString(),
            cisCodesPipe = listOf("60234100", "60234101").toPipeString(),
            cip13CodesPipe = listOf("3400935955838", "3400935955777").toPipeString(),
            strengthsPipe = listOf("1000 mg", "500 mg").toPipeString(),
            pharmaceuticalFormsPipe = listOf("Comprimé", "Gélule", "Sachet").toPipeString(),
            administrationRoutesPipe = listOf("Orale").toPipeString(),
            reportedRisks = "Toxicité hépatique en cas de surdosage cumulatif.",
            officialInstructions = "Vérifiez toujours la composition des médicaments associés avec votre pharmacien.",
            geographicScope = "France",
            verificationStatus = VerificationStatus.OFFICIAL_VERIFIED.name,
            contentHash = "seed_ansm_info_paracetamol",
            therapeuticDomain = "Douleur / Fièvre"
        )
    )

    val starterAlerts: List<VigilanceAlertEntity> = ansmStarterAlerts + listOf(
        VigilanceAlertEntity(
            alertId = "prescrire_2026_diclofenac_oral",
            sourceId = "prescrire_fr",
            sourceName = "Revue Prescrire",
            sourceType = VigilanceSourceType.PRESCRIRE.name,
            sourceUrl = PRESCRIRE_BILAN_2026_URL,
            sourceDocumentId = "prescrire-2026-diclofenac",
            sourcePublicationDate = 1769900000000L,
            sourceUpdateDate = 1769900000000L,
            fetchedAt = System.currentTimeMillis(),
            title = "Prescrire 2026 — Diclofénac (voie orale / injectable) à écarter",
            originalTitle = "Diclofénac oral : balance bénéfices-risques défavorable",
            summary = "Selon le bilan Prescrire 2026, le diclofénac par voie générale expose à un surcroît d'événements cardiovasculaires par rapport à d'autres AINS (ibuprofène, naproxène).\n\n$MEDICAL_DISCLAIMER",
            evidenceReferencesPipe = PRESCRIRE_BILAN_2026_URL,
            category = AlertCategory.DRUG_AVOID.name,
            priority = AlertPriority.WARNING.name,
            regulatoryStatus = "INDEPENDENT_EVALUATION",
            medicationNamesPipe = listOf("Diclofénac", "Voltarène comprimé").toPipeString(),
            activeIngredientsPipe = listOf("Diclofénac").toPipeString(),
            substanceIdsPipe = listOf("sub_diclofenac").toPipeString(),
            cisCodesPipe = listOf("65110920").toPipeString(),
            cip13CodesPipe = listOf("3400935110923").toPipeString(),
            strengthsPipe = listOf("50 mg", "75 mg").toPipeString(),
            pharmaceuticalFormsPipe = listOf("Comprimé", "Gélule", "Suppositoire").toPipeString(),
            administrationRoutesPipe = listOf("Orale", "Rectale").toPipeString(),
            reportedRisks = "Risque cardiovasculaire accru (infarctus, insuffisance cardiaque) par voie orale/systémique.",
            officialInstructions = "Évaluation scientifique indépendante : discutez des alternatives antalgiques/AINS avec votre médecin lors du prochain renouvellement.",
            geographicScope = "France / Europe",
            verificationStatus = VerificationStatus.OFFICIAL_VERIFIED.name,
            contentHash = "seed_prescrire_diclofenac_2026",
            therapeuticDomain = "Rhumatologie / Douleur",
            prescrireYear = 2026,
            prescrireStatusChange = "Maintenu en 2026"
        ),
        VigilanceAlertEntity(
            alertId = "prescrire_2026_domperidone",
            sourceId = "prescrire_fr",
            sourceName = "Revue Prescrire",
            sourceType = VigilanceSourceType.PRESCRIRE.name,
            sourceUrl = PRESCRIRE_BILAN_2026_URL,
            sourceDocumentId = "prescrire-2026-domperidone",
            sourcePublicationDate = 1769900000000L,
            sourceUpdateDate = 1769900000000L,
            fetchedAt = System.currentTimeMillis(),
            title = "Prescrire 2026 — Dompéridone (Motilium) à écarter",
            originalTitle = "Dompéridone : troubles du rythme ventriculaire",
            summary = "La dompéridone expose à des troubles graves du rythme cardiaque (allongement du QT) et morts subites, pour une efficacité modeste dans les nausées.\n\n$MEDICAL_DISCLAIMER",
            evidenceReferencesPipe = PRESCRIRE_BILAN_2026_URL,
            category = AlertCategory.DRUG_AVOID.name,
            priority = AlertPriority.WARNING.name,
            regulatoryStatus = "INDEPENDENT_EVALUATION",
            medicationNamesPipe = listOf("Motilium", "Dompéridone").toPipeString(),
            activeIngredientsPipe = listOf("Dompéridone").toPipeString(),
            substanceIdsPipe = listOf("sub_domperidone").toPipeString(),
            cisCodesPipe = listOf("63087101").toPipeString(),
            cip13CodesPipe = listOf("3400932341122").toPipeString(),
            strengthsPipe = listOf("10 mg").toPipeString(),
            pharmaceuticalFormsPipe = listOf("Comprimé").toPipeString(),
            administrationRoutesPipe = listOf("Orale").toPipeString(),
            reportedRisks = "Troubles du rythme cardiaque ventriculaires graves.",
            officialInstructions = "Parlez-en avec votre médecin ou pharmacien avant toute prise.",
            geographicScope = "France / Europe",
            verificationStatus = VerificationStatus.OFFICIAL_VERIFIED.name,
            contentHash = "seed_prescrire_domperidone_2026",
            therapeuticDomain = "Gastro-entérologie",
            prescrireYear = 2026,
            prescrireStatusChange = "Maintenu en 2026"
        )
    )
}
