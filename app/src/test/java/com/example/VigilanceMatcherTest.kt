package com.example

import com.example.vigilance.*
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
}
