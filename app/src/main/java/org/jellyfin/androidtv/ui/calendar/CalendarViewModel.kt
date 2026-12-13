package org.jellyfin.androidtv.ui.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.jellyfin.sdk.api.client.exception.ApiClientException
import timber.log.Timber

class CalendarViewModel(
	private val calendarRepository: CalendarRepository,
) : ViewModel() {
	private val _state = MutableStateFlow<CalendarState>(CalendarState.Loading)
	val state: StateFlow<CalendarState> = _state.asStateFlow()

	init {
		reload()
	}

	fun reload() {
		_state.value = CalendarState.Loading

		viewModelScope.launch {
			_state.value = try {
				calendarRepository.load()
			} catch (err: ApiClientException) {
				Timber.e(err, "Failed to load episode calendar")
				CalendarState.Error
			}
		}
	}
}
