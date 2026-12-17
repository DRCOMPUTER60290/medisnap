package com.example.vigilance

import okhttp3.OkHttpClient
import okhttp3.Request
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.TimeUnit

data class BdpmSpecialty(val cis: String, val name: String, val form: String, val route: String,
    val codes: List<String>, val substances: List<String>)
data class BdpmSnapshot(val entries: List<BdpmSpecialty>, val downloadedAt: Long, val sourceDates: String)

/** Public bulk files; the typed query never goes to the network. */
object BdpmReference {
    private const val BASE = "https://base-donnees-publique.medicaments.gouv.fr"
    private val client = OkHttpClient.Builder().callTimeout(50, TimeUnit.SECONDS)
        .followRedirects(false).followSslRedirects(false).build()

    fun download(): BdpmSnapshot {
        val page = get("/telechargement")
        val plain = page.replace(Regex("<[^>]+>"), " ").replace("&nbsp;", " ")
        val dates = listOf("spécialités", "présentations", "compositions").joinToString(" · ") { name ->
            val pattern = Regex("Fichier des " + name + "\\s*\\(Date de mise à jour\\s*:\\s*(\\d{2}/\\d{2}/\\d{4})", RegexOption.IGNORE_CASE)
            name + " : " + (pattern.find(plain)?.groupValues?.get(1) ?: "date non identifiée")
        }
        val cis = get("/download/file/CIS_bdpm.txt")
        val cip = get("/download/file/CIS_CIP_bdpm.txt")
        val composition = get("/download/file/CIS_COMPO_bdpm.txt")
        val entries = parse(cis, cip, composition)
        check(entries.size > 100)
        return BdpmSnapshot(entries, System.currentTimeMillis(), dates)
    }

    private fun get(path: String): String = client.newCall(Request.Builder().url(BASE + path).build()).execute().use { response ->
        check(response.isSuccessful)
        val source = requireNotNull(response.body).source()
        require(!source.request(12_000_001L)) { "Fichier trop volumineux" }
        val bytes = source.readByteArray()
        val decoded = runCatching { Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString() }
            .getOrElse { bytes.toString(Charsets.ISO_8859_1) }
        decoded.removePrefix("\uFEFF")
    }

    fun parse(cis: String, cip: String, comp: String): List<BdpmSpecialty> {
        val codes = cip.lineSequence().map { it.split('\t') }.filter { it.size > 6 && it[0].matches(Regex("\\d{8}")) }
            .mapNotNull { row ->
                val code = row[6].trim()
                if (code.matches(Regex("\\d{13}"))) row[0] to code else null
            }.groupBy({it.first}, {it.second})
        val substances = comp.lineSequence().map { it.split('\t') }.filter { it.size > 3 && it[0].matches(Regex("\\d{8}")) }
            .map { it[0] to it[3] }.groupBy({it.first}, {it.second})
        return cis.lineSequence().map { it.split('\t') }.filter { it.size >= 4 && it[0].matches(Regex("\\d{8}")) && it[1].isNotBlank() }
            .map { BdpmSpecialty(it[0], it[1], it[2], it[3], codes[it[0]].orEmpty().distinct(), substances[it[0]].orEmpty().distinct()) }
            .distinctBy { it.cis }.toList()
    }

    fun find(entries: List<BdpmSpecialty>, query: String): List<BdpmSpecialty> {
        val key = normalized(query)
        if (key.length < 3) return emptyList()
        return entries.asSequence().filter {
            if (key.all(Char::isDigit)) it.cis == key || key in it.codes
            else normalized(it.name).contains(key) || it.substances.any { sub -> normalized(sub).contains(key) }
        }.take(30).toList()
    }

    private fun normalized(s: String) = Normalizer.normalize(s.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "").trim()
}
