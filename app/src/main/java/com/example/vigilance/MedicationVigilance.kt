package com.example.vigilance

import com.example.data.model.Medication

/** Public source mentions only. No clinical applicability or individual risk is inferred. */
data class MedicationVigilanceMatch(
    val medication: Medication,
    val edition: PrescrireEdition?,
    val entries: List<PrescrireEntry>,
    val publications: List<VigilancePublication>
) {
    val hasPrescrire get() = entries.isNotEmpty()
    val severeDocumented get() = entries.any { it.severity == "serious_documented" }
    val hasScope get() = entries.any { it.scope.isNotBlank() }
}

object MedicationVigilanceMatcher {
    fun match(medications: List<Medication>, edition: PrescrireEdition?, feed: VigilanceFeed?): Map<Int, MedicationVigilanceMatch> =
        medications.asSequence().filterNot { it.archived }.mapNotNull { med ->
            val entries = edition?.entries.orEmpty().filter { it.possibleMention(med.name) }
            val publications = feed?.publications.orEmpty().filter { article ->
                article.category != "INDEPENDENT_REVIEW" && article.source in setOf("ANSM", "EMA") &&
                    (VigilanceMatcher.possibleMention(med.name, article) ||
                        entries.any { entry -> (listOf(entry.name) + entry.brands).any { VigilanceMatcher.possibleMention(it, article) } })
            }.distinctBy { it.id }
            if (entries.isEmpty() && publications.isEmpty()) null
            else med.id to MedicationVigilanceMatch(med, edition, entries, publications)
        }.toMap()

    /** Compare public rows, not a stored list of the user's treatment matches. */
    fun changedEntries(before: PrescrireEdition, after: PrescrireEdition): List<PrescrireEntry> {
        if (before.year == after.year && before.revision == after.revision) return emptyList()
        val previous = before.entries.associateBy { PrescrireCatalog.normalized(it.name) }
        return after.entries.filter { item ->
            val old = previous[PrescrireCatalog.normalized(item.name)]
            old == null || old.scope != item.scope || old.severity != item.severity || old.reason != item.reason || old.brands.toSet() != item.brands.toSet()
        }
    }
}
