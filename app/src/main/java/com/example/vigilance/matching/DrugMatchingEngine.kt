package com.example.vigilance.matching

import com.example.data.model.Medication
import com.example.vigilance.model.AlertCategory
import com.example.vigilance.model.MatchLevel
import com.example.vigilance.model.VigilanceAlertEntity
import com.example.vigilance.model.VigilanceAlertMatchEntity

data class MatchEvaluation(
    val level: MatchLevel,
    val criteria: String,
    val reason: String,
    val requiresBatchVerification: Boolean = false,
    val requiresRouteVerification: Boolean = false
)

/**
 * Moteur local d'appariement strictement hors-cloud :
 * - Aucun traitement personnel ne quitte l'appareil.
 * - Hiérarchie des critères : CIP13 > CIS > substanceId > DCI > nom commercial > dosage > forme > voie > lot.
 * - Empêche les faux positifs par voie d'administration (ex : Diclofénac gel vs comprimé) ou numéro de lot hors rappel.
 */
object DrugMatchingEngine {

    fun matchAll(
        medications: List<Medication>,
        alerts: List<VigilanceAlertEntity>
    ): List<VigilanceAlertMatchEntity> {
        val results = mutableListOf<VigilanceAlertMatchEntity>()
        val now = System.currentTimeMillis()
        for (med in medications.filter { !it.archived }) {
            for (alert in alerts.filter { it.isActive && !it.isDismissed }) {
                val evaluation = evaluateMatch(med, alert)
                if (evaluation.level != MatchLevel.NO_MATCH) {
                    results.add(
                        VigilanceAlertMatchEntity(
                            matchKey = "${med.id}_${alert.alertId}",
                            medicationId = med.id,
                            medicationName = med.name,
                            alertId = alert.alertId,
                            matchLevel = evaluation.level.name,
                            matchCriteria = evaluation.criteria,
                            matchReason = evaluation.reason,
                            requiresBatchVerification = evaluation.requiresBatchVerification,
                            requiresRouteVerification = evaluation.requiresRouteVerification,
                            notified = false,
                            matchedAtMs = now
                        )
                    )
                }
            }
        }
        return results
    }

    fun evaluateMatch(medication: Medication, alert: VigilanceAlertEntity): MatchEvaluation {
        val medCip13 = medication.cip13Code.trim()
        val medCis = medication.cisCode.trim()
        val medSubstance = medication.substanceId.trim()
        val medDci = MedicationIdentifier.normalizeText(medication.activeIngredient)
        val medName = MedicationIdentifier.normalizeText(medication.name)
        val medDosage = MedicationIdentifier.normalizeDosage(medication.dosage)
        val medRoute = MedicationIdentifier.normalizeRoute(medication.administrationRoute, medication.form)
        val medBatch = medication.batchNumber.trim()

        if (medCip13.isBlank() && medCis.isBlank() && medSubstance.isBlank() && medDci.isBlank() && medName.length < 2) {
            return MatchEvaluation(
                level = MatchLevel.INSUFFICIENT_DATA,
                criteria = "INSUFFICIENT_DATA",
                reason = "Données du traitement insuffisantes pour vérifier une correspondance."
            )
        }

        // 1. Correspondance exacte CIP13
        val cipMatch = medCip13.isNotBlank() && alert.cip13Codes.any { it.trim() == medCip13 }
        // 2. Correspondance exacte CIS
        val cisMatch = medCis.isNotBlank() && alert.cisCodes.any { it.trim() == medCis }

        // Si ni CIP13 ni CIS, tester substance / DCI / nom commercial
        val substanceMatch = medSubstance.isNotBlank() &&
            alert.substanceIds.any { it.trim().equals(medSubstance, ignoreCase = true) }

        val dciMatch = medDci.isNotBlank() && alert.activeIngredients.any {
            val normAlertDci = MedicationIdentifier.normalizeText(it)
            normAlertDci == medDci || normAlertDci.contains(medDci) || medDci.contains(normAlertDci)
        }

        val brandMatch = medName.isNotBlank() && alert.medicationNames.any {
            val normAlertBrand = MedicationIdentifier.normalizeText(it)
            val primaryToken = normAlertBrand.substringBefore(" ")
            normAlertBrand == medName ||
                (primaryToken.length >= 4 && medName.contains(primaryToken)) ||
                (medName.length >= 4 && normAlertBrand.contains(medName))
        }

        if (!cipMatch && !cisMatch && !substanceMatch && !dciMatch && !brandMatch) {
            return MatchEvaluation(
                level = MatchLevel.NO_MATCH,
                criteria = "NONE",
                reason = "Aucun identifiant commun avec cette alerte."
            )
        }

        // 3. Vérification stricte de la voie d'administration (sauf si CIP13 exact)
        val alertRoutes = alert.administrationRoutes
            .map { MedicationIdentifier.normalizeRoute(it) }
            .filter { it.isNotBlank() }

        if (!cipMatch && alertRoutes.isNotEmpty()) {
            if (medRoute.isNotBlank() && medRoute !in alertRoutes) {
                return MatchEvaluation(
                    level = MatchLevel.NO_MATCH,
                    criteria = "ROUTE_MISMATCH",
                    reason = "Voie d'administration différente (traitement : $medRoute ; alerte : ${alert.administrationRoutes.joinToString()})."
                )
            }
        }

        // 4. Vérification du dosage si l'alerte cible des dosages précis (hors CIP13 exact)
        val alertStrengths = alert.strengths
            .map { MedicationIdentifier.normalizeDosage(it) }
            .filter { it.isNotBlank() }

        val dosageCompatible = cipMatch || cisMatch || alertStrengths.isEmpty() || medDosage.isBlank() ||
            alertStrengths.any { it == medDosage }

        if (!dosageCompatible) {
            return MatchEvaluation(
                level = MatchLevel.NO_MATCH,
                criteria = "DOSAGE_MISMATCH",
                reason = "Dosage différent de celui visé par l'alerte (${alert.strengths.joinToString()})."
            )
        }

        // 5. Vérification des lots si rappel ciblant des lots précis
        val alertBatches = alert.affectedBatchNumbers.map { it.trim().uppercase() }.filter { it.isNotEmpty() }
        if (alert.categoryEnum == AlertCategory.OFFICIAL_RECALL && alertBatches.isNotEmpty()) {
            return when {
                medBatch.isBlank() -> MatchEvaluation(
                    level = MatchLevel.POSSIBLE_MATCH,
                    criteria = primaryCriterionLabel(cipMatch, cisMatch, substanceMatch, dciMatch),
                    reason = "Rappel ciblant des lots précis (${alertBatches.take(4).joinToString()}) : vérifiez le numéro de lot sur votre boîte.",
                    requiresBatchVerification = true
                )
                medBatch.uppercase() in alertBatches -> MatchEvaluation(
                    level = MatchLevel.CONFIRMED_MATCH,
                    criteria = "BATCH_CONFIRMED_${primaryCriterionLabel(cipMatch, cisMatch, substanceMatch, dciMatch)}",
                    reason = "Lot $medBatch directement concerné par ce rappel officiel."
                )
                else -> MatchEvaluation(
                    level = MatchLevel.NO_MATCH,
                    criteria = "BATCH_EXCLUDED",
                    reason = "Votre lot ($medBatch) ne fait pas partie des lots rappelés."
                )
            }
        }

        // 6. Vérification route manquante lorsque l'alerte est restreinte à une voie spécifique
        if (!cipMatch && !cisMatch && alertRoutes.isNotEmpty() && medRoute.isBlank()) {
            return MatchEvaluation(
                level = MatchLevel.POSSIBLE_MATCH,
                criteria = primaryCriterionLabel(cipMatch, cisMatch, substanceMatch, dciMatch),
                reason = "Alerte limitée à la voie ${alert.administrationRoutes.joinToString()} : vérifiez la forme de votre traitement.",
                requiresRouteVerification = true
            )
        }

        // 7. Résolution finale de certitude
        return when {
            cipMatch -> MatchEvaluation(
                level = MatchLevel.CONFIRMED_MATCH,
                criteria = "CIP13",
                reason = "Correspondance exacte par code CIP13 ($medCip13)."
            )
            cisMatch -> MatchEvaluation(
                level = MatchLevel.CONFIRMED_MATCH,
                criteria = "CIS",
                reason = "Correspondance exacte par code CIS ($medCis)."
            )
            substanceMatch || dciMatch -> {
                val strongConfirmation = (alertRoutes.isEmpty() || medRoute in alertRoutes) &&
                    (alertStrengths.isEmpty() || (medDosage.isNotBlank() && medDosage in alertStrengths))
                if (strongConfirmation) {
                    MatchEvaluation(
                        level = MatchLevel.CONFIRMED_MATCH,
                        criteria = if (substanceMatch) "SUBSTANCE_ID" else "DCI",
                        reason = "Même principe actif (${medication.activeIngredient.ifBlank { alert.activeIngredients.firstOrNull().orEmpty() }}) et voie compatible."
                    )
                } else {
                    MatchEvaluation(
                        level = MatchLevel.POSSIBLE_MATCH,
                        criteria = if (substanceMatch) "SUBSTANCE_ID" else "DCI",
                        reason = "Principe actif identique — vérifiez le dosage ou la présentation exacte."
                    )
                }
            }
            else -> MatchEvaluation(
                level = MatchLevel.POSSIBLE_MATCH,
                criteria = "BRAND_NAME",
                reason = "Correspondance par nom commercial (${medication.name}) — confirmez le code CIP13/CIS si disponible."
            )
        }
    }

    private fun primaryCriterionLabel(
        cipMatch: Boolean,
        cisMatch: Boolean,
        substanceMatch: Boolean,
        dciMatch: Boolean
    ): String = when {
        cipMatch -> "CIP13"
        cisMatch -> "CIS"
        substanceMatch -> "SUBSTANCE_ID"
        dciMatch -> "DCI"
        else -> "BRAND_NAME"
    }
}
