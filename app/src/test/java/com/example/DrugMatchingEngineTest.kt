package com.example

import com.example.data.model.Medication
import com.example.vigilance.matching.DrugMatchingEngine
import com.example.vigilance.model.AlertCategory
import com.example.vigilance.model.AlertPriority
import com.example.vigilance.model.MatchLevel
import com.example.vigilance.model.VigilanceAlertEntity
import com.example.vigilance.model.toPipeString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DrugMatchingEngineTest {

    private fun baseAlert(
        alertId: String = "a1",
        category: AlertCategory = AlertCategory.SAFETY_WARNING,
        cis: List<String> = emptyList(),
        cip13: List<String> = emptyList(),
        ingredients: List<String> = emptyList(),
        substanceIds: List<String> = emptyList(),
        routes: List<String> = emptyList(),
        strengths: List<String> = emptyList(),
        batches: List<String> = emptyList(),
        isActive: Boolean = true,
        isDismissed: Boolean = false
    ) = VigilanceAlertEntity(
        alertId = alertId,
        sourceId = "ansm_fr",
        sourceName = "ANSM",
        sourceType = "ANSM",
        sourceUrl = "https://ansm.sante.fr",
        sourceDocumentId = alertId,
        sourcePublicationDate = 1_770_000_000_000L,
        sourceUpdateDate = 1_770_000_000_000L,
        fetchedAt = 1_770_000_000_000L,
        title = "Alerte test",
        originalTitle = "Alerte test",
        summary = "Résumé",
        category = category.name,
        priority = AlertPriority.CRITICAL.name,
        regulatoryStatus = "OFFICIAL_DECISION",
        activeIngredientsPipe = ingredients.toPipeString(),
        substanceIdsPipe = substanceIds.toPipeString(),
        cisCodesPipe = cis.toPipeString(),
        cip13CodesPipe = cip13.toPipeString(),
        administrationRoutesPipe = routes.toPipeString(),
        strengthsPipe = strengths.toPipeString(),
        affectedBatchNumbersPipe = batches.toPipeString(),
        contentHash = "hash_$alertId",
        isActive = isActive,
        isDismissed = isDismissed
    )

    @Test
    fun `matches exact CIP13 and CIS with CONFIRMED_MATCH`() {
        val med = Medication(id = 1, name = "Doliprane", dosage = "1000 mg", form = "Comprimé", cisCode = "60234100", cip13Code = "3400935955838")
        val cipAlert = baseAlert(cip13 = listOf("3400935955838"))
        val cisAlert = baseAlert(cis = listOf("60234100"))

        val evalCip = DrugMatchingEngine.evaluateMatch(med, cipAlert)
        assertEquals(MatchLevel.CONFIRMED_MATCH, evalCip.level)
        assertEquals("CIP13", evalCip.criteria)

        val evalCis = DrugMatchingEngine.evaluateMatch(med, cisAlert)
        assertEquals(MatchLevel.CONFIRMED_MATCH, evalCis.level)
        assertEquals("CIS", evalCis.criteria)
    }

    @Test
    fun `enforces strict administration route separation for oral vs topical diclofenac`() {
        val oralAlert = baseAlert(
            category = AlertCategory.DRUG_AVOID,
            ingredients = listOf("Diclofénac"),
            substanceIds = listOf("sub_diclofenac"),
            routes = listOf("Orale", "Rectale")
        )
        val topicalGel = Medication(
            id = 2,
            name = "Voltarène Emulgel",
            dosage = "1 %",
            form = "Gel",
            activeIngredient = "Diclofénac",
            substanceId = "sub_diclofenac",
            administrationRoute = "Cutanée"
        )
        val oralTablet = Medication(
            id = 3,
            name = "Diclofénac Mylan",
            dosage = "50 mg",
            form = "Comprimé",
            activeIngredient = "Diclofénac",
            substanceId = "sub_diclofenac",
            administrationRoute = "Orale"
        )

        val gelEval = DrugMatchingEngine.evaluateMatch(topicalGel, oralAlert)
        assertEquals(MatchLevel.NO_MATCH, gelEval.level)
        assertEquals("ROUTE_MISMATCH", gelEval.criteria)

        val oralEval = DrugMatchingEngine.evaluateMatch(oralTablet, oralAlert)
        assertEquals(MatchLevel.CONFIRMED_MATCH, oralEval.level)
    }

    @Test
    fun `handles batch specific recall with POSSIBLE_MATCH when batch missing and CONFIRMED or NO_MATCH when present`() {
        val recall = baseAlert(
            category = AlertCategory.OFFICIAL_RECALL,
            cis = listOf("64728192"),
            batches = listOf("LOT2026A", "LOT2026B")
        )

        val noBatchMed = Medication(id = 10, name = "Amoxicilline", dosage = "500 mg", form = "Gélule", cisCode = "64728192", batchNumber = "")
        val evalMissing = DrugMatchingEngine.evaluateMatch(noBatchMed, recall)
        assertEquals(MatchLevel.POSSIBLE_MATCH, evalMissing.level)
        assertTrue(evalMissing.requiresBatchVerification)

        val hitBatchMed = noBatchMed.copy(batchNumber = "lot2026b")
        val evalHit = DrugMatchingEngine.evaluateMatch(hitBatchMed, recall)
        assertEquals(MatchLevel.CONFIRMED_MATCH, evalHit.level)
        assertFalse(evalHit.requiresBatchVerification)

        val safeBatchMed = noBatchMed.copy(batchNumber = "LOT9999Z")
        val evalSafe = DrugMatchingEngine.evaluateMatch(safeBatchMed, recall)
        assertEquals(MatchLevel.NO_MATCH, evalSafe.level)
        assertEquals("BATCH_EXCLUDED", evalSafe.criteria)
    }

    @Test
    fun `ignores archived medications inactive alerts and dismissed alerts in matchAll`() {
        val activeMed = Medication(id = 1, name = "Doliprane", dosage = "1000 mg", form = "Comprimé", cisCode = "60234100", archived = false)
        val archivedMed = Medication(id = 2, name = "Doliprane", dosage = "1000 mg", form = "Comprimé", cisCode = "60234100", archived = true)
        val activeAlert = baseAlert(alertId = "active", cis = listOf("60234100"))
        val inactiveAlert = baseAlert(alertId = "inactive", cis = listOf("60234100"), isActive = false)
        val dismissedAlert = baseAlert(alertId = "dismissed", cis = listOf("60234100"), isDismissed = true)

        val matches = DrugMatchingEngine.matchAll(
            medications = listOf(activeMed, archivedMed),
            alerts = listOf(activeAlert, inactiveAlert, dismissedAlert)
        )
        assertEquals(1, matches.size)
        assertEquals("1_active", matches.first().matchKey)
    }
}
