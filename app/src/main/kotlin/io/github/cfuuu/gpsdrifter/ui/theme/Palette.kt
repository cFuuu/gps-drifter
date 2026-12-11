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
        primary = 0x4CC2FF, onPrimary = 0x00212F,
        primaryContainer = 0x0F5C8A, onPrimaryContainer = 0xE1F3FF,
        secondary = 0x7CC4F2, secondaryContainer = 0x1B4F73, onSecondaryContainer = 0xDDF1FF,
        background = 0x0D131B, surface = 0x131A24,
        onSurface = 0xE6EDF3, onSurfaceVariant = 0xB0BFCE,
        surfaceContainerLowest = 0x0A1017, surfaceContainerLow = 0x111821, surfaceContainer = 0x17202B,
        surfaceContainerHigh = 0x1D2937, surfaceContainerHighest = 0x263545,
        outline = 0x7F95A8, outlineVariant = 0x3B4C5C,
        error = 0xF2B8B5, onError = 0x601410,
    )
}
