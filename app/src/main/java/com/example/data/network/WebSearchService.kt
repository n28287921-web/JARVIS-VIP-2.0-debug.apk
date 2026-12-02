package com.example.data.network

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

private const val TAG = "WebSearchService"

data class WebSearchResult(
    val query: String,
    val summary: String,
    val sourceTitle: String,
    val sourceUrl: String
)

class WebSearchService {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun searchWeb(query: String): Result<List<WebSearchResult>> = withContext(Dispatchers.IO) {
        try {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("Search query cannot be empty."))
            }

            val results = mutableListOf<WebSearchResult>()
            val encoded = URLEncoder.encode(trimmed, "UTF-8")

            // 1. DuckDuckGo Instant Answer HTTPS API
            val ddgUrl = "https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1&skip_disambig=1"
            val ddgRequest = Request.Builder()
                .url(ddgUrl)
                .header("User-Agent", "JARVIS-VIP-Android/2.0")
                .build()

            client.newCall(ddgRequest).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string().orEmpty()
                    if (body.isNotBlank()) {
                        val json = JSONObject(body)
                        val abstractText = json.optString("AbstractText", "").trim()
                        val abstractUrl = json.optString("AbstractURL", "").trim()
                        val heading = json.optString("Heading", trimmed).trim()
                        if (abstractText.isNotEmpty()) {
                            results.add(
                                WebSearchResult(
                                    query = trimmed,
                                    summary = abstractText,
                                    sourceTitle = heading.ifEmpty { "DuckDuckGo" },
                                    sourceUrl = abstractUrl.ifEmpty { "https://duckduckgo.com/?q=$encoded" }
                                )
                            )
                        }

                        val relatedTopics = json.optJSONArray("RelatedTopics")
                        if (relatedTopics != null) {
                            for (i in 0 until minOf(3, relatedTopics.length())) {
                                val item = relatedTopics.optJSONObject(i) ?: continue
                                val text = item.optString("Text", "").trim()
                                val firstUrl = item.optString("FirstURL", "").trim()
                                if (text.isNotEmpty()) {
                                    results.add(
                                        WebSearchResult(
                                            query = trimmed,
                                            summary = text,
                                            sourceTitle = "Web Result ${i + 1}",
                                            sourceUrl = firstUrl.ifEmpty { "https://duckduckgo.com/?q=$encoded" }
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. Wikipedia HTTPS OpenSearch + Summary fallback/enrichment
            if (results.size < 2) {
                val wikiSearchUrl =
                    "https://en.wikipedia.org/w/api.php?action=opensearch&search=$encoded&limit=2&namespace=0&format=json"
                val wikiRequest = Request.Builder()
                    .url(wikiSearchUrl)
                    .header("User-Agent", "JARVIS-VIP-Android/2.0")
                    .build()

                client.newCall(wikiRequest).execute().use { response ->
                    if (response.isSuccessful) {
                        val body = response.body?.string().orEmpty()
                        if (body.startsWith("[")) {
                            val rootArray = org.json.JSONArray(body)
                            val titles = rootArray.optJSONArray(1)
                            val urls = rootArray.optJSONArray(3)
                            val topTitle = titles?.optString(0)?.trim().orEmpty()
                            val topUrl = urls?.optString(0)?.trim().orEmpty()
                            if (topTitle.isNotEmpty()) {
                                val slug = URLEncoder.encode(topTitle.replace(" ", "_"), "UTF-8")
                                val summaryReq = Request.Builder()
                                    .url("https://en.wikipedia.org/api/rest_v1/page/summary/$slug")
                                    .header("User-Agent", "JARVIS-VIP-Android/2.0")
                                    .build()
                                client.newCall(summaryReq).execute().use { sumResp ->
                                    if (sumResp.isSuccessful) {
                                        val sumJson = JSONObject(sumResp.body?.string().orEmpty())
                                        val extract = sumJson.optString("extract", "").trim()
                                        if (extract.isNotEmpty()) {
                                            results.add(
                                                WebSearchResult(
                                                    query = trimmed,
                                                    summary = extract,
                                                    sourceTitle = "Wikipedia: $topTitle",
                                                    sourceUrl = topUrl.ifEmpty { "https://en.wikipedia.org/wiki/$slug" }
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Result.success(results.distinctBy { it.summary })
        } catch (e: Exception) {
            Log.e(TAG, "HTTPS web search failed", e)
            Result.failure(e)
        }
    }
}
