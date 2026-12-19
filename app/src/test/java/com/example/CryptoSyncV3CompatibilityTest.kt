package com.example

import com.example.data.model.Medication
import com.example.data.model.MedicationLog
import com.example.data.sync.CryptoSyncEngine
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CryptoSyncV3CompatibilityTest {

    @Test
    fun `v3 engine decrypts legacy v2 payloads without vigilance fields`() {
        val passphrase = "LegacyUser#2025"
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val iterations = 10_000

        val spec = PBEKeySpec(passphrase.toCharArray(), salt, iterations, 256)
        val keyBytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
        }
        val legacyRoot = JSONObject().apply {
            put("version", 2)
            put("medications", JSONArray().put(JSONObject().apply {
                put("id", 7)
                put("name", "Spasfon")
                put("dosage", "80 mg")
                put("form", "Comprimé")
            }))
            put("logs", JSONArray())
        }
        val encB64 = android.util.Base64.encodeToString(
            cipher.doFinal(legacyRoot.toString().toByteArray()),
            android.util.Base64.NO_WRAP
        )
        val saltB64 = android.util.Base64.encodeToString(salt, android.util.Base64.NO_WRAP)
        val ivB64 = android.util.Base64.encodeToString(iv, android.util.Base64.NO_WRAP)
        val envelope = JSONObject().apply {
            put("version", 2)
            put("iterations", iterations)
            put("salt", saltB64)
            put("iv", ivB64)
            put("sha256Digest", CryptoSyncEngine.computeSha256("$saltB64:$ivB64:$encB64"))
            put("encryptedData", encB64)
        }.toString()

        val engine = CryptoSyncEngine(defaultIterations = iterations)
        val parsed = engine.parseEnvelope(envelope)
        val (meds, logs) = engine.decryptData(passphrase, parsed)

        assertEquals(2, parsed.version)
        assertEquals(1, meds.size)
        assertEquals("Spasfon", meds[0].name)
        assertEquals("Moi", meds[0].familyProfileName)
        assertEquals("UNLINKED", meds[0].matchConfidence)
        assertEquals(0, logs.size)
    }

    @Test
    fun `v3 engine preserves cis cip13 batch route and family profile`() {
        val engine = CryptoSyncEngine(defaultIterations = 10_000)
        val med = Medication(
            id = 9,
            name = "Doliprane",
            dosage = "1000 mg",
            form = "Comprimé",
            cisCode = "60234100",
            cip13Code = "3400935955838",
            activeIngredient = "Paracétamol",
            administrationRoute = "Orale",
            batchNumber = "LOT2026X",
            expiryDate = "2028-04",
            familyProfileName = "Enfant",
            matchConfidence = "CONFIRMED_CIP13"
        )
        val payload = engine.encryptData("V3StrongPass#26", listOf(med), emptyList<MedicationLog>(), mapOf("globalWatchEnabled" to true))
        val (decodedMeds, _) = engine.decryptData("V3StrongPass#26", engine.parseEnvelope(engine.serializeEnvelope(payload)))

        assertEquals(3, payload.version)
        assertEquals("60234100", decodedMeds[0].cisCode)
        assertEquals("3400935955838", decodedMeds[0].cip13Code)
        assertEquals("LOT2026X", decodedMeds[0].batchNumber)
        assertEquals("Enfant", decodedMeds[0].familyProfileName)
        assertEquals("CONFIRMED_CIP13", decodedMeds[0].matchConfidence)
    }
}
