package de.mm20.launcher2.wikipedia

import android.content.Context
import de.mm20.launcher2.serialization.Json
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.UserAgent
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.http.path
import io.ktor.http.takeFrom
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.Serializable

@Serializable
data class WikipediaSearchResult(
    val query: WikipediaSearchResultQuery? = null,
)

@Serializable
data class WikipediaSearchResultQuery(
    val pages: Map<String, WikipediaSearchResultQueryPage> = emptyMap(),
)

@Serializable
data class WikipediaSearchResultQueryPage(
    val pageid: Long,
    val title: String,
    val extract: String = "",
    val thumbnail: WikipediaSearchResultQueryPageThumnail? = null,
    val fullurl: String = "",
    val canonicalurl: String = "",
    val index: Int = Int.MAX_VALUE,
)

@Serializable
data class WikipediaSearchResultQueryPageThumnail(
    val source: String
)

internal class WikipediaApi(
    private val context: Context,
    var baseUrl: String?,
) {
    private val appVersion =
        context.packageManager.getPackageInfo(context.packageName, 0).versionName

    val httpClient by lazy {
        HttpClient {
            install(ContentNegotiation) {
                json(Json.Lenient)
            }
            install(UserAgent) {
                agent = "Kvaesitso/${appVersion ?: "1.0"} (https://kvaesitso.mm20.de; Android)"
            }
            install(HttpTimeout) {
                connectTimeoutMillis = 4000
                requestTimeoutMillis = 8000
                socketTimeoutMillis = 6000
            }
            val initialBase = baseUrl
            if (!initialBase.isNullOrBlank()) {
                defaultRequest {
                    url(initialBase)
                }
            }
        }
    }

    suspend fun search(baseUrl: String, query: String, thumbnailSize: Int): WikipediaSearchResult {
        return httpClient.get {
            url {
                takeFrom(baseUrl)
                if (pathSegments.isEmpty()) {
                    path("w", "api.php")
                }
                parameter("action", "query")
                parameter("generator", "search")
                parameter("redirects", "true")
                parameter("gsrlimit", "3")
                parameter("prop", "extracts|info|pageimages")
                parameter("exchars", "500")
                parameter("exintro", "true")
                parameter("inprop", "url")
                parameter("format", "json")
                parameter("gsrsearch", query)
                parameter("pithumbsize", thumbnailSize)
            }
        }.body()
    }
}