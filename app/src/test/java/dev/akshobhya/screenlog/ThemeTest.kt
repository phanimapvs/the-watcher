package dev.akshobhya.screenlog

import dev.akshobhya.screenlog.ui.*
import org.junit.Assert.*
import org.junit.Test

class ThemeTest {
    @Test fun everyThemeIsReadable() = ThemeName.entries.forEach { t ->
        val p = paletteFor(t)
        listOf(p.accent to p.soft, p.ink to p.accent, p.dim to p.surf, p.accent to p.surf, p.accent to p.bg, p.dim to p.bg)
            .forEach { (a, b) -> assertTrue("$t ${contrast(a, b)}", contrast(a, b) >= 4.5) }
    }
    @Test fun tealIsTheMockup() = assertEquals(TEAL, paletteFor(ThemeName.Teal))
}
