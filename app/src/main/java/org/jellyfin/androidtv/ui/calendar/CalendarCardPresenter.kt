package org.jellyfin.androidtv.ui.calendar

import android.view.LayoutInflater
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import androidx.core.view.isVisible
import androidx.leanback.widget.Presenter
import org.jellyfin.androidtv.databinding.ViewCardCalendarBinding

/**
 * Card for a [CalendarEntry] in a home screen row: widescreen artwork with the day of release on top.
 */
class CalendarCardPresenter : Presenter() {
	private class CalendarCardViewHolder(val binding: ViewCardCalendarBinding) : ViewHolder(binding.root)

	override fun onCreateViewHolder(parent: ViewGroup): ViewHolder {
		val binding = ViewCardCalendarBinding.inflate(LayoutInflater.from(parent.context), parent, false)
		binding.imageContainer.outlineProvider = ViewOutlineProvider.BACKGROUND
		binding.imageContainer.clipToOutline = true
		return CalendarCardViewHolder(binding)
	}

	override fun onBindViewHolder(viewHolder: ViewHolder, item: Any?) {
		viewHolder as CalendarCardViewHolder
		val entry = item as? CalendarEntry ?: return
		val context = viewHolder.view.context

		with(viewHolder.binding) {
			image.load(
				url = entry.thumbUrl ?: entry.imageUrl,
				blurHash = entry.thumbBlurHash,
				aspectRatio = 16.0 / 9.0,
			)
			day.text = entry.formatRelease(context)
			title.text = entry.seriesName
			subtitle.text = entry.formatEpisode(context)
			// Upcoming episodes are obviously not aired yet, only show a status for released episodes
			status.isVisible = entry.status != CalendarStatus.UPCOMING
			status.text = entry.status.label(context)
		}
	}

	override fun onUnbindViewHolder(viewHolder: ViewHolder) {
		viewHolder as CalendarCardViewHolder
		viewHolder.binding.image.setImageDrawable(null)
	}
}
