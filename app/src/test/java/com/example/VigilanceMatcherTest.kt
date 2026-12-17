package com.example

import com.example.vigilance.VigilanceMatcher
import com.example.vigilance.VigilancePublication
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
}
