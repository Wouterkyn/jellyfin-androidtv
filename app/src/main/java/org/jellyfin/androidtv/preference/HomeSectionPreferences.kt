package org.jellyfin.androidtv.preference

import android.content.Context
import org.jellyfin.androidtv.constant.HomeSectionType
import org.jellyfin.preference.enumPreference
import org.jellyfin.preference.store.SharedPreferenceStore

/**
 * Order of the home screen sections, stored on the device.
 *
 * The official app keeps these in the server's "usersettings" display preferences, which are shared with jellyfin-web
 * and the mobile apps. Those clients write their own (cached) copy back whenever they save a setting, which silently
 * reverts the layout chosen on the TV. Keeping the TV layout locally avoids that.
 */
class HomeSectionPreferences(context: Context) : SharedPreferenceStore(
	sharedPreferences = context.getSharedPreferences(SHARED_PREFERENCES_NAME, Context.MODE_PRIVATE)
) {
	companion object {
		const val SHARED_PREFERENCES_NAME = "home_sections"

		val homesection0 = enumPreference("homesection0", HomeSectionType.RESUME)
		val homesection1 = enumPreference("homesection1", HomeSectionType.NEXT_UP)
		val homesection2 = enumPreference("homesection2", HomeSectionType.CALENDAR_RELEASED)
		val homesection3 = enumPreference("homesection3", HomeSectionType.CALENDAR_COMING)
		val homesection4 = enumPreference("homesection4", HomeSectionType.LATEST_MEDIA)
		val homesection5 = enumPreference("homesection5", HomeSectionType.LIBRARY_TILES_SMALL)
		val homesection6 = enumPreference("homesection6", HomeSectionType.RESUME_AUDIO)
		val homesection7 = enumPreference("homesection7", HomeSectionType.RESUME_BOOK)
		val homesection8 = enumPreference("homesection8", HomeSectionType.LIVE_TV)
		val homesection9 = enumPreference("homesection9", HomeSectionType.NONE)
	}

	val homesections = listOf(
		homesection0,
		homesection1,
		homesection2,
		homesection3,
		homesection4,
		homesection5,
		homesection6,
		homesection7,
		homesection8,
		homesection9,
	)

	val activeHomesections
		get() = homesections
			.map(::get)
			.filterNot { it == HomeSectionType.NONE }
}
