package io.github.cfuuu.gpsdrifter

import io.github.cfuuu.gpsdrifter.ui.theme.Palette
import io.github.cfuuu.gpsdrifter.ui.theme.Palettes
import kotlin.math.pow
import org.junit.Assert.assertTrue
import org.junit.Test

/** Checks the colour pairs the UI actually draws against WCAG: 4.5:1 for text, 3:1 for borders and icons. */
class PaletteContrastTest {
    private fun channel(v: Int): Double {
        val s = v / 255.0
        return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
    }

    private fun luminance(rgb: Int) =
        0.2126 * channel(rgb shr 16 and 0xFF) + 0.7152 * channel(rgb shr 8 and 0xFF) + 0.0722 * channel(rgb and 0xFF)

    private fun contrast(a: Int, b: Int): Double {
        val (hi, lo) = luminance(a).coerceAtLeast(luminance(b)) to luminance(a).coerceAtMost(luminance(b))
        return (hi + 0.05) / (lo + 0.05)
    }

    private fun check(name: String, palette: Palette) {
        fun text(label: String, fg: Int, bg: Int) = assertTrue("$name $label = ${contrast(fg, bg)}", contrast(fg, bg) >= 4.5)
        fun ui(label: String, fg: Int, bg: Int) = assertTrue("$name $label = ${contrast(fg, bg)}", contrast(fg, bg) >= 3.0)
        with(palette) {
            text("button text", onPrimary, primary)
            text("primary text on surface", primary, surface)
            text("primary text on card", primary, surfaceContainer)
            text("primary text on high card", primary, surfaceContainerHigh)
            text("chip text", onPrimaryContainer, primaryContainer)
            text("nav selected", onSecondaryContainer, secondaryContainer)
            for ((label, bg) in listOf(
                "surface" to surface, "background" to background, "card" to surfaceContainer,
                "card high" to surfaceContainerHigh, "card highest" to surfaceContainerHighest,
            )) {
                text("body on $label", onSurface, bg)
                text("secondary text on $label", onSurfaceVariant, bg)
            }
            text("error text", error, surface)
            text("error button text", onError, error)
            ui("outline on surface", outline, surface)
            ui("outline on card", outline, surfaceContainer)
        }
    }

    @Test fun lightPaletteIsReadable() = check("light", Palettes.LIGHT)

    @Test fun darkPaletteIsReadable() = check("dark", Palettes.DARK)
}
