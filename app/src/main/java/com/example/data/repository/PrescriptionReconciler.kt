package com.example.data.repository

import com.example.data.api.PrescriptionMedicationItem
import com.example.data.api.PrescriptionScannerService
import com.example.data.model.Medication
import com.example.vigilance.matching.MedicationIdentifier

enum class PrescriptionAction(val labelFr: String) {
    ADD_NEW("Nouveau traitement"),
    UPDATE_EXISTING("Mise à jour"),
    UNCHANGED("Déjà conforme"),
    SUGGEST_ARCHIVE("Absent de l'ordonnance")
}

data class PrescriptionProposal(
    val id: String,
    val action: PrescriptionAction,
    val selected: Boolean,
    val item: PrescriptionMedicationItem,
    val matchedMedication: Medication? = null,
    val diffLines: List<String> = emptyList(),
    val addStockToExisting: Boolean = false
)

data class PrescriptionApplySummary(
    val addedCount: Int,
    val updatedCount: Int,
    val archivedCount: Int
)

object PrescriptionReconciler {

    fun buildProposals(
        extractedItems: List<PrescriptionMedicationItem>,
        currentMedications: List<Medication>
    ): List<PrescriptionProposal> {
        val proposals = mutableListOf<PrescriptionProposal>()
        val matchedIds = mutableSetOf<Int>()

        extractedItems.forEachIndexed { idx, rawItem ->
            val normalizedItem = rawItem.copy(
                timesOfDay = PrescriptionScannerService.normalizeTimesOfDay(rawItem.timesOfDay)
            )
            val match = findMatchingMedication(normalizedItem, currentMedications, matchedIds)
            if (match == null) {
                proposals.add(
                    PrescriptionProposal(
                        id = normalizedItem.id.ifBlank { "add_$idx" },
                        action = PrescriptionAction.ADD_NEW,
                        selected = true,
                        item = normalizedItem,
                        matchedMedication = null,
                        diffLines = listOf("Sera ajouté avec prises à ${normalizedItem.timesOfDay}")
                    )
                )
            } else {
                matchedIds.add(match.id)
                val diffs = computeDiffs(match, normalizedItem)
                val action = if (diffs.isEmpty()) PrescriptionAction.UNCHANGED else PrescriptionAction.UPDATE_EXISTING
                proposals.add(
                    PrescriptionProposal(
                        id = normalizedItem.id.ifBlank { "upd_${match.id}" },
                        action = action,
                        selected = action == PrescriptionAction.UPDATE_EXISTING,
                        item = normalizedItem,
                        matchedMedication = match,
                        diffLines = diffs,
                        addStockToExisting = false
                    )
                )
            }
        }

        // Médicaments actifs non présents sur l'ordonnance : toujours décochés par défaut (sécurité médicale)
        currentMedications
            .filter { !it.archived && it.id !in matchedIds }
            .forEach { med ->
                proposals.add(
                    PrescriptionProposal(
                        id = "archive_${med.id}",
                        action = PrescriptionAction.SUGGEST_ARCHIVE,
                        selected = false,
                        item = PrescriptionMedicationItem(
                            id = "archive_item_${med.id}",
                            name = med.name,
                            activeIngredient = med.activeIngredient,
                            dosage = med.dosage,
                            form = med.form,
                            administrationRoute = med.administrationRoute,
                            instructions = med.instructions,
                            timesOfDay = med.timesOfDay,
                            stockQuantity = med.stockQuantity,
                            cisCode = med.cisCode,
                            cip13Code = med.cip13Code,
                            colorHex = med.colorHex
                        ),
                        matchedMedication = med,
                        diffLines = listOf("Non mentionné sur cette ordonnance — cochez seulement si arrêté par votre médecin")
                    )
                )
            }

        return proposals
    }

    private fun findMatchingMedication(
        item: PrescriptionMedicationItem,
        medications: List<Medication>,
        alreadyMatchedIds: Set<Int>
    ): Medication? {
        val candidates = medications.filter { !it.archived && it.id !in alreadyMatchedIds }

        val cleanCis = item.cisCode.trim()
        if (cleanCis.isNotBlank()) {
            candidates.firstOrNull { it.cisCode.trim() == cleanCis }?.let { return it }
        }

        val cleanCip = item.cip13Code.trim()
        if (cleanCip.isNotBlank()) {
            candidates.firstOrNull { it.cip13Code.trim() == cleanCip }?.let { return it }
        }

        val normName = MedicationIdentifier.normalizeText(item.name)
        if (normName.isNotBlank()) {
            candidates.firstOrNull { med ->
                val medNorm = MedicationIdentifier.normalizeText(med.name)
                medNorm == normName ||
                    (medNorm.length >= 4 && normName.contains(medNorm)) ||
                    (normName.length >= 4 && medNorm.contains(normName))
            }?.let { return it }
        }

        val normDci = MedicationIdentifier.normalizeText(item.activeIngredient)
        if (normDci.length >= 4) {
            candidates.firstOrNull { med ->
                val medDci = MedicationIdentifier.normalizeText(med.activeIngredient)
                medDci.isNotBlank() && (medDci == normDci || medDci.contains(normDci) || normDci.contains(medDci))
            }?.let { return it }
        }

        return null
    }

    internal fun computeDiffs(existing: Medication, incoming: PrescriptionMedicationItem): List<String> {
        val diffs = mutableListOf<String>()

        if (incoming.dosage.isNotBlank() && !equalsNormalized(existing.dosage, incoming.dosage)) {
            diffs.add("Dosage : ${existing.dosage.ifBlank { "non renseigné" }} → ${incoming.dosage}")
        }

        val existingTimes = PrescriptionScannerService.normalizeTimesOfDay(existing.timesOfDay)
        val incomingTimes = PrescriptionScannerService.normalizeTimesOfDay(incoming.timesOfDay)
        if (existingTimes != incomingTimes) {
            diffs.add("Horaires : $existingTimes → $incomingTimes")
        }

        if (incoming.instructions.isNotBlank() && !equalsNormalized(existing.instructions, incoming.instructions)) {
            diffs.add("Consignes : mises à jour")
        }

        if (incoming.form.isNotBlank() && !equalsNormalized(existing.form, incoming.form)) {
            diffs.add("Forme : ${existing.form} → ${incoming.form}")
        }

        if (incoming.administrationRoute.isNotBlank() &&
            existing.administrationRoute.isNotBlank() &&
            !equalsNormalized(existing.administrationRoute, incoming.administrationRoute)
        ) {
            diffs.add("Voie : ${existing.administrationRoute} → ${incoming.administrationRoute}")
        }

        if (incoming.cisCode.isNotBlank() && existing.cisCode.isBlank()) {
            diffs.add("Code CIS ajouté : ${incoming.cisCode}")
        }

        if (incoming.cip13Code.isNotBlank() && existing.cip13Code.isBlank()) {
            diffs.add("Code CIP13 ajouté : ${incoming.cip13Code}")
        }

        return diffs
    }

    private fun equalsNormalized(a: String, b: String): Boolean =
        MedicationIdentifier.normalizeText(a) == MedicationIdentifier.normalizeText(b)
}
