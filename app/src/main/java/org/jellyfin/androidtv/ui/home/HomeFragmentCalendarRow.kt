package org.jellyfin.androidtv.ui.home

import android.content.Context
import androidx.leanback.widget.HeaderItem
import androidx.leanback.widget.ListRow
import androidx.leanback.widget.Row
import androidx.lifecycle.LifecycleCoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.launch
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.ui.calendar.CalendarCardPresenter
import org.jellyfin.androidtv.ui.calendar.CalendarEntry
import org.jellyfin.androidtv.ui.calendar.CalendarState
import org.jellyfin.androidtv.ui.presentation.CardPresenter
import org.jellyfin.androidtv.ui.presentation.MutableObjectAdapter

/**
 * Home row with episodes released this week, or coming out this week, from the episode calendar.
 */
class HomeFragmentCalendarRow(
	private val type: Type,
	private val calendar: Deferred<CalendarState.Loaded?>,
	private val lifecycleScope: LifecycleCoroutineScope,
) : HomeFragmentRow {
	enum class Type {
		RELEASED,
		COMING,
	}

	override fun addToRowsAdapter(context: Context, cardPresenter: CardPresenter, rowsAdapter: MutableObjectAdapter<Row>) {
		val adapter = MutableObjectAdapter<CalendarEntry>(CalendarCardPresenter())
		val title = when (type) {
			Type.RELEASED -> R.string.home_section_released_this_week
			Type.COMING -> R.string.home_section_coming_this_week
		}
		val row = ListRow(HeaderItem(context.getString(title)), adapter)
		rowsAdapter.add(row)

		lifecycleScope.launch {
			val result = calendar.await()
			val entries = when (type) {
				// Newest first
				Type.RELEASED -> result?.recentlyAired?.flatMap { it.entries }
				// Soonest first
				Type.COMING -> result?.comingUp?.flatMap { it.entries }
			}.orEmpty()

			if (entries.isEmpty()) rowsAdapter.remove(row)
			else adapter.replaceAll(entries)
		}
	}
}
