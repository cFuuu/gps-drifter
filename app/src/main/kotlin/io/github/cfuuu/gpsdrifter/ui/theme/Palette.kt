package io.github.cfuuu.gpsdrifter.ui.theme

/** One colour per role, as 0xRRGGBB. Plain numbers so the contrast tests need no Compose or Android. */
data class Palette(
    val primary: Int,
    val onPrimary: Int,
    val primaryContainer: Int,
    val onPrimaryContainer: Int,
    val secondary: Int,
    val secondaryContainer: Int,
    val onSecondaryContainer: Int,
    val background: Int,
    val surface: Int,
    val onSurface: Int,
    val onSurfaceVariant: Int,
    val surfaceContainerLowest: Int,
    val surfaceContainerLow: Int,
    val surfaceContainer: Int,
    val surfaceContainerHigh: Int,
    val surfaceContainerHighest: Int,
    val outline: Int,
    val outlineVariant: Int,
    val error: Int,
    val onError: Int,
)

/** Sky-blue palette. Light mode uses a deeper blue so text and buttons stay readable on white. */
object Palettes {
    val LIGHT = Palette(
        primary = 0x0369A1, onPrimary = 0xFFFFFF,
        primaryContainer = 0xD3ECFB, onPrimaryContainer = 0x0B3F5E,
        secondary = 0x3E6580, secondaryContainer = 0xD5E5F0, onSecondaryContainer = 0x17323F,
        background = 0xF6F9FC, surface = 0xFFFFFF,
        onSurface = 0x0F172A, onSurfaceVariant = 0x4B5A6A,
        surfaceContainerLowest = 0xFFFFFF, surfaceContainerLow = 0xF7FAFD, surfaceContainer = 0xF0F5FA,
        surfaceContainerHigh = 0xE9F0F7, surfaceContainerHighest = 0xE2EBF3,
        outline = 0x7B8A99, outlineVariant = 0xCBD5E1,
        error = 0xB3261C, onError = 0xFFFFFF,
    )

    val DARK = Palette(
        primary = 0x38BDF8, onPrimary = 0x00212F,
        primaryContainer = 0x123A4F, onPrimaryContainer = 0xBFE8FA,
        secondary = 0x8FB4CC, secondaryContainer = 0x1F3A4D, onSecondaryContainer = 0xD4E8F5,
        background = 0x0E1217, surface = 0x151A21,
        onSurface = 0xE6EDF3, onSurfaceVariant = 0xA9B6C3,
        surfaceContainerLowest = 0x0B0F14, surfaceContainerLow = 0x12171D, surfaceContainer = 0x181E26,
        surfaceContainerHigh = 0x1E252E, surfaceContainerHighest = 0x252D38,
        outline = 0x6B7B8A, outlineVariant = 0x33404D,
        error = 0xF2B8B5, onError = 0x601410,
    )
}
