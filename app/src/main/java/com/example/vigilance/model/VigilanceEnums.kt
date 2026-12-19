package com.example.vigilance.model

enum class VigilanceSourceType(val displayLabel: String) {
    ANSM("ANSM"),
    PRESCRIRE("Revue Prescrire"),
    EMA("EMA"),
    BDPM("BDPM"),
    HAS("HAS"),
    PUBMED("PubMed"),
    VIDAL("VIDAL"),
    DATAGOUV("Data.gouv.fr");

    companion object {
        fun fromRaw(raw: String): VigilanceSourceType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ANSM
    }
}

enum class AlertCategory(val labelFr: String) {
    OFFICIAL_RECALL("Rappel officiel"),
    STOCK_SHORTAGE("Rupture de stock"),
    SUPPLY_TENSION("Tension d'approvisionnement"),
    DRUG_AVOID("Médicament à écarter"),
    SAFETY_WARNING("Alerte de sécurité"),
    DOSAGE_CHANGE("Modification de posologie"),
    CONTRAINDICATION_UPDATE("Nouvelle contre-indication"),
    PREGNANCY_WARNING("Grossesse / Allaitement"),
    PHARMACOVIGILANCE_SIGNAL("Signal pharmacovigilance"),
    SCIENTIFIC_PUBLICATION("Publication scientifique"),
    RECOMMENDATION_UPDATE("Mise à jour HAS"),
    WITHDRAWAL_SUSPENSION("Retrait / Suspension AMM"),
    GENERAL_INFORMATION("Information officielle");

    companion object {
        fun fromRaw(raw: String): AlertCategory =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: GENERAL_INFORMATION
    }
}

enum class AlertPriority(val labelFr: String, val sortOrder: Int) {
    CRITICAL("Alerte officielle prioritaire", 0),
    WARNING("Vigilance importante", 1),
    AVAILABILITY("Disponibilité", 2),
    INFORMATION("Information", 3),
    UNKNOWN("À vérifier", 4);

    companion object {
        fun fromRaw(raw: String): AlertPriority =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: UNKNOWN
    }
}

enum class VerificationStatus(val labelFr: String) {
    OFFICIAL_VERIFIED("Source officielle vérifiée"),
    GEMINI_EXTRACTED_PENDING_REVIEW("Analyse IA en attente de validation"),
    HUMAN_REVIEWED("Validée par un relecteur"),
    REJECTED("Rejetée");

    companion object {
        fun fromRaw(raw: String): VerificationStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: OFFICIAL_VERIFIED
    }
}

enum class SourceHealthStatus(val labelFr: String) {
    HEALTHY("Opérationnelle"),
    DEGRADED("Dégradée"),
    UNAVAILABLE("Indisponible"),
    PAUSED("En pause");

    companion object {
        fun fromRaw(raw: String): SourceHealthStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: HEALTHY
    }
}

enum class MatchLevel(val labelFr: String, val rank: Int) {
    CONFIRMED_MATCH("Correspondance confirmée", 3),
    POSSIBLE_MATCH("Correspondance possible — vérification requise", 2),
    INSUFFICIENT_DATA("Données insuffisantes", 1),
    NO_MATCH("Non concerné", 0);

    companion object {
        fun fromRaw(raw: String): MatchLevel =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NO_MATCH
    }
}
