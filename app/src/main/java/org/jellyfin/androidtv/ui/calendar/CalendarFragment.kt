package org.jellyfin.androidtv.ui.calendar

import android.os.Bundle
import android.text.format.DateFormat
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.ImageView
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.Fragment
import androidx.fragment.compose.content
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.ui.base.JellyfinTheme
import org.jellyfin.androidtv.ui.base.Text
import org.jellyfin.androidtv.ui.base.button.Button
import org.jellyfin.androidtv.ui.base.list.ListButton
import org.jellyfin.androidtv.ui.base.list.ListMessage
import org.jellyfin.androidtv.ui.base.list.ListSection
import org.jellyfin.androidtv.ui.composable.AsyncImage
import org.jellyfin.androidtv.ui.navigation.Destinations
import org.jellyfin.androidtv.ui.navigation.NavigationRepository
import org.jellyfin.androidtv.ui.shared.toolbar.MainToolbar
import org.jellyfin.androidtv.ui.shared.toolbar.MainToolbarActiveButton
import org.jellyfin.androidtv.util.getTimeFormatter
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Calendar of recently aired and upcoming TV episodes.
 */
class CalendarFragment : Fragment() {
	override fun onCreateView(
		inflater: LayoutInflater,
		container: ViewGroup?,
		savedInstanceState: Bundle?
	) = content {
		val viewModel = koinViewModel<CalendarViewModel>()
		val state by viewModel.state.collectAsState()

		Column {
			MainToolbar(MainToolbarActiveButton.Calendar)

			when (val currentState = state) {
				CalendarState.Loading -> CalendarMessage {
					Text(stringResource(R.string.lbl_loading_elipses))
				}

				CalendarState.Error -> CalendarMessage {
					Column(
						horizontalAlignment = Alignment.CenterHorizontally,
						verticalArrangement = Arrangement.spacedBy(16.dp),
					) {
						Text(stringResource(R.string.calendar_error))
						Button(
							onClick = { viewModel.reload() },
							content = { Text(stringResource(R.string.calendar_retry)) },
						)
					}
				}

				is CalendarState.Loaded -> CalendarContent(currentState)
			}
		}
	}
}

@Composable
private fun CalendarMessage(content: @Composable () -> Unit) {
	Box(
		contentAlignment = Alignment.Center,
		modifier = Modifier.fillMaxSize(),
	) {
		content()
	}
}

@Composable
private fun CalendarContent(state: CalendarState.Loaded) {
	val recentFocusRequester = remember { FocusRequester() }
	val upcomingFocusRequester = remember { FocusRequester() }

	// Start with focus on the newest aired episode, or on the first upcoming one
	LaunchedEffect(state) {
		withFrameNanos { }
		runCatching {
			when {
				state.recentlyAired.isNotEmpty() -> recentFocusRequester.requestFocus()
				state.comingUp.isNotEmpty() -> upcomingFocusRequester.requestFocus()
				else -> Unit
			}
		}
	}

	Column(modifier = Modifier.fillMaxSize()) {
		if (state.sonarrError != null) {
			Text(
				text = stringResource(R.string.calendar_sonarr_error, state.sonarrError),
				color = JellyfinTheme.colorScheme.listCaption,
				maxLines = 1,
				overflow = TextOverflow.Ellipsis,
				modifier = Modifier.padding(horizontal = 48.dp),
			)
		}

		Row(
			horizontalArrangement = Arrangement.spacedBy(32.dp),
			modifier = Modifier
				.fillMaxSize()
				.padding(horizontal = 48.dp),
		) {
			CalendarColumn(
				title = stringResource(R.string.calendar_recently_aired),
				emptyMessage = stringResource(R.string.calendar_recently_aired_empty, CalendarRepository.RECENT_DAYS.toInt()),
				days = state.recentlyAired,
				firstItemFocusRequester = recentFocusRequester,
				modifier = Modifier.weight(1f),
			)

			CalendarColumn(
				title = stringResource(R.string.calendar_coming_up),
				emptyMessage = stringResource(
					if (state.sonarrEnabled) R.string.calendar_coming_up_empty_sonarr else R.string.calendar_coming_up_empty
				),
				days = state.comingUp,
				firstItemFocusRequester = upcomingFocusRequester,
				modifier = Modifier.weight(1f),
			)
		}
	}
}

@Composable
private fun CalendarColumn(
	title: String,
	emptyMessage: String,
	days: List<CalendarDay>,
	firstItemFocusRequester: FocusRequester,
	modifier: Modifier = Modifier,
) {
	Column(modifier = modifier) {
		Text(
			text = title,
			fontSize = 22.sp,
			fontWeight = FontWeight.Bold,
			color = JellyfinTheme.colorScheme.onBackground,
			modifier = Modifier.padding(vertical = 8.dp),
		)

		if (days.isEmpty()) {
			ListMessage {
				Text(emptyMessage)
			}
		} else {
			val firstEntryKey = days.first().entries.firstOrNull()?.key

			LazyColumn(
				contentPadding = PaddingValues(bottom = 32.dp),
				verticalArrangement = Arrangement.spacedBy(4.dp),
				modifier = Modifier
					.focusRestorer()
					.focusGroup(),
			) {
				days.forEach { day ->
					item(key = "day-${day.date}") {
						ListSection(
							headingContent = { Text(rememberDayLabel(day.date)) },
						)
					}

					items(day.entries, key = { entry -> entry.key }) { entry ->
						CalendarEpisode(
							entry = entry,
							modifier = if (entry.key == firstEntryKey) {
								Modifier.focusRequester(firstItemFocusRequester)
							} else {
								Modifier
							},
						)
					}
				}
			}
		}
	}
}

@Composable
private fun CalendarEpisode(
	entry: CalendarEntry,
	modifier: Modifier = Modifier,
) {
	val context = LocalContext.current
	val navigationRepository = koinInject<NavigationRepository>()
	val time = remember(entry.time, context) { entry.time?.let { context.getTimeFormatter().format(it) } }
	val status = when (entry.status) {
		CalendarStatus.WATCHED -> stringResource(R.string.calendar_watched)
		CalendarStatus.AVAILABLE -> stringResource(R.string.calendar_ready_to_watch)
		CalendarStatus.DOWNLOADED -> stringResource(R.string.calendar_downloaded)
		CalendarStatus.MISSING -> stringResource(R.string.calendar_missing)
		CalendarStatus.UPCOMING -> stringResource(R.string.calendar_not_aired)
	}

	ListButton(
		onClick = {
			// Episodes that are not in the library yet have no useful details page, so open the series instead
			val target = entry.itemId ?: entry.seriesId
			if (target != null) navigationRepository.navigate(Destinations.itemDetails(target))
		},
		leadingContent = {
			AsyncImage(
				url = entry.imageUrl,
				blurHash = entry.blurHash,
				aspectRatio = 2f / 3f,
				scaleType = ImageView.ScaleType.CENTER_CROP,
				modifier = Modifier
					.size(width = 48.dp, height = 72.dp)
					.clip(JellyfinTheme.shapes.small),
			)
		},
		overlineContent = {
			Text(
				text = entry.seriesName,
				maxLines = 1,
				overflow = TextOverflow.Ellipsis,
			)
		},
		headingContent = {
			Text(
				text = entry.episodeLabel(),
				maxLines = 1,
				overflow = TextOverflow.Ellipsis,
			)
		},
		captionContent = {
			Text(listOfNotNull(time, status).joinToString(" · "))
		},
		modifier = modifier,
	)
}

/**
 * Formats an episode as "S1E5 · Episode name".
 */
@Composable
private fun CalendarEntry.episodeLabel(): String {
	val special = stringResource(R.string.calendar_special)
	val number = when {
		seasonNumber == 0 -> special
		seasonNumber != null && episodeNumber != null -> "S${seasonNumber}E${episodeNumber}"
		episodeNumber != null -> "E${episodeNumber}"
		else -> null
	}

	return listOfNotNull(number, title?.takeIf { it.isNotBlank() }).joinToString(" · ")
}

@Composable
private fun rememberDayLabel(date: LocalDate): String {
	val context = LocalContext.current

	return remember(date, context) {
		val today = LocalDate.now()
		when (date) {
			today -> context.getString(R.string.lbl_today)
			today.plusDays(1) -> context.getString(R.string.lbl_tomorrow)
			today.minusDays(1) -> context.getString(R.string.calendar_yesterday)
			else -> {
				val pattern = DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEdMMMM")
				date.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
			}
		}
	}
}
