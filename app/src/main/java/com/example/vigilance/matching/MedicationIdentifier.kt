package com.example.vigilance.matching

import com.example.data.model.Medication
import com.example.vigilance.model.DrugReferenceEntity
import java.text.Normalizer

data class ParsedGs1Code(
    val rawValue: String,
    val gtin14: String = "",
    val cip13: String = "",
    val cisCandidate: String = "",
    val batchNumber: String = "",
    val expiryDateIso: String = "",
    val serialNumber: String = "",
    val isValid: Boolean = false
)

data class MedicationResolutionResult(
    val resolvedMedication: Medication,
    val matchedReference: DrugReferenceEntity?,
    val candidateReferences: List<DrugReferenceEntity>,
    val confidence: String, // CONFIRMED_CIP13, CONFIRMED_CIS, HIGH_DCI_NAME, AMBIGUOUS_NEEDS_USER, UNLINKED
    val parsedGs1: ParsedGs1Code? = null
)

object MedicationIdentifier {

    private val DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val NON_ALNUM_REGEX = Regex("[^a-z0-9\\s]")

    fun normalizeText(input: String): String {
        val decomposed = Normalizer.normalize(input.trim().lowercase(), Normalizer.Form.NFD)
        return DIACRITICS_REGEX.replace(decomposed, "")
            .replace(NON_ALNUM_REGEX, " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun normalizeDosage(dosage: String): String {
        val cleaned = normalizeText(dosage)
            .replace("gramme", "g")
            .replace("grammes", "g")
            .replace(" ", "")
        return when {
            cleaned == "1g" || cleaned == "1000mg" -> "1000mg"
            cleaned == "0.5g" || cleaned == "500mg" -> "500mg"
            else -> cleaned
        }
    }

    fun normalizeRoute(route: String, form: String = ""): String {
        val combined = normalizeText("$route $form")
        val tokens = combined.split(" ").filter { it.isNotEmpty() }.toSet()
        return when {
            "ophtalmique" in tokens || "collyre" in tokens || combined.contains("ophtalm") -> "OPHTALMIQUE"
            "auriculaire" in tokens || combined.contains("auric") -> "AURICULAIRE"
            "nasale" in tokens || "nasal" in tokens -> "NASALE"
            "inhalee" in tokens || "inhalation" in tokens || "aerosol" in tokens -> "INHALEE"
            "rectale" in tokens || "rectal" in tokens || "suppositoire" in tokens -> "RECTALE"
            "vaginale" in tokens || "vaginal" in tokens || "ovule" in tokens -> "VAGINALE"
            "injectable" in tokens || "injection" in tokens || "iv" in tokens ||
                "im" in tokens || "sc" in tokens || combined.contains("inject") ||
                combined.contains("sous cut") -> "INJECTABLE"
            "orale" in tokens || "oral" in tokens || "comprime" in tokens ||
                "comprimes" in tokens || "gelule" in tokens || "gelules" in tokens ||
                "sachet" in tokens || "sirop" in tokens || "buvable" in tokens ||
                "capsule" in tokens -> "ORALE"
            "cutanee" in tokens || "cutane" in tokens || "gel" in tokens ||
                "pommade" in tokens || "creme" in tokens || "topique" in tokens ||
                "patch" in tokens || combined.contains("cutan") -> "CUTANEE"
            else -> if (route.isBlank()) "" else normalizeText(route).uppercase()
        }
    }

    /**
     * Analyse les codes DataMatrix GS1 pharmaceutiques français/européens et codes EAN-13/CIP13.
     * Exemples supportés :
     * - "(01)03400935955838(17)271231(10)LOT2026A(21)9988"
     * - "01034009359558381727123110LOT2026A\u001D219988"
     * - "3400935955838" (CIP13 brut)
     */
    fun parsePharmaceuticalBarcode(rawInput: String): ParsedGs1Code {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return ParsedGs1Code(rawValue = rawInput, isValid = false)

        // Cas simple : CIP13 ou EAN13 ou GTIN14 numérique direct
        val digitsOnly = trimmed.replace(Regex("[^0-9]"), "")
        if (trimmed == digitsOnly && (digitsOnly.length == 13 || digitsOnly.length == 14 || digitsOnly.length == 7 || digitsOnly.length == 8)) {
            return when (digitsOnly.length) {
                13 -> ParsedGs1Code(rawValue = trimmed, cip13 = digitsOnly, isValid = isValidGtin13(digitsOnly))
                14 -> {
                    val extractedCip13 = if (digitsOnly.startsWith("0")) digitsOnly.substring(1) else digitsOnly.takeLast(13)
                    ParsedGs1Code(rawValue = trimmed, gtin14 = digitsOnly, cip13 = extractedCip13, isValid = true)
                }
                8 -> ParsedGs1Code(rawValue = trimmed, cisCandidate = digitsOnly, isValid = true)
                7 -> ParsedGs1Code(rawValue = trimmed, cip13 = digitsOnly, isValid = true)
                else -> ParsedGs1Code(rawValue = trimmed, isValid = false)
            }
        }

        // Format parenthèses lisibles : (01)...(17)...(10)...(21)...
        if (trimmed.contains("(01)") || trimmed.contains("(10)") || trimmed.contains("(17)")) {
            val gtin = Regex("\\(01\\)(\\d{14})").find(trimmed)?.groupValues?.getOrNull(1).orEmpty()
            val expRaw = Regex("\\(17\\)(\\d{6})").find(trimmed)?.groupValues?.getOrNull(1).orEmpty()
            val lot = Regex("\\(10\\)([^(\\u001D]+)").find(trimmed)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            val serial = Regex("\\(21\\)([^(\\u001D]+)").find(trimmed)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            val cip13 = if (gtin.length == 14 && gtin.startsWith("0")) gtin.substring(1) else gtin
            return ParsedGs1Code(
                rawValue = trimmed,
                gtin14 = gtin,
                cip13 = cip13,
                batchNumber = lot,
                expiryDateIso = formatGs1Expiry(expRaw),
                serialNumber = serial,
                isValid = gtin.isNotEmpty() || lot.isNotEmpty()
            )
        }

        // Format GS1 brut avec ou sans séparateur FNC1 (\u001D)
        var cursor = 0
        var gtin14 = ""
        var expRaw = ""
        var batch = ""
        var serial = ""
        val clean = trimmed.removePrefix("]d2").removePrefix("]C1")

        while (cursor < clean.length) {
            if (clean[cursor] == '\u001D') {
                cursor++
                continue
            }
            when {
                clean.startsWith("01", cursor) && cursor + 16 <= clean.length -> {
                    gtin14 = clean.substring(cursor + 2, cursor + 16)
                    cursor += 16
                }
                clean.startsWith("17", cursor) && cursor + 8 <= clean.length -> {
                    expRaw = clean.substring(cursor + 2, cursor + 8)
                    cursor += 8
                }
                clean.startsWith("10", cursor) -> {
                    cursor += 2
                    val nextGs = clean.indexOf('\u001D', cursor)
                    val end = if (nextGs >= 0) nextGs else clean.length
                    batch = clean.substring(cursor, end).trim()
                    cursor = end + 1
                }
                clean.startsWith("21", cursor) -> {
                    cursor += 2
                    val nextGs = clean.indexOf('\u001D', cursor)
                    val end = if (nextGs >= 0) nextGs else clean.length
                    serial = clean.substring(cursor, end).trim()
                    cursor = end + 1
                }
                else -> break
            }
        }

        val cip13 = if (gtin14.length == 14 && gtin14.startsWith("0")) gtin14.substring(1) else gtin14
        return ParsedGs1Code(
            rawValue = trimmed,
            gtin14 = gtin14,
            cip13 = cip13,
            batchNumber = batch,
            expiryDateIso = formatGs1Expiry(expRaw),
            serialNumber = serial,
            isValid = cip13.isNotEmpty() || batch.isNotEmpty()
        )
    }

    fun formatGs1Expiry(yymmdd: String): String {
        if (yymmdd.length != 6 || yymmdd.any { !it.isDigit() }) return ""
        val yy = yymmdd.substring(0, 2)
        val mm = yymmdd.substring(2, 4)
        val dd = yymmdd.substring(4, 6)
        return if (dd == "00") "20$yy-$mm" else "20$yy-$mm-$dd"
    }

    fun isValidGtin13(code: String): Boolean {
        if (code.length != 13 || code.any { !it.isDigit() }) return false
        var sum = 0
        for (i in 0 until 12) {
            val digit = code[i] - '0'
            sum += if (i % 2 == 0) digit else digit * 3
        }
        val check = (10 - (sum % 10)) % 10
        return check == (code[12] - '0')
    }

    /**
     * Associe un médicament saisi ou existant au référentiel BDPM local.
     * En cas de correspondance multiple ambiguë, retourne la liste des candidats pour confirmation utilisateur.
     */
    fun resolveMedication(
        medication: Medication,
        references: List<DrugReferenceEntity>,
        scannedBarcodeRaw: String = ""
    ): MedicationResolutionResult {
        val parsedGs1 = scannedBarcodeRaw.takeIf { it.isNotBlank() }?.let { parsePharmaceuticalBarcode(it) }
        val effectiveCip13 = medication.cip13Code.ifBlank { parsedGs1?.cip13.orEmpty() }
        val effectiveCis = medication.cisCode.ifBlank { parsedGs1?.cisCandidate.orEmpty() }
        val effectiveBatch = medication.batchNumber.ifBlank { parsedGs1?.batchNumber.orEmpty() }
        val effectiveExpiry = medication.expiryDate.ifBlank { parsedGs1?.expiryDateIso.orEmpty() }

        if (effectiveCip13.isNotBlank()) {
            val byCip = references.firstOrNull {
                it.cip13Code == effectiveCip13 || it.cip7Code == effectiveCip13
            }
            if (byCip != null) {
                return MedicationResolutionResult(
                    resolvedMedication = applyReference(medication, byCip, effectiveBatch, effectiveExpiry, "CONFIRMED_CIP13"),
                    matchedReference = byCip,
                    candidateReferences = listOf(byCip),
                    confidence = "CONFIRMED_CIP13",
                    parsedGs1 = parsedGs1
                )
            }
        }

        if (effectiveCis.isNotBlank()) {
            val byCis = references.firstOrNull { it.cisCode == effectiveCis }
            if (byCis != null) {
                return MedicationResolutionResult(
                    resolvedMedication = applyReference(medication, byCis, effectiveBatch, effectiveExpiry, "CONFIRMED_CIS"),
                    matchedReference = byCis,
                    candidateReferences = listOf(byCis),
                    confidence = "CONFIRMED_CIS",
                    parsedGs1 = parsedGs1
                )
            }
        }

        val normName = normalizeText(medication.name)
        val normDci = normalizeText(medication.activeIngredient)
        val normDosage = normalizeDosage(medication.dosage)
        val normRoute = normalizeRoute(medication.administrationRoute, medication.form)

        val candidates = references.filter { ref ->
            val refName = normalizeText(ref.commercialName)
            val refDci = normalizeText(ref.activeIngredient)
            val nameMatch = normName.isNotBlank() && (
                refName.contains(normName) ||
                    normName.contains(refName.substringBefore(" ")) ||
                    refDci == normName ||
                    refDci.contains(normName)
                )
            val dciMatch = normDci.isNotBlank() && (refDci == normDci || refDci.contains(normDci))
            nameMatch || dciMatch
        }.sortedByDescending { ref ->
            var score = 0
            if (normDosage.isNotBlank() && normalizeDosage(ref.dosage) == normDosage) score += 3
            if (normRoute.isNotBlank() && normalizeRoute(ref.administrationRoute, ref.pharmaceuticalForm) == normRoute) score += 2
            if (normName.isNotBlank() && normalizeText(ref.commercialName).contains(normName)) score += 2
            score
        }

        return when {
            candidates.size == 1 -> {
                val ref = candidates.first()
                MedicationResolutionResult(
                    resolvedMedication = applyReference(medication, ref, effectiveBatch, effectiveExpiry, "HIGH_DCI_NAME"),
                    matchedReference = ref,
                    candidateReferences = candidates,
                    confidence = "HIGH_DCI_NAME",
                    parsedGs1 = parsedGs1
                )
            }
            candidates.size > 1 -> {
                val top = candidates.first()
                val second = candidates[1]
                val topDosageMatch = normDosage.isNotBlank() && normalizeDosage(top.dosage) == normDosage
                val secondDosageMatch = normDosage.isNotBlank() && normalizeDosage(second.dosage) == normDosage
                if (topDosageMatch && !secondDosageMatch) {
                    MedicationResolutionResult(
                        resolvedMedication = applyReference(medication, top, effectiveBatch, effectiveExpiry, "HIGH_DCI_NAME"),
                        matchedReference = top,
                        candidateReferences = candidates,
                        confidence = "HIGH_DCI_NAME",
                        parsedGs1 = parsedGs1
                    )
                } else {
                    MedicationResolutionResult(
                        resolvedMedication = medication.copy(
                            batchNumber = effectiveBatch,
                            expiryDate = effectiveExpiry,
                            matchConfidence = "AMBIGUOUS_NEEDS_USER"
                        ),
                        matchedReference = null,
                        candidateReferences = candidates,
                        confidence = "AMBIGUOUS_NEEDS_USER",
                        parsedGs1 = parsedGs1
                    )
                }
            }
            else -> MedicationResolutionResult(
                resolvedMedication = medication.copy(
                    cip13Code = effectiveCip13,
                    cisCode = effectiveCis,
                    batchNumber = effectiveBatch,
                    expiryDate = effectiveExpiry,
                    matchConfidence = "UNLINKED"
                ),
                matchedReference = null,
                candidateReferences = emptyList(),
                confidence = "UNLINKED",
                parsedGs1 = parsedGs1
            )
        }
    }

    private fun applyReference(
        med: Medication,
        ref: DrugReferenceEntity,
        batch: String,
        expiry: String,
        confidence: String
    ): Medication = med.copy(
        cisCode = med.cisCode.ifBlank { ref.cisCode },
        cip7Code = med.cip7Code.ifBlank { ref.cip7Code },
        cip13Code = med.cip13Code.ifBlank { ref.cip13Code },
        activeIngredient = med.activeIngredient.ifBlank { ref.activeIngredient },
        substanceId = med.substanceId.ifBlank { ref.substanceId },
        administrationRoute = med.administrationRoute.ifBlank { ref.administrationRoute },
        laboratory = med.laboratory.ifBlank { ref.laboratory },
        genericGroup = med.genericGroup.ifBlank { ref.genericGroup },
        batchNumber = batch,
        expiryDate = expiry,
        matchConfidence = confidence
    )
}
