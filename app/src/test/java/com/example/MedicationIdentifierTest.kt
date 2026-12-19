package com.example

import com.example.data.model.Medication
import com.example.vigilance.data.BundledVigilanceData
import com.example.vigilance.matching.MedicationIdentifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MedicationIdentifierTest {

    @Test
    fun `parses parenthesized GS1 DataMatrix with GTIN14 CIP13 expiry and batch`() {
        val parsed = MedicationIdentifier.parsePharmaceuticalBarcode(
            "(01)03400935955838(17)271231(10)LOT2026A(21)9988"
        )
        assertTrue(parsed.isValid)
        assertEquals("03400935955838", parsed.gtin14)
        assertEquals("3400935955838", parsed.cip13)
        assertEquals("2027-12-31", parsed.expiryDateIso)
        assertEquals("LOT2026A", parsed.batchNumber)
        assertEquals("9988", parsed.serialNumber)
    }

    @Test
    fun `parses FNC1 GS1 DataMatrix raw string`() {
        val raw = "]d201034009340112211728060010AB1234\u001D21SERIAL99"
        val parsed = MedicationIdentifier.parsePharmaceuticalBarcode(raw)
        assertTrue(parsed.isValid)
        assertEquals("3400934011221", parsed.cip13)
        assertEquals("2028-06", parsed.expiryDateIso)
        assertEquals("AB1234", parsed.batchNumber)
        assertEquals("SERIAL99", parsed.serialNumber)
    }

    @Test
    fun `validates GTIN13 checksum and raw CIP13 or CIS codes`() {
        val validCip = MedicationIdentifier.parsePharmaceuticalBarcode("3400935955838")
        assertTrue(validCip.isValid)
        assertEquals("3400935955838", validCip.cip13)

        val cis = MedicationIdentifier.parsePharmaceuticalBarcode("60234100")
        assertTrue(cis.isValid)
        assertEquals("60234100", cis.cisCandidate)

        val badChecksum = MedicationIdentifier.parsePharmaceuticalBarcode("3400935955839")
        assertFalse(badChecksum.isValid)
    }

    @Test
    fun `resolves legacy medication unambiguously by dosage or marks ambiguous when multiple forms match`() {
        val refs = BundledVigilanceData.bdpmStarterReferences

        val doliprane1g = Medication(name = "Doliprane", dosage = "1 g", form = "Comprimé")
        val resolvedDoliprane = MedicationIdentifier.resolveMedication(doliprane1g, refs)
        assertEquals("HIGH_DCI_NAME", resolvedDoliprane.confidence)
        assertNotNull(resolvedDoliprane.matchedReference)
        assertEquals("60234100", resolvedDoliprane.resolvedMedication.cisCode)
        assertEquals("3400935955838", resolvedDoliprane.resolvedMedication.cip13Code)

        val diclofenacNoDosage = Medication(name = "Diclofénac", dosage = "", form = "")
        val resolvedAmbiguous = MedicationIdentifier.resolveMedication(diclofenacNoDosage, refs)
        assertEquals("AMBIGUOUS_NEEDS_USER", resolvedAmbiguous.confidence)
        assertNull(resolvedAmbiguous.matchedReference)
        assertEquals(2, resolvedAmbiguous.candidateReferences.size)
    }
}
