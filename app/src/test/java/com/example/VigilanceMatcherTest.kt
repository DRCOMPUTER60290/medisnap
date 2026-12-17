package com.example

import com.example.vigilance.*
import com.example.data.model.Medication
import org.junit.Assert.*
import org.junit.Test

class VigilanceMatcherTest {
    private val item = VigilancePublication("test", "Publication sur Médicament-A oral", "https://www.ema.europa.eu/test", "EMA", null, "GENERAL_INFORMATION")
    @Test fun exactWordsOnly() {
        assertTrue(VigilanceMatcher.possibleMention("medicament a", item))
        assertFalse(VigilanceMatcher.possibleMention("med", item))
        assertFalse(VigilanceMatcher.possibleMention("medicament b", item))
        assertFalse(VigilanceMatcher.possibleMention("medicament a gel", item))
    }
    @Test fun reviewedNameCanIdentifyAMention() {
        assertTrue(VigilanceMatcher.possibleMention("Exemple", item.copy(medicationNames = listOf("Exemple"))))
    }
    @Test fun bdpmJoinsSyntheticRowsByCisAndSearchesExactCode() {
        val data = BdpmReference.parse("12345678\tExemple\tcomprimé\torale",
            "12345678\t1234567\tBoîte\tAutorisé\tCommercialisée\t01/01/2026\t3400012345678",
            "12345678\tcomprimé\t42\tSUBSTANCE TEST")
        assertEquals(1, data.size)
        assertEquals("SUBSTANCE TEST", data[0].substances.single())
        assertEquals("12345678", BdpmReference.find(data,"3400012345678").single().cis)
        assertTrue(BdpmReference.find(data,"3400012345679").isEmpty())
    }
    @Test fun prescrireSearchUsesAccentsAndBrandAliases() {
        val row = PrescrireEntry("Diclofénac", listOf("Voltarène"), "Douleur", listOf(8), true,
            "serious_documented", "Voie orale", "Complications cardiovasculaires")
        assertTrue(row.matches("diclofenac"))
        assertTrue(row.matches("voltarene"))
        assertTrue(row.possibleMention("Voltarène 50 mg"))
        assertFalse(row.possibleMention("Volt"))
    }
    @Test fun dashboardMatchesAllActiveTreatmentsAndKeepsScope() {
        val row = PrescrireEntry("Diclofénac", listOf("Voltarène"), "Douleur", listOf(8), true,
            "serious_documented", "Voie orale", "Complications cardiovasculaires")
        val edition = PrescrireEdition(2026, 2, "2025-12", PrescrireCatalog.pdfUrl(2026), listOf(row))
        val meds = listOf(
            Medication(id = 1, name = "Voltarène", dosage = "50 mg", form = "comprimé"),
            Medication(id = 2, name = "Diclofénac", dosage = "1 %", form = "gel"),
            Medication(id = 3, name = "Doliprane", dosage = "500 mg", form = "comprimé"),
            Medication(id = 4, name = "Voltarène", dosage = "50 mg", form = "comprimé", archived = true)
        )
        val result = MedicationVigilanceMatcher.match(meds, edition, null)
        assertEquals(setOf(1, 2), result.keys)
        assertTrue(result.getValue(1).hasPrescrire)
        assertTrue(result.getValue(2).hasScope)
        assertEquals("Voie orale", result.getValue(2).entries.single().scope)
        assertEquals(emptyList<PrescrireEntry>(), MedicationVigilanceMatcher.changedEntries(edition, edition))
        val changed = edition.copy(revision = 3, entries = listOf(row.copy(scope = "Voie orale uniquement")))
        assertEquals(1, MedicationVigilanceMatcher.changedEntries(edition, changed).size)
    }
}
