package com.example.vigilance

import android.util.Xml
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.net.URI
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Locale

/** Direct public RSS fallback for a test build with no configured cloud endpoint. */
object DirectVigilanceSources {
    private val sources = linkedMapOf(
        "ANSM" to "https://ansm.sante.fr/rss/actualites",
        "EMA" to "https://www.ema.europa.eu/en/news.xml"
    )
    private const val PRESCRIRE = "https://www.prescrire.org/portals/0/Pdf/Bilan/Pour_mieux-soigner_des_medicaments_a_ecarter__bilan_2026.pdf"
    // Historical reference, not a current exhaustive safety list. Source: bilan 2026, page 5.
    private val archive = listOf(
        historical("chondroïtine", listOf("Chondrosulf", "chondroïtine")),
        historical("fézolinéant", listOf("Veoza", "fézolinéant")),
        historical("géfapixant", listOf("Lyfnua", "géfapixant"))
    )

    private fun historical(substance: String, names: List<String>) = VigilancePublication(
        id = digest("prescrire-2026:" + substance),
        title = "Bilan 2026 de Prescrire : " + substance,
        url = PRESCRIRE, source = "Prescrire", publishedAt = null,
        category = "INDEPENDENT_REVIEW", medicationNames = names,
        scope = "Publication historique de décembre 2025, non exhaustive. Avis indépendant concernant la substance citée ; vérifier l'édition la plus récente, l'indication et la présentation avec un professionnel."
    )

    fun refresh(client: OkHttpClient, previous: VigilanceFeed?): VigilanceFeed {
        val result = mutableListOf<VigilancePublication>()
        val states = linkedMapOf<String, String>()
        for ((source, url) in sources) {
            try {
                val rows = client.newCall(Request.Builder().url(url).header("Accept", "application/rss+xml, application/xml, text/xml").build()).execute().use { response ->
                    check(response.isSuccessful)
                    val body = requireNotNull(response.body).source()
                    require(!body.request(2_000_001L))
                    parseRss(body.readUtf8(), source)
                }
                check(rows.isNotEmpty())
                states[source] = "ok"
                result.addAll(rows)
            } catch (_: Exception) {
                states[source] = "error"
                result.addAll(previous?.publications.orEmpty().filter { it.source == source })
            }
        }
        states["Prescrire"] = "archive"
        result.addAll(archive)
        return VigilanceFeed(System.currentTimeMillis(), if (states.values.any { it == "error" }) "error" else "ok",
            result.distinctBy { it.id }.sortedByDescending { it.publishedAt ?: 0L }.take(250), states)
    }

    fun parseRss(xml: String, source: String): List<VigilancePublication> {
        require(!Regex("<!DOCTYPE|<!ENTITY", RegexOption.IGNORE_CASE).containsMatchIn(xml))
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
        parser.setInput(StringReader(xml))
        val result = linkedMapOf<String, VigilancePublication>()
        var inside = false
        var title = ""
        var link = ""
        var date = ""
        while (parser.eventType != XmlPullParser.END_DOCUMENT && result.size < 100) {
            if (parser.eventType == XmlPullParser.START_TAG) {
                when {
                    parser.name == "item" -> { inside = true; title = ""; link = ""; date = "" }
                    inside && parser.name == "title" -> title = parser.nextText()
                    inside && parser.name == "link" -> link = parser.nextText()
                    inside && parser.name == "pubDate" -> date = parser.nextText()
                }
            } else if (parser.eventType == XmlPullParser.END_TAG && parser.name == "item" && inside) {
                inside = false
                val domain = if (source == "EMA") "ema.europa.eu" else if (source == "ANSM") "ansm.sante.fr" else ""
                val url = runCatching { URI(link.trim()) }.getOrNull()
                val host = url?.host.orEmpty().lowercase(Locale.ROOT)
                if (domain.isNotEmpty() && url?.scheme == "https" && url.userInfo == null &&
                    (host == domain || host.endsWith(".$domain")) && title.isNotBlank()) {
                    val published = runCatching { SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", Locale.US).parse(date)?.time }.getOrNull()
                    result[url.toString()] = VigilancePublication(digest(url.toString() + "\n" + title.trim()), title.trim().take(500),
                        url.toString(), source, published, "GENERAL_INFORMATION")
                }
            }
            parser.next()
        }
        return result.values.toList()
    }

    private fun digest(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it.toInt() and 255) }
}
