package com.example.data.api

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.roundToInt

private const val PRESCRIPTION_TAG = "PrescriptionScanner"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

data class PrescriptionMedicationItem(
    val id: String,
    val name: String,
    val activeIngredient: String = "",
    val dosage: String = "",
    val form: String = "Comprimé",
    val administrationRoute: String = "",
    val instructions: String = "",
    val timesOfDay: String = "08:00",
    val durationDays: Int = 0,
    val stockQuantity: Int = 30,
    val cisCode: String = "",
    val cip13Code: String = "",
    val colorHex: String = "#0F62FE",
    val renewalNote: String = ""
)

data class PrescriptionScanResult(
    val prescriberName: String = "",
    val prescriptionDate: String = "",
    val summary: String = "",
    val items: List<PrescriptionMedicationItem> = emptyList(),
    val isAiVerified: Boolean = false,
    val isDemoMode: Boolean = false,
    val modelUsedLabel: String = "",
    val errorMessage: String? = null
)

object PrescriptionScannerService {

    private val medicationItemSchema = Schema.obj(
        properties = mapOf(
            "name" to Schema.string(description = "Nom commercial ou DCI exact du médicament prescrit"),
            "activeIngredient" to Schema.string(description = "DCI ou principe actif en français si identifiable"),
            "dosage" to Schema.string(description = "Dosage prescrit (ex: 1000 mg, 500 mg, 75 mg)"),
            "form" to Schema.string(description = "Forme galénique (ex: Comprimé, Gélule, Sachet, Sirop)"),
            "administrationRoute" to Schema.string(description = "Voie d'administration si visible (ex: Orale, Cutanée, Inhalée)"),
            "instructions" to Schema.string(description = "Posologie complète en français telle qu'écrite sur l'ordonnance"),
            "timesOfDay" to Schema.string(description = "Horaires estimés au format HH:MM séparés par des virgules (ex: matin=08:00, midi=12:00, soir=20:00)"),
            "durationDays" to Schema.integer(description = "Durée totale du traitement en jours (ex: 7, 30, 90). 0 si non précisé"),
            "stockQuantity" to Schema.integer(description = "Nombre total estimé d'unités/doses à prévoir pour la durée (ex: 21, 30). 30 si non précisé"),
            "cisCode" to Schema.string(description = "Code CIS à 8 chiffres uniquement si explicitement imprimé, sinon chaîne vide"),
            "cip13Code" to Schema.string(description = "Code CIP13 à 13 chiffres uniquement si explicitement imprimé, sinon chaîne vide"),
            "colorHex" to Schema.string(description = "Couleur hex parmi #0F62FE, #10B981, #EF4444, #F59E0B, #8B5CF6"),
            "renewalNote" to Schema.string(description = "Mention de renouvellement, QSP ou précision particulière si visible")
        ),
        optionalProperties = listOf(
            "activeIngredient",
            "administrationRoute",
            "durationDays",
            "stockQuantity",
            "cisCode",
            "cip13Code",
            "colorHex",
            "renewalNote"
        )
    )

    private val prescriptionSchema = Schema.obj(
        properties = mapOf(
            "prescriberName" to Schema.string(description = "Nom du médecin prescripteur si lisible, sinon chaîne vide"),
            "prescriptionDate" to Schema.string(description = "Date de l'ordonnance (ex: 19/12/2026) si lisible, sinon chaîne vide"),
            "summary" to Schema.string(description = "Résumé bref de l'ordonnance (ex: 3 médicaments prescrits dont 1 antibiotique)"),
            "medications" to Schema.array(
                items = medicationItemSchema,
                description = "Liste complète de toutes les lignes de médicaments lisibles sur l'ordonnance"
            )
        ),
        optionalProperties = listOf("prescriberName", "prescriptionDate")
    )

    private fun buildGenerationConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = prescriptionSchema
        temperature = 0.1f
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun createModel(modelId: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelId,
            generationConfig = buildGenerationConfig(level),
            systemInstruction = content {
                text(
                    """
                    Tu es un pharmacien clinicien expert en France.
                    Analyse la photo d'une ordonnance médicale française (imprimée ou manuscrite).
                    Extrais chaque ligne de médicament lisible avec sa posologie exacte, ses horaires probables (matin=08:00, midi=12:00, après-midi=16:00, soir=20:00, coucher=22:00), la durée en jours et la quantité estimée.
                    N'invente JAMAIS un médicament, un dosage, un code CIS ou CIP13 qui n'est pas lisible sur l'image.
                    Si un texte manuscrit est ambigu, indique-le dans instructions ou renewalNote avec « (à vérifier) ».
                    Réponds uniquement en français selon le schéma JSON strict.
                    """.trimIndent()
                )
            }
        )

    private val primaryModel: GenerativeModel by lazy {
        createModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackModel: GenerativeModel by lazy {
        createModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private fun Bitmap.scaleForPrescription(maxDim: Float = 1280f): Bitmap {
        val largest = max(width, height).coerceAtLeast(1)
        if (largest <= maxDim) return this
        val scale = maxDim / largest
        val targetW = (width * scale).roundToInt().coerceAtLeast(1)
        val targetH = (height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(this, targetW, targetH, true)
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) {
                return false
            }
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun runWithFailover(
        inputPrompt: com.google.firebase.ai.type.Content
    ): Pair<String, String> {
        try {
            val json = withTimeout(PRIMARY_TIMEOUT_MS) {
                streamToJson(primaryModel, inputPrompt)
            }
            return json to "Gemini 4 Hydrogen"
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(PRESCRIPTION_TAG, "Primary model timed out; falling back to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(PRESCRIPTION_TAG, "Primary model hit transient error; falling back", e)
        }

        val json = withTimeout(FALLBACK_TIMEOUT_MS) {
            streamToJson(fallbackModel, inputPrompt)
        }
        return json to "Gemini 3.5 Flash-Lite"
    }

    private suspend fun streamToJson(
        model: GenerativeModel,
        inputPrompt: com.google.firebase.ai.type.Content
    ): String {
        val buffer = StringBuilder()
        model.generateContentStream(inputPrompt).collect { chunk ->
            val part = chunk.text
            if (!part.isNullOrEmpty()) {
                buffer.append(part)
            }
        }
        return buffer.toString().trim()
    }

    suspend fun analyzePrescriptionImage(
        bitmap: Bitmap?,
        promptHint: String = "",
        allowDemoPreset: Boolean = false
    ): PrescriptionScanResult = withContext(Dispatchers.IO) {
        if (allowDemoPreset && bitmap == null) {
            return@withContext demoPrescriptionResult()
        }

        if (bitmap == null && promptHint.isBlank()) {
            return@withContext PrescriptionScanResult(
                errorMessage = "Prenez une photo nette de votre ordonnance ou importez-la depuis la galerie."
            )
        }

        val scaledBitmap = bitmap?.scaleForPrescription()
        val inputContent = content {
            text(
                if (scaledBitmap != null) {
                    "Extrais tous les médicaments, dosages, horaires de prise, durées et quantités de cette ordonnance en JSON. ${promptHint}".trim()
                } else {
                    "Analyse cette description d'ordonnance et extrais chaque médicament en JSON : $promptHint"
                }
            )
            if (scaledBitmap != null) {
                image(scaledBitmap)
            }
        }

        try {
            val (jsonString, modelLabel) = runWithFailover(inputContent)
            if (jsonString.isBlank()) {
                return@withContext PrescriptionScanResult(
                    errorMessage = "Le modèle IA n'a renvoyé aucun texte. Essayez avec une photo plus nette."
                )
            }
            parsePrescriptionJson(jsonString, modelLabel)
        } catch (e: TimeoutCancellationException) {
            Log.e(PRESCRIPTION_TAG, "Prescription scan timed out after fallback", e)
            PrescriptionScanResult(
                errorMessage = "Délai d'attente dépassé lors de l'analyse de l'ordonnance. Réessayez avec une bonne connexion."
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(PRESCRIPTION_TAG, "Prescription scan failed", e)
            PrescriptionScanResult(
                errorMessage = "Analyse impossible : ${e.localizedMessage ?: "erreur inconnue"}"
            )
        }
    }

    internal fun parsePrescriptionJson(
        jsonString: String,
        modelLabel: String = ""
    ): PrescriptionScanResult {
        val root = JSONObject(jsonString)
        val medsArray = root.optJSONArray("medications") ?: JSONArray()
        val palette = listOf("#0F62FE", "#10B981", "#F59E0B", "#8B5CF6", "#EF4444")
        val items = mutableListOf<PrescriptionMedicationItem>()

        for (i in 0 until medsArray.length()) {
            val obj = medsArray.optJSONObject(i) ?: continue
            val name = obj.optString("name", "").trim()
            if (name.isBlank()) continue
            val duration = obj.optInt("durationDays", 0).coerceAtLeast(0)
            val times = normalizeTimesOfDay(obj.optString("timesOfDay", "08:00"))
            val rawStock = obj.optInt("stockQuantity", 0)
            val computedStock = when {
                rawStock > 0 -> rawStock
                duration > 0 -> (duration * times.split(",").count { it.isNotBlank() }.coerceAtLeast(1)).coerceAtLeast(1)
                else -> 30
            }
            val color = obj.optString("colorHex", "").trim().takeIf { it.startsWith("#") && it.length == 7 }
                ?: palette[i % palette.size]

            items.add(
                PrescriptionMedicationItem(
                    id = "rx_item_${i}_${System.currentTimeMillis()}",
                    name = name,
                    activeIngredient = obj.optString("activeIngredient", "").trim(),
                    dosage = obj.optString("dosage", "").trim(),
                    form = obj.optString("form", "Comprimé").trim().ifBlank { "Comprimé" },
                    administrationRoute = obj.optString("administrationRoute", "").trim(),
                    instructions = obj.optString("instructions", "").trim(),
                    timesOfDay = times,
                    durationDays = duration,
                    stockQuantity = computedStock,
                    cisCode = obj.optString("cisCode", "").trim(),
                    cip13Code = obj.optString("cip13Code", "").trim(),
                    colorHex = color,
                    renewalNote = obj.optString("renewalNote", "").trim()
                )
            )
        }

        if (items.isEmpty()) {
            return PrescriptionScanResult(
                prescriberName = root.optString("prescriberName", "").trim(),
                prescriptionDate = root.optString("prescriptionDate", "").trim(),
                summary = root.optString("summary", "").trim(),
                errorMessage = "Aucun médicament lisible détecté sur cette ordonnance. Reprenez la photo bien à plat."
            )
        }

        return PrescriptionScanResult(
            prescriberName = root.optString("prescriberName", "").trim(),
            prescriptionDate = root.optString("prescriptionDate", "").trim(),
            summary = root.optString("summary", "${items.size} médicament(s) détecté(s) sur l'ordonnance").trim(),
            items = items,
            isAiVerified = true,
            isDemoMode = false,
            modelUsedLabel = modelLabel
        )
    }

    internal fun normalizeTimesOfDay(raw: String): String {
        val cleaned = raw
            .split(",", ";", "/")
            .map { it.trim() }
            .mapNotNull { token ->
                val lower = token.lowercase()
                when {
                    lower.matches(Regex("^\\d{1,2}:\\d{2}$")) -> {
                        val (h, m) = lower.split(":")
                        val hour = h.toIntOrNull()?.coerceIn(0, 23) ?: return@mapNotNull null
                        val min = m.toIntOrNull()?.coerceIn(0, 59) ?: return@mapNotNull null
                        "%02d:%02d".format(hour, min)
                    }
                    "matin" in lower -> "08:00"
                    "apres" in lower || "après" in lower || "16h" in lower -> "16:00"
                    "midi" in lower -> "12:00"
                    "soir" in lower -> "20:00"
                    "coucher" in lower -> "22:00"
                    else -> null
                }
            }
            .distinct()
            .sorted()
        return if (cleaned.isEmpty()) "08:00" else cleaned.joinToString(",")
    }

    fun demoPrescriptionResult(): PrescriptionScanResult = PrescriptionScanResult(
        prescriberName = "Dr Martin Dupont (Exemple démo)",
        prescriptionDate = "19/12/2026",
        summary = "Ordonnance de démonstration — 3 lignes (mise à jour posologie, ajout, renouvellement)",
        items = listOf(
            PrescriptionMedicationItem(
                id = "demo_doliprane",
                name = "Doliprane",
                activeIngredient = "Paracétamol",
                dosage = "1000 mg",
                form = "Comprimé",
                administrationRoute = "Orale",
                instructions = "1 comprimé matin, midi et soir en cas de douleur (max 3 g/jour)",
                timesOfDay = "08:00,12:00,20:00",
                durationDays = 7,
                stockQuantity = 16,
                cisCode = "60234100",
                cip13Code = "3400935955838",
                colorHex = "#0F62FE",
                renewalNote = "QSP 7 jours"
            ),
            PrescriptionMedicationItem(
                id = "demo_amoxicilline",
                name = "Amoxicilline",
                activeIngredient = "Amoxicilline",
                dosage = "500 mg",
                form = "Gélule",
                administrationRoute = "Orale",
                instructions = "1 gélule au début des repas pendant 6 jours",
                timesOfDay = "08:00,13:00,20:00",
                durationDays = 6,
                stockQuantity = 18,
                cisCode = "64728192",
                cip13Code = "3400934011221",
                colorHex = "#10B981",
                renewalNote = "Non renouvelable"
            ),
            PrescriptionMedicationItem(
                id = "demo_spasfon",
                name = "Spasfon",
                activeIngredient = "Phloroglucinol",
                dosage = "80 mg",
                form = "Comprimé",
                administrationRoute = "Orale",
                instructions = "2 comprimés en cas de spasmes douloureux",
                timesOfDay = "08:00,20:00",
                durationDays = 10,
                stockQuantity = 30,
                cisCode = "68230150",
                cip13Code = "3400930986080",
                colorHex = "#F59E0B",
                renewalNote = "Si besoin"
            )
        ),
        isAiVerified = false,
        isDemoMode = true,
        modelUsedLabel = "Démonstration locale"
    )
}
