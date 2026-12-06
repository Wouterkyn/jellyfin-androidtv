package org.jellyfin.androidtv.data.sonarr

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

@Serializable
data class SonarrImage(
	val coverType: String? = null,
	val url: String? = null,
	val remoteUrl: String? = null,
)

@Serializable
data class SonarrSeries(
	val title: String? = null,
	val tvdbId: Int? = null,
	val images: List<SonarrImage> = emptyList(),
)

@Serializable
data class SonarrEpisode(
	val id: Int,
	val seasonNumber: Int? = null,
	val episodeNumber: Int? = null,
	val title: String? = null,
	val airDate: String? = null,
	val airDateUtc: String? = null,
	val hasFile: Boolean = false,
	val series: SonarrSeries? = null,
)

@Serializable
data class SonarrSystemStatus(
	val appName: String? = null,
	val version: String? = null,
)

class SonarrException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Minimal client for the Sonarr v3 API, used to read the episode calendar.
 */
class SonarrClient(
	baseUrl: String,
	private val apiKey: String,
) {
	companion object {
		private const val CONNECT_TIMEOUT_MS = 10_000
		private const val READ_TIMEOUT_MS = 20_000

		private val json = Json {
			ignoreUnknownKeys = true
			coerceInputValues = true
		}

		/**
		 * Normalize a user entered address: trim it, drop trailing slashes and assume http when no scheme is given.
		 */
		fun normalizeUrl(url: String): String {
			val trimmed = url.trim().trimEnd('/')
			val hasScheme = trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)
			return if (hasScheme) trimmed else "http://$trimmed"
		}
	}

	private val baseUrl = normalizeUrl(baseUrl)

	suspend fun getSystemStatus(): SonarrSystemStatus =
		decode(SonarrSystemStatus.serializer(), get("api/v3/system/status"))

	suspend fun getCalendar(start: LocalDate, end: LocalDate): List<SonarrEpisode> =
		decode(
			ListSerializer(SonarrEpisode.serializer()),
			get("api/v3/calendar?start=$start&end=$end&includeSeries=true&unmonitored=false"),
		)

	private fun <T> decode(deserializer: DeserializationStrategy<T>, body: String): T = try {
		json.decodeFromString(deserializer, body)
	} catch (err: SerializationException) {
		throw SonarrException("Unexpected response from Sonarr", err)
	} catch (err: IllegalArgumentException) {
		throw SonarrException("Unexpected response from Sonarr", err)
	}

	private suspend fun get(path: String): String = withContext(Dispatchers.IO) {
		val connection = try {
			URL("$baseUrl/$path").openConnection() as HttpURLConnection
		} catch (err: IOException) {
			throw SonarrException("Invalid address", err)
		}

		try {
			connection.connectTimeout = CONNECT_TIMEOUT_MS
			connection.readTimeout = READ_TIMEOUT_MS
			connection.instanceFollowRedirects = false
			connection.setRequestProperty("X-Api-Key", apiKey)
			connection.setRequestProperty("Accept", "application/json")

			when (val code = connection.responseCode) {
				in 200..299 -> connection.inputStream.bufferedReader().use { it.readText() }
				401 -> throw SonarrException("Sonarr rejected the API key")
				in 300..399 -> throw SonarrException("Sonarr redirected to a login page (HTTP $code)")
				else -> throw SonarrException("Sonarr returned HTTP $code")
			}
		} catch (err: IOException) {
			throw SonarrException(err.message ?: "Could not connect to Sonarr", err)
		} finally {
			connection.disconnect()
		}
	}
}
