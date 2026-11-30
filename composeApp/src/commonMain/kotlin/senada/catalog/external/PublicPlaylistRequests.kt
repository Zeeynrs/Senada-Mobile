package senada.catalog.external

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.request
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.http.HttpMethod
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull
import org.jetbrains.compose.resources.StringResource
import senada.app.UiText
import senada.catalog.PlaylistImportException
import senada.resources.Res
import senada.resources.playlist_public_empty
import senada.resources.playlist_public_format_changed
import senada.resources.playlist_public_http_error
import senada.resources.playlist_public_network_error
import senada.resources.playlist_public_not_found
import senada.resources.playlist_public_rate_limited

/** Batas impor metadata dari layanan publik, sama dengan batas pembaca Spotify. */
internal const val PUBLIC_PLAYLIST_LIMIT = 500

internal class PublicPlaylistRequests(private val http: HttpClient, private val serviceName: String) {
    suspend fun read(url: String): String = request {
        val response = http.get(url)
        when (response.status) {
            HttpStatusCode.Unauthorized, HttpStatusCode.Forbidden, HttpStatusCode.NotFound,
            HttpStatusCode.Gone -> throw notFound()
            HttpStatusCode.TooManyRequests -> throw rateLimited()
            else -> if (!response.status.isSuccess()) {
                throw failure(Res.string.playlist_public_http_error, serviceName, response.status.value)
            }
        }
        response.bodyAsText()
    }

    suspend fun fetchRedirect(url: String, requestMethod: HttpMethod): HttpResponse = request {
        http.request(url) { method = requestMethod }
    }

    fun parseObject(body: String): JsonObject = try {
        Json.parseToJsonElement(body) as? JsonObject ?: throw formatChanged()
    } catch (e: SerializationException) {
        throw PlaylistImportException(UiText.Resource(Res.string.playlist_public_format_changed, serviceName), e)
    }

    fun empty() = failure(Res.string.playlist_public_empty, serviceName)
    fun notFound() = failure(Res.string.playlist_public_not_found, serviceName)
    fun formatChanged() = failure(Res.string.playlist_public_format_changed, serviceName)
    fun rateLimited() = failure(Res.string.playlist_public_rate_limited, serviceName)

    private suspend fun <T> request(block: suspend () -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: PlaylistImportException) {
        throw e
    } catch (e: Exception) {
        throw PlaylistImportException(UiText.Resource(Res.string.playlist_public_network_error, serviceName), e)
    }

    private fun failure(resource: StringResource, vararg args: Any) =
        PlaylistImportException(UiText.Resource(resource, *args))
}

internal fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject
internal fun JsonObject.objects(key: String): List<JsonObject> = (this[key] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
internal fun JsonObject.text(key: String): String? =
    (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.takeIf { it.isNotEmpty() }
internal fun JsonObject.number(key: String): Long? = (this[key] as? JsonPrimitive)?.longOrNull
