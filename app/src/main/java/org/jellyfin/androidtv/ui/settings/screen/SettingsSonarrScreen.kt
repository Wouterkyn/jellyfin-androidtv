package org.jellyfin.androidtv.ui.settings.screen

import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.data.sonarr.SonarrClient
import org.jellyfin.androidtv.data.sonarr.SonarrException
import org.jellyfin.androidtv.preference.UserPreferences
import org.jellyfin.androidtv.ui.base.JellyfinTheme
import org.jellyfin.androidtv.ui.base.LocalTextStyle
import org.jellyfin.androidtv.ui.base.ProvideTextStyle
import org.jellyfin.androidtv.ui.base.Text
import org.jellyfin.androidtv.ui.base.list.ListButton
import org.jellyfin.androidtv.ui.base.list.ListMessage
import org.jellyfin.androidtv.ui.base.list.ListSection
import org.jellyfin.androidtv.ui.navigation.focus.focusKey
import org.jellyfin.androidtv.ui.settings.compat.rememberPreference
import org.jellyfin.androidtv.ui.settings.composable.SettingsColumn
import org.koin.compose.koinInject

@Composable
fun SettingsSonarrScreen() {
	val userPreferences = koinInject<UserPreferences>()
	var url by rememberPreference(userPreferences, UserPreferences.sonarrUrl)
	var apiKey by rememberPreference(userPreferences, UserPreferences.sonarrApiKey)
	var testResult by remember { mutableStateOf<String?>(null) }
	val coroutineScope = rememberCoroutineScope()

	val testingText = stringResource(R.string.pref_sonarr_testing)
	val missingText = stringResource(R.string.pref_sonarr_test_missing)
	val successText = stringResource(R.string.pref_sonarr_test_success)
	val failedText = stringResource(R.string.pref_sonarr_test_failed)

	SettingsColumn {
		item {
			ListSection(
				overlineContent = { Text(stringResource(R.string.settings).uppercase()) },
				headingContent = { Text(stringResource(R.string.pref_sonarr)) },
			)
		}

		item {
			ListMessage {
				Text(stringResource(R.string.pref_sonarr_description))
			}
		}

		item {
			SettingsTextInput(
				label = stringResource(R.string.pref_sonarr_url),
				value = url,
				displayValue = url.ifBlank { stringResource(R.string.pref_sonarr_not_set) },
				placeholder = "http://192.168.1.10:8989",
				keyboardType = KeyboardType.Uri,
				onValueChange = {
					url = it.trim()
					testResult = null
				},
				focusKey = "sonarr_url",
			)
		}

		item {
			SettingsTextInput(
				label = stringResource(R.string.pref_sonarr_api_key),
				value = apiKey,
				// Only show the start of the key so it isn't readable from across the room
				displayValue = if (apiKey.isBlank()) stringResource(R.string.pref_sonarr_not_set) else apiKey.take(4) + "••••••••",
				placeholder = "",
				keyboardType = KeyboardType.Password,
				onValueChange = {
					apiKey = it.trim()
					testResult = null
				},
				focusKey = "sonarr_api_key",
			)
		}

		item {
			val result = testResult
			ListButton(
				headingContent = { Text(stringResource(R.string.pref_sonarr_test)) },
				captionContent = if (result != null) {
					{ Text(result) }
				} else {
					null
				},
				onClick = {
					if (url.isBlank() || apiKey.isBlank()) {
						testResult = missingText
					} else {
						testResult = testingText
						coroutineScope.launch {
							testResult = try {
								val status = SonarrClient(url, apiKey).getSystemStatus()
								successText.format(status.version.orEmpty())
							} catch (err: SonarrException) {
								failedText.format(err.message.orEmpty())
							}
						}
					}
				},
				modifier = Modifier.focusKey("sonarr_test"),
			)
		}

		if (url.isNotBlank() || apiKey.isNotBlank()) {
			item {
				ListButton(
					headingContent = { Text(stringResource(R.string.pref_sonarr_remove)) },
					onClick = {
						url = ""
						apiKey = ""
						testResult = null
					},
					modifier = Modifier.focusKey("sonarr_remove"),
				)
			}
		}
	}
}

/**
 * A list item showing a text value that turns into a text field when clicked. The keyboard only opens once the user
 * chooses to edit, instead of whenever the item is focused while scrolling through the list.
 */
@Composable
private fun SettingsTextInput(
	label: String,
	value: String,
	displayValue: String,
	placeholder: String,
	keyboardType: KeyboardType,
	onValueChange: (String) -> Unit,
	focusKey: String,
) {
	var editing by remember { mutableStateOf(false) }

	if (!editing) {
		ListButton(
			headingContent = { Text(label) },
			captionContent = { Text(displayValue) },
			onClick = { editing = true },
			modifier = Modifier.focusKey(focusKey),
		)
	} else {
		val focusRequester = remember { FocusRequester() }
		val interactionSource = remember { MutableInteractionSource() }
		val focused by interactionSource.collectIsFocusedAsState()
		var text by remember { mutableStateOf(value) }
		var hadFocus by remember { mutableStateOf(false) }

		LaunchedEffect(Unit) {
			withFrameNanos { }
			runCatching { focusRequester.requestFocus() }
		}

		val color = if (focused) JellyfinTheme.colorScheme.inputFocused else JellyfinTheme.colorScheme.input
		val textColor = if (focused) JellyfinTheme.colorScheme.onInputFocused else JellyfinTheme.colorScheme.onInput

		Column(
			verticalArrangement = Arrangement.spacedBy(6.dp),
			modifier = Modifier
				.fillMaxWidth()
				.padding(horizontal = 12.dp, vertical = 6.dp),
		) {
			Text(label, color = JellyfinTheme.colorScheme.listHeadline)

			ProvideTextStyle(LocalTextStyle.current.copy(color = textColor, fontSize = 16.sp)) {
				BasicTextField(
					value = text,
					onValueChange = {
						text = it
						onValueChange(it)
					},
					singleLine = true,
					interactionSource = interactionSource,
					keyboardOptions = KeyboardOptions.Default.copy(
						keyboardType = keyboardType,
						imeAction = ImeAction.Done,
						autoCorrectEnabled = false,
						showKeyboardOnFocus = true,
					),
					keyboardActions = KeyboardActions(onDone = { editing = false }),
					textStyle = LocalTextStyle.current,
					cursorBrush = SolidColor(textColor),
					decorationBox = { innerTextField ->
						Box(
							modifier = Modifier
								.fillMaxWidth()
								.border(2.dp, color, RoundedCornerShape(12.dp))
								.padding(12.dp),
						) {
							if (text.isEmpty() && placeholder.isNotEmpty()) {
								Text(placeholder, color = JellyfinTheme.colorScheme.listCaption)
							}
							innerTextField()
						}
					},
					modifier = Modifier
						.fillMaxWidth()
						.focusRequester(focusRequester)
						.onFocusChanged { state ->
							// Leave edit mode when focus moves away from the field
							if (state.isFocused) hadFocus = true
							else if (hadFocus) editing = false
						},
				)
			}
		}
	}
}
