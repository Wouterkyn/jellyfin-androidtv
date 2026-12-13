package org.jellyfin.androidtv.ui.calendar

import android.content.Context
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.util.getTimeFormatter
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Day name for a date close to today: "Today", "Yesterday", "Tomorrow", or the weekday ("Thursday").
 * Dates further away fall back to a short date ("8 Dec").
 */
fun formatCalendarDay(context: Context, date: LocalDate, today: LocalDate = LocalDate.now()): String {
	val days = ChronoUnit.DAYS.between(today, date)
	return when {
		days == 0L -> context.getString(R.string.lbl_today)
		days == 1L -> context.getString(R.string.lbl_tomorrow)
		days == -1L -> context.getString(R.string.calendar_yesterday)
		days in -6L..6L -> date.format(DateTimeFormatter.ofPattern("EEEE", Locale.getDefault()))
			.replaceFirstChar { it.titlecase(Locale.getDefault()) }

		else -> date.format(DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()))
	}
}

/**
 * Day of release with the air time when known: "Thursday · 21:00".
 */
fun CalendarEntry.formatRelease(context: Context): String = listOfNotNull(
	formatCalendarDay(context, date),
	time?.let { context.getTimeFormatter().format(it) },
).joinToString(" · ")

/**
 * "S1E5 · Episode name"
 */
fun CalendarEntry.formatEpisode(context: Context): String {
	val number = when {
		seasonNumber == 0 -> context.getString(R.string.calendar_special)
		seasonNumber != null && episodeNumber != null -> "S${seasonNumber}E${episodeNumber}"
		episodeNumber != null -> "E${episodeNumber}"
		else -> null
	}

	return listOfNotNull(number, title?.takeIf { it.isNotBlank() }).joinToString(" · ")
}

fun CalendarStatus.label(context: Context): String = context.getString(
	when (this) {
		CalendarStatus.WATCHED -> R.string.calendar_watched
		CalendarStatus.AVAILABLE -> R.string.calendar_ready_to_watch
		CalendarStatus.DOWNLOADED -> R.string.calendar_downloaded
		CalendarStatus.MISSING -> R.string.calendar_missing
		CalendarStatus.UPCOMING -> R.string.calendar_not_aired
	}
)
