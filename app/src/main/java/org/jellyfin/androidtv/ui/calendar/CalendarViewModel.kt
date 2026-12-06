package org.jellyfin.androidtv.ui.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jellyfin.androidtv.data.repository.ItemRepository
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.exception.ApiClientException
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.tvShowsApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.LocationType
import org.jellyfin.sdk.model.api.SortOrder
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import org.jellyfin.sdk.model.api.request.GetUpcomingEpisodesRequest
import timber.log.Timber
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * All episodes airing on a single day.
 */
data class CalendarDay(
	val date: LocalDate,
	val episodes: List<BaseItemDto>,
)

sealed interface CalendarState {
	data object Loading : CalendarState
	data object Error : CalendarState
	data class Loaded(
		val recentlyAired: List<CalendarDay>,
		val comingUp: List<CalendarDay>,
	) : CalendarState
}

/**
 * Loads episodes that aired recently and episodes that are scheduled to air, based on the premiere dates the server
 * knows about from its metadata providers.
 */
class CalendarViewModel(
	private val api: ApiClient,
) : ViewModel() {
	companion object {
		const val RECENT_DAYS = 14L
		private const val QUERY_LIMIT = 150
	}

	private val _state = MutableStateFlow<CalendarState>(CalendarState.Loading)
	val state: StateFlow<CalendarState> = _state.asStateFlow()

	init {
		reload()
	}

	fun reload() {
		_state.value = CalendarState.Loading

		viewModelScope.launch {
			_state.value = try {
				val today = LocalDate.now()

				// coroutineScope makes sure a failed request is rethrown here instead of crashing the app
				val (recent, upcoming) = coroutineScope {
					val recentRequest = async { getRecentlyAired(today) }
					val upcomingRequest = async { getUpcoming() }
					recentRequest.await() to upcomingRequest.await()
				}
				val recentIds = recent.map { it.id }.toSet()

				// Anything that is not in the library yet, or airs after today, belongs in "coming up"
				val comingUp = upcoming.filter { episode ->
					val date = episode.premiereDate?.toLocalDate() ?: return@filter false
					episode.id !in recentIds && (date.isAfter(today) || episode.locationType == LocationType.VIRTUAL)
				}

				CalendarState.Loaded(
					recentlyAired = recent.groupByDay(descending = true),
					comingUp = comingUp.groupByDay(descending = false),
				)
			} catch (err: ApiClientException) {
				Timber.e(err, "Failed to load episode calendar")
				CalendarState.Error
			}
		}
	}

	private suspend fun getRecentlyAired(today: LocalDate): List<BaseItemDto> = withContext(Dispatchers.IO) {
		api.itemsApi.getItems(
			GetItemsRequest(
				includeItemTypes = setOf(BaseItemKind.EPISODE),
				recursive = true,
				minPremiereDate = today.minusDays(RECENT_DAYS).atStartOfDay(),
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

	private fun List<BaseItemDto>.groupByDay(descending: Boolean): List<CalendarDay> = this
		.filter { it.premiereDate != null }
		.groupBy { it.premiereDate!!.toLocalDate() }
		.map { (date, episodes) ->
			CalendarDay(
				date = date,
				episodes = episodes.sortedWith(
					compareBy<BaseItemDto>({ it.seriesName?.lowercase() }, { it.parentIndexNumber }, { it.indexNumber })
				),
			)
		}
		.let { days -> if (descending) days.sortedByDescending { it.date } else days.sortedBy { it.date } }
}
