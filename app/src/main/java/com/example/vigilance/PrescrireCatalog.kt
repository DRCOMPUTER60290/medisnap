package com.example.vigilance

import android.content.Context
import androidx.core.content.edit
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.text.Normalizer
import java.util.Locale
import java.util.Calendar
import java.util.concurrent.TimeUnit

data class PrescrireEntry(val name: String, val brands: List<String>, val group: String, val pages: List<Int>,
    val france: Boolean, val severity: String, val scope: String, val reason: String) {
    fun matches(query: String): Boolean {
        val key = PrescrireCatalog.normalized(query)
        return key.isEmpty() || (listOf(name, group, scope) + brands).any {
            PrescrireCatalog.normalized(it).contains(key)
        }
    }
    fun possibleMention(medicationName: String): Boolean {
        val key = PrescrireCatalog.normalized(medicationName)
        if (key.length < 4) return false
        return (listOf(name) + brands).any { alias ->
            val term = PrescrireCatalog.normalized(alias)
            term.length >= 4 && (" " + key + " ").contains(" " + term + " ")
        }
    }
}
data class PrescrireEdition(val year: Int, val revision: Int, val published: String, val sourceUrl: String,
    val entries: List<PrescrireEntry>) {
    val franceCount get() = entries.count { it.france }
}
data class PrescrireState(val edition: PrescrireEdition, val checkedAt: Long, val status: String, val candidateYear: Int)

/** A reviewed factual index. Downloading a new document is not a clinical classification. */
class PrescrireCatalog(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("prescrire_catalog", Context.MODE_PRIVATE)
    private fun bundled() = app.assets.open("prescrire-catalog.json").bufferedReader().use { decode(it.readText()) }
    fun current(): PrescrireState {
        val base = bundled()
        val cached = prefs.getString("catalog", null)?.let { runCatching { decode(it) }.getOrNull() }
        val edition = cached?.takeIf { it.year > base.year || (it.year == base.year && it.revision >= base.revision) } ?: base
        return PrescrireState(edition, prefs.getLong("checked", 0), prefs.getString("status", "not_checked") ?: "not_checked", prefs.getInt("candidate", 0))
    }
    fun refresh(): PrescrireState {
        val old = current().edition
        var active = old
        var status = "ok"
        try {
            val raw = client.newCall(Request.Builder().url(MANIFEST).build()).execute().use { response ->
                check(response.isSuccessful)
                val src = requireNotNull(response.body).source()
                require(!src.request(1_000_001L))
                src.readUtf8()
            }
            val remote = decode(raw)
            if (remote.year > old.year || (remote.year == old.year && remote.revision > old.revision)) {
                prefs.edit { putString("catalog", raw) }
                active = remote
            }
        } catch (_: Exception) { status = "error" }
        // Check whether the next annual public PDF exists; never assign an unreviewed safety status.
        var candidate = prefs.getInt("candidate", 0)
        val calendarYear = Calendar.getInstance().get(Calendar.YEAR)
        for (next in (active.year + 1)..minOf(calendarYear + 1, active.year + 2)) {
            try {
                client.newCall(Request.Builder().url(pdfUrl(next)).header("Range", "bytes=0-63").build()).execute().use { response ->
                    if ((response.code == 200 || response.code == 206) && response.body?.source()?.peek()?.readByteArray(5)?.toString(Charsets.US_ASCII) == "%PDF-") candidate = maxOf(candidate, next)
                }
            } catch (_: Exception) { if (status == "ok") status = "partial" }
        }
        prefs.edit { putLong("checked", System.currentTimeMillis()); putString("status", status); putInt("candidate", candidate) }
        return current()
    }
    companion object {
        private const val MANIFEST = "https://raw.githubusercontent.com/DRCOMPUTER60290/medisnap/feature/medisnap-vigilance/app/src/main/assets/prescrire-catalog.json"
        private val client = OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).followRedirects(false).followSslRedirects(false).build()
        fun pdfUrl(year: Int) = "https://www.prescrire.org/portals/0/Pdf/Bilan/Pour_mieux-soigner_des_medicaments_a_ecarter__bilan_" + year + ".pdf"
        fun normalized(s: String) = Normalizer.normalize(s.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "").replace(Regex("[^a-z0-9]+"), " ").trim()
        fun decode(raw: String): PrescrireEdition {
            val root = JSONObject(raw)
            require(root.getInt("schemaVersion") == 1)
            val year = root.getInt("edition")
            val revision = root.getInt("revision")
            require(year in 2026..2100 && revision > 0 && root.getString("sourceUrl") == pdfUrl(year))
            val array = root.getJSONArray("entries")
            require(array.length() in 1..400 && array.length() == root.getInt("totalCount"))
            val rows = (0 until array.length()).map { i ->
                val row = array.getJSONObject(i)
                val brands = row.getJSONArray("brands")
                val pages = row.getJSONArray("pages")
                val name = row.getString("name")
                val severity = row.getString("severity")
                val reason = row.getString("reason")
                require(name.isNotBlank() && severity in listOf("adverse_review", "serious_documented") && (severity != "serious_documented" || reason.isNotBlank()))
                PrescrireEntry(name, (0 until brands.length()).map { brands.getString(it) }, row.getString("group"),
                    (0 until pages.length()).map { pages.getInt(it) }, row.getBoolean("fr"), severity, row.getString("scope"), reason)
            }
            require(rows.all { it.pages.isNotEmpty() && it.pages.all { page -> page in 1..100 } })
            require(rows.map { normalized(it.name) }.distinct().size == rows.size)
            require(rows.count { it.france } == root.getInt("frCount"))
            return PrescrireEdition(year, revision, root.getString("published"), root.getString("sourceUrl"), rows)
        }
    }
}
