package com.example.vigilance

import java.text.Normalizer
import java.util.Locale

data class VigilancePublication(
    val id: String,
    val title: String,
    val url: String,
    val source: String,
    val publishedAt: Long?,
    val category: String,
    val medicationNames: List<String> = emptyList(),
    val scope: String = ""
)

data class VigilanceFeed(
    val checkedAt: Long,
    val sourceStatus: String,
    val publications: List<VigilancePublication>,
    val sources: Map<String, String> = emptyMap()
)

/** A textual hit is only a possible mention, never a confirmed medication alert. */
object VigilanceMatcher {
    private fun normalize(value: String): String =
        Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace(Regex("[^a-z0-9]+"), " ").trim()

    fun possibleMention(name: String, publication: VigilancePublication): Boolean {
        val normalized = normalize(name)
        if (normalized.length < 4) return false
        // Do not infer the formulation, substance, dose or batch from a brand.
        val title = " " + normalize(publication.title) + " "
        return title.contains(" $normalized ") ||
            publication.medicationNames.any { normalize(it) == normalized }
    }
}
