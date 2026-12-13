package org.jellyfin.androidtv.ui.calendar

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.jellyfin.androidtv.data.repository.ItemRepository
import org.jellyfin.androidtv.data.sonarr.SonarrClient
import org.jellyfin.androidtv.data.sonarr.SonarrEpisode
import org.jellyfin.androidtv.data.sonarr.SonarrException
import org.jellyfin.androidtv.preference.UserPreferences
import org.jellyfin.androidtv.util.apiclient.getUrl
import org.jellyfin.androidtv.util.apiclient.itemImages
import org.jellyfin.androidtv.util.apiclient.parentBackdropImages
import org.jellyfin.androidtv.util.apiclient.seriesPrimaryImage
import org.jellyfin.androidtv.util.apiclient.seriesThumbImage
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.exception.ApiClientException
import org.jellyfin.sdk.api.client.extensions.imageApi
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.tvShowsApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.LocationType
import org.jellyfin.sdk.model.api.SortOrder
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import org.jellyfin.sdk.model.api.request.GetUpcomingEpisodesRequest
import timber.log.Timber
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeParseException
import java.util.UUID

enum class CalendarStatus {
	/** In the Jellyfin library and watched */
	WATCHED,

	/** In the Jellyfin library and not watched yet */
	AVAILABLE,

	/** Downloaded by Sonarr but not (yet) in the Jellyfin library */
	DOWNLOADED,

	/** Aired, but not downloaded */
	MISSING,

	/** Not aired yet */
	UPCOMING,
}

/**
 * A single episode in the calendar, combined from Jellyfin and (optionally) Sonarr.
 */
data class CalendarEntry(
	val key: String,
	val seriesName: String,
	val seasonNumber: Int?,
	val episodeNumber: Int?,
	val title: String?,
	val date: LocalDate,
	val time: LocalTime?,
	val imageUrl: String?,
	val blurHash: String?,
	/** Widescreen (16:9) image for cards */
	val thumbUrl: String?,
	val thumbBlurHash: String?,
	val status: CalendarStatus,
	/** Jellyfin episode to open, only set when the episode is in the library */
	val itemId: UUID?,
	/** Jellyfin series to open when the episode itself is not in the library */
	val seriesId: UUID?,
	val matchKeys: Set<String>,
)

/**
 * All episodes airing on a single day.
 */
data class CalendarDay(
	val date: LocalDate,
	val entries: List<CalendarEntry>,
)

sealed interface CalendarState {
	data object Loading : CalendarState
	data object Error : CalendarState
	data class Loaded(
		val recentlyAired: List<CalendarDay>,
		val comingUp: List<CalendarDay>,
		val sonarrEnabled: Boolean,
		val sonarrError: String?,
	) : CalendarState
}

/**
 * Loads episodes that aired recently and episodes that are scheduled to air. Jellyfin provides the episodes in the
 * library (and future episodes its metadata knows about), Sonarr adds exact air times and episodes that were not
 * downloaded yet.
 */
class CalendarRepository(
	private val api: ApiClient,
	private val userPreferences: UserPreferences,
) {
	companion object {
		const val RECENT_DAYS = 14L
		const val UPCOMING_DAYS = 60L
		private const val QUERY_LIMIT = 150
		private const val IMAGE_MAX_HEIGHT = 240
		private const val THUMB_MAX_WIDTH = 480
		private const val TVDB_PROVIDER = "Tvdb"
	}

	/**
	 * Load episodes that aired in the last [recentDays] days and episodes airing in the next [upcomingDays] days.
	 * Throws [ApiClientException] when Jellyfin can't be reached, Sonarr errors are reported in the result instead.
	 */
	suspend fun load(
		recentDays: Long = RECENT_DAYS,
		upcomingDays: Long = UPCOMING_DAYS,
	): CalendarState.Loaded {
		val today = LocalDate.now()
		val now = LocalDateTime.now()
		val sonarr = createSonarrClient()

		// coroutineScope makes sure a failed request is rethrown here instead of crashing the app
		return coroutineScope {
			val recentRequest = async { getRecentlyAired(today, recentDays) }
			val upcomingRequest = async { getUpcoming() }
			val seriesRequest = async { if (sonarr != null) getSeries() else emptyList() }
			val sonarrRequest = async {
				sonarr?.let {
					try {
						Result.success(it.getCalendar(today.minusDays(recentDays), today.plusDays(upcomingDays)))
					} catch (err: SonarrException) {
						Timber.w(err, "Failed to load Sonarr calendar")
						Result.failure(err)
					}
				}
			}

			val series = seriesRequest.await()
			val seriesById = series.associateBy { it.id }
			val seriesByTvdb = series
				.mapNotNull { item -> item.tvdbId?.let { it to item } }
				.toMap()

			// Jellyfin episodes
			val entries = (recentRequest.await() + upcomingRequest.await())
				.distinctBy { it.id }
				.mapNotNull { it.toEntry(today, it.seriesId?.let(seriesById::get)?.tvdbId) }
				.toMutableList()

			// Merge Sonarr episodes into the Jellyfin ones
			val sonarrResult = sonarrRequest.await()
			sonarrResult?.getOrNull()?.let { episodes ->
				mergeSonarr(entries, episodes, seriesByTvdb, today, now)
			}

			val oldest = today.minusDays(recentDays)
			val newest = today.plusDays(upcomingDays)
			val (comingUp, aired) = entries
				.filter { !it.date.isBefore(oldest) && !it.date.isAfter(newest) }
				.partition { it.status == CalendarStatus.UPCOMING || it.date.isAfter(today) }

			CalendarState.Loaded(
				recentlyAired = aired.groupByDay(descending = true),
				comingUp = comingUp.groupByDay(descending = false),
				sonarrEnabled = sonarr != null,
				sonarrError = sonarrResult?.exceptionOrNull()?.message,
			)
		}
	}

	private fun createSonarrClient(): SonarrClient? {
		val url = userPreferences[UserPreferences.sonarrUrl]
		val apiKey = userPreferences[UserPreferences.sonarrApiKey]
		if (url.isBlank() || apiKey.isBlank()) return null
		return SonarrClient(url, apiKey.trim())
	}

	private suspend fun getRecentlyAired(today: LocalDate, recentDays: Long): List<BaseItemDto> = withContext(Dispatchers.IO) {
		api.itemsApi.getItems(
			GetItemsRequest(
				includeItemTypes = setOf(BaseItemKind.EPISODE),
				recursive = true,
				minPremiereDate = today.minusDays(recentDays).atStartOfDay(),
				maxPremiereDate = LocalDateTime.now(),
				sortBy = setOf(ItemSortBy.PREMIERE_DATE),
				sortOrder = setOf(SortOrder.DESCENDING),
				fields = ItemRepository.itemFields,
				imageTypeLimit = 1,
				limit = QUERY_LIMIT,
				enableTotalRecordCount = false,
			)
		).content.items
	}

	private suspend fun getUpcoming(): List<BaseItemDto> = withContext(Dispatchers.IO) {
		api.tvShowsApi.getUpcomingEpisodes(
			GetUpcomingEpisodesRequest(
				fields = ItemRepository.itemFields,
				imageTypeLimit = 1,
				limit = QUERY_LIMIT,
			)
		).content.items
	}

	/**
	 * All series in the library, with their provider ids, used to match Sonarr episodes to Jellyfin series.
	 */
	private suspend fun getSeries(): List<BaseItemDto> = withContext(Dispatchers.IO) {
		api.itemsApi.getItems(
			GetItemsRequest(
				includeItemTypes = setOf(BaseItemKind.SERIES),
				recursive = true,
				fields = setOf(ItemFields.PROVIDER_IDS),
				enableImageTypes = setOf(ImageType.PRIMARY, ImageType.THUMB, ImageType.BACKDROP),
				imageTypeLimit = 1,
				enableTotalRecordCount = false,
			)
		).content.items
	}

	private val BaseItemDto.tvdbId: String?
		get() = providerIds?.entries
			?.firstOrNull { it.key.equals(TVDB_PROVIDER, ignoreCase = true) }
			?.value
			?.takeIf { it.isNotBlank() }

	private fun BaseItemDto.toEntry(today: LocalDate, seriesTvdbId: String?): CalendarEntry? {
		val date = premiereDate?.toLocalDate() ?: return null
		val image = seriesPrimaryImage ?: itemImages[ImageType.PRIMARY]
		val inLibrary = locationType != LocationType.VIRTUAL
		// Widescreen image: the episode still when we have the episode, otherwise artwork of the series
		val thumb = itemImages[ImageType.PRIMARY]?.takeIf { inLibrary }
			?: seriesThumbImage
			?: parentBackdropImages.firstOrNull()

		return CalendarEntry(
			key = "jellyfin-$id",
			seriesName = seriesName.orEmpty(),
			seasonNumber = parentIndexNumber,
			episodeNumber = indexNumber,
			title = name,
			date = date,
			time = null,
			imageUrl = image?.getUrl(api, maxHeight = IMAGE_MAX_HEIGHT),
			blurHash = image?.blurHash,
			thumbUrl = thumb?.getUrl(api, maxWidth = THUMB_MAX_WIDTH),
			thumbBlurHash = thumb?.blurHash,
			status = when {
				!inLibrary && date.isBefore(today) -> CalendarStatus.MISSING
				!inLibrary -> CalendarStatus.UPCOMING
				userData?.played == true -> CalendarStatus.WATCHED
				else -> CalendarStatus.AVAILABLE
			},
			itemId = if (inLibrary) id else null,
			seriesId = seriesId,
			matchKeys = matchKeys(seriesTvdbId, seriesName, parentIndexNumber, indexNumber),
		)
	}

	private fun mergeSonarr(
		entries: MutableList<CalendarEntry>,
		episodes: List<SonarrEpisode>,
		seriesByTvdb: Map<String, BaseItemDto>,
		today: LocalDate,
		now: LocalDateTime,
	) {
		val index = HashMap<String, Int>()
		entries.forEachIndexed { i, entry -> entry.matchKeys.forEach { key -> index.putIfAbsent(key, i) } }

		for (episode in episodes) {
			val airTime = episode.airDateUtc?.parseInstant()?.atZone(ZoneId.systemDefault())?.toLocalDateTime()
			val date = airTime?.toLocalDate() ?: episode.airDate?.parseDate() ?: continue
			val tvdbId = episode.series?.tvdbId?.toString()
			val keys = matchKeys(tvdbId, episode.series?.title, episode.seasonNumber, episode.episodeNumber)
			val aired = airTime?.let { !it.isAfter(now) } ?: !date.isAfter(today)
			val sonarrStatus = when {
				!aired -> CalendarStatus.UPCOMING
				episode.hasFile -> CalendarStatus.DOWNLOADED
				else -> CalendarStatus.MISSING
			}

			val existingIndex = keys.firstNotNullOfOrNull { index[it] }
			if (existingIndex != null) {
				// Known in Jellyfin: add the exact air time from Sonarr, and its status if Jellyfin doesn't have the file
				val existing = entries[existingIndex]
				entries[existingIndex] = existing.copy(
					date = date,
					time = airTime?.toLocalTime(),
					status = if (existing.itemId == null) sonarrStatus else existing.status,
				)
			} else {
				val jellyfinSeries = tvdbId?.let(seriesByTvdb::get)
				val seriesImageTag = jellyfinSeries?.imageTags?.get(ImageType.PRIMARY)

				val entry = CalendarEntry(
					key = "sonarr-${episode.id}",
					seriesName = episode.series?.title ?: jellyfinSeries?.name.orEmpty(),
					seasonNumber = episode.seasonNumber,
					episodeNumber = episode.episodeNumber,
					title = episode.title,
					date = date,
					time = airTime?.toLocalTime(),
					imageUrl = when {
						jellyfinSeries != null && seriesImageTag != null -> api.imageApi.getItemImageUrl(
							itemId = jellyfinSeries.id,
							imageType = ImageType.PRIMARY,
							tag = seriesImageTag,
							maxHeight = IMAGE_MAX_HEIGHT,
						)

						else -> episode.series?.images
							?.firstOrNull { it.coverType.equals("poster", ignoreCase = true) }
							?.remoteUrl
					},
					blurHash = seriesImageTag?.let { jellyfinSeries?.imageBlurHashes?.get(ImageType.PRIMARY)?.get(it) },
					thumbUrl = jellyfinSeries?.seriesWideImageUrl()
						?: episode.series?.images
							?.firstOrNull { it.coverType.equals("fanart", ignoreCase = true) }
							?.remoteUrl,
					thumbBlurHash = null,
					status = sonarrStatus,
					itemId = null,
					seriesId = jellyfinSeries?.id,
					matchKeys = keys,
				)

				entries.add(entry)
				keys.forEach { key -> index.putIfAbsent(key, entries.lastIndex) }
			}
		}
	}

	/**
	 * Widescreen artwork (thumb, or else the first backdrop) for a series from the library.
	 */
	private fun BaseItemDto.seriesWideImageUrl(): String? {
		val thumbTag = imageTags?.get(ImageType.THUMB)
		if (thumbTag != null) {
			return api.imageApi.getItemImageUrl(itemId = id, imageType = ImageType.THUMB, tag = thumbTag, maxWidth = THUMB_MAX_WIDTH)
		}

		val backdropTag = backdropImageTags?.firstOrNull() ?: return null
		return api.imageApi.getItemImageUrl(
			itemId = id,
			imageType = ImageType.BACKDROP,
			tag = backdropTag,
			imageIndex = 0,
			maxWidth = THUMB_MAX_WIDTH,
		)
	}

	private fun matchKeys(tvdbId: String?, seriesName: String?, season: Int?, episode: Int?): Set<String> {
		if (season == null || episode == null) return emptySet()

		return buildSet {
			if (!tvdbId.isNullOrBlank()) add("tvdb:$tvdbId:$season:$episode")
			val name = seriesName?.normalizeSeriesName()
			if (!name.isNullOrBlank()) add("name:$name:$season:$episode")
		}
	}

	/**
	 * Lowercase and strip a trailing year or country, so "The Office (US)" and "The Office" match.
	 */
	private fun String.normalizeSeriesName() = lowercase()
		.replace(Regex("""\s*\((\d{4}|[a-z]{2})\)\s*$"""), "")
		.replace(Regex("[^a-z0-9]+"), " ")
		.trim()

	private fun String.parseInstant(): Instant? = try {
		Instant.parse(this)
	} catch (err: DateTimeParseException) {
		null
	}

	private fun String.parseDate(): LocalDate? = try {
		LocalDate.parse(this)
	} catch (err: DateTimeParseException) {
		null
	}

	private fun List<CalendarEntry>.groupByDay(descending: Boolean): List<CalendarDay> = this
		.groupBy { it.date }
		.map { (date, entries) ->
			CalendarDay(
				date = date,
				entries = entries.sortedWith(
					compareBy<CalendarEntry>({ it.time }, { it.seriesName.lowercase() }, { it.seasonNumber }, { it.episodeNumber })
				),
			)
		}
		.let { days -> if (descending) days.sortedByDescending { it.date } else days.sortedBy { it.date } }
}
