package com.example.vigilance

import android.content.Context
import androidx.core.content.edit
import com.example.BuildConfig
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URI
import java.util.concurrent.TimeUnit

class VigilanceStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("vigilance_public_feed", Context.MODE_PRIVATE)

    val configured: Boolean get() = true
    val centralized: Boolean get() = BuildConfig.VIGILANCE_FEED_URL.isNotBlank()
    var enabled: Boolean
        get() = prefs.getBoolean("enabled", false)
        set(value) { prefs.edit { putBoolean("enabled", value) } }

    // Store public publication IDs only; never persist which ones matched a treatment.
    fun lastObservedIds(): Set<String>? = prefs.getStringSet("observed_publications", null)?.toSet()
    fun markObserved(ids: Set<String>) = prefs.edit { putStringSet("observed_publications", ids) }

    fun cached(): VigilanceFeed? = prefs.getString("feed", null)?.let {
        runCatching { decode(it) }.getOrNull()
    }

    fun refresh(): VigilanceFeed {
        if (!centralized) {
            val result = DirectVigilanceSources.refresh(client, cached())
            prefs.edit { putString("feed", encode(result)) }
            return result
        }
        val endpoint = URI(BuildConfig.VIGILANCE_FEED_URL)
        require(endpoint.scheme == "https" && endpoint.host != null && endpoint.userInfo == null)
        client.newCall(Request.Builder().url(endpoint.toString()).build()).execute().use { response ->
            check(response.isSuccessful) { "Source indisponible" }
            val body = requireNotNull(response.body)
            val source = body.source()
            require(!source.request(MAX_BYTES + 1)) { "Flux trop volumineux" }
            val raw = source.readUtf8()
            val feed = decode(raw)
            prefs.edit { putString("feed", raw) }
            return feed
        }
    }

    companion object {
        private const val MAX_BYTES = 1_000_000L
        private val client = OkHttpClient.Builder()
            .followRedirects(false).followSslRedirects(false)
            .callTimeout(30, TimeUnit.SECONDS).build()

        fun encode(feed: VigilanceFeed): String = JSONObject().apply {
            put("schemaVersion", 1)
            put("checkedAt", feed.checkedAt)
            put("sourceStatus", feed.sourceStatus)
            put("sources", JSONObject(feed.sources))
            put("publications", org.json.JSONArray(feed.publications.map { item ->
                JSONObject().apply {
                    put("id", item.id); put("title", item.title); put("url", item.url)
                    put("source", item.source); put("publishedAt", item.publishedAt ?: JSONObject.NULL)
                    put("category", item.category); put("scope", item.scope)
                    put("medicationNames", org.json.JSONArray(item.medicationNames))
                }
            }))
        }.toString()

        fun decode(raw: String): VigilanceFeed {
            val root = JSONObject(raw)
            require(root.getInt("schemaVersion") == 1)
            val checkedAt = root.getLong("checkedAt")
            require(checkedAt > 0)
            val status = root.getString("sourceStatus")
            require(status in setOf("ok", "error", "not_checked"))
            val items = root.getJSONArray("publications")
            require(items.length() <= 250)
            val data = (0 until items.length()).map { i ->
                val item = items.getJSONObject(i)
                val url = URI(item.getString("url"))
                val source = item.getString("source")
                val host = url.host?.lowercase() ?: ""
                val domain = when (source) {
                    "EMA" -> "ema.europa.eu"
                    "ANSM" -> "ansm.sante.fr"
                    "Prescrire" -> "prescrire.org"
                    else -> error("Source non reconnue")
                }
                require(url.scheme == "https" && url.userInfo == null && (host == domain || host.endsWith(".$domain")))
                val names = item.optJSONArray("medicationNames")
                VigilancePublication(
                    id = item.getString("id"),
                    title = item.getString("title").take(500),
                    url = url.toString(),
                    source = source,
                    publishedAt = if (item.isNull("publishedAt")) null else item.getLong("publishedAt"),
                    category = item.getString("category"),
                    medicationNames = if (names == null) emptyList() else (0 until names.length()).map { names.getString(it) },
                    scope = item.optString("scope").take(1000)
                )
            }
            return VigilanceFeed(checkedAt, status, data.distinctBy { it.id }, root.optJSONObject("sources")?.let { obj -> obj.keys().asSequence().associateWith { obj.getString(it) } }.orEmpty())
        }
    }
}
