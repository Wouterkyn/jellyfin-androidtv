package org.jellyfin.androidtv.ui.base

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import org.jellyfin.design.Tokens

fun colorScheme(): ColorScheme = ColorScheme(
	background = Tokens.Color.colorGrey975,
	onBackground = Tokens.Color.colorBluegrey25,
	button = Color(0xB3747474),
	onButton = Color(0xFFDDDDDD),
	buttonFocused = Color(0xE6CCCCCC),
	onButtonFocused = Color(0xFF444444),
	buttonDisabled = Color(0x33747474),
	onButtonDisabled = Color(0xFF686868),
	buttonActive = Color(0x4DCCCCCC),
	onButtonActive = Color(0xFFDDDDDD),
	input = Color(0xB3747474),
	onInput = Color(0xE6CCCCCC),
	inputFocused = Color(0xE6CCCCCC),
	onInputFocused = Color(0xFFDDDDDD),
	selectionControl = Color(0xB3747474),
	onSelectionControl = Tokens.Color.colorBluegrey25,
	selectionControlActive = Tokens.Color.colorCyan500,
	rangeControlBackground = Tokens.Color.colorBluegrey700,
	rangeControlFill = Tokens.Color.colorCyan500,
	rangeControlKnob = Tokens.Color.colorBluegrey100,
	seekbarBuffer = Tokens.Color.colorBluegrey300,
	recording = Tokens.Color.colorRed300,
	onRecording = Tokens.Color.colorRed25,
	badge = Tokens.Color.colorCyan500,
	onBadge = Tokens.Color.colorBluegrey100,
	listHeader = Tokens.Color.colorGrey50,
	listOverline = Tokens.Color.colorGrey500,
	listHeadline = Tokens.Color.colorGrey25,
	listCaption = Tokens.Color.colorGrey200,
	listButton = Color.Transparent,
	listButtonFocused = Tokens.Color.colorBluegrey800,
	surface = Tokens.Color.colorBluegrey900,
	scrim = Tokens.Color.colorBlack.copy(alpha = 0.67f),
)

@Immutable
data class ColorScheme(
	val background: Color,
	val onBackground: Color,

	val button: Color,
	val onButton: Color,
	val buttonFocused: Color,
	val onButtonFocused: Color,
	val buttonDisabled: Color,
	val onButtonDisabled: Color,
	val buttonActive: Color,
	val onButtonActive: Color,

	val input: Color,
	val onInput: Color,
	val inputFocused: Color,
	val onInputFocused: Color,

	val selectionControl: Color,
	val onSelectionControl: Color,
	val selectionControlActive: Color,

	val rangeControlBackground: Color,
	val rangeControlFill: Color,
	val rangeControlKnob: Color,
	val seekbarBuffer: Color,

	val recording: Color,
	val onRecording: Color,

	val badge: Color,
	val onBadge: Color,

	val listHeader: Color,
	val listOverline: Color,
	val listHeadline: Color,
	val listCaption: Color,
	val listButton: Color,
	val listButtonFocused: Color,

	val surface: Color,
	val scrim: Color,
)

/**
 * Color scheme inspired by AumGupta's Abyss CSS theme for Jellyfin Web: near-black surfaces, frosted
 * grey panels and an off-white (#F5F5F7) accent instead of the usual Jellyfin blue.
 */
fun abyssColorScheme(): ColorScheme = ColorScheme(
	background = Color(0xFF0A0A0B),
	onBackground = Color(0xFFF5F5F7),
	button = Color(0x33F5F5F7),
	onButton = Color(0xFFF5F5F7),
	buttonFocused = Color(0xFFF5F5F7),
	onButtonFocused = Color(0xFF121212),
	buttonDisabled = Color(0x14F5F5F7),
	onButtonDisabled = Color(0xFF6E6E73),
	buttonActive = Color(0x59F5F5F7),
	onButtonActive = Color(0xFFF5F5F7),
	input = Color(0x33F5F5F7),
	onInput = Color(0xFFF5F5F7),
	inputFocused = Color(0xFFF5F5F7),
	onInputFocused = Color(0xFF121212),
	selectionControl = Color(0x80F5F5F7),
	onSelectionControl = Color(0xFF121212),
	selectionControlActive = Color(0xFFF5F5F7),
	rangeControlBackground = Color(0x33F5F5F7),
	rangeControlFill = Color(0xFFF5F5F7),
	rangeControlKnob = Color(0xFFFFFFFF),
	seekbarBuffer = Color(0x66F5F5F7),
	recording = Color(0xFFF92672),
	onRecording = Color(0xFFFFFFFF),
	badge = Color(0xCCF5F5F7),
	onBadge = Color(0xFF121212),
	listHeader = Color(0xFFF5F5F7),
	listOverline = Color(0xFF8E8E93),
	listHeadline = Color(0xFFF5F5F7),
	listCaption = Color(0xFFAEAEB2),
	listButton = Color.Transparent,
	listButtonFocused = Color(0x33F5F5F7),
	surface = Color(0xFF161618),
	scrim = Color(0xFF000000).copy(alpha = 0.75f),
)

/**
 * The color scheme for the currently applied app theme. Set by `applyTheme()` before any content is created, and
 * used when no [LocalColorScheme] is provided further up the composition.
 */
object ActiveColorScheme {
	var current: ColorScheme = colorScheme()
}

val LocalColorScheme = staticCompositionLocalOf<ColorScheme?> { null }
