package app.lody.android.chat

import androidx.compose.ui.graphics.Color
import app.lody.android.designsystem.LodyDarkColors
import app.lody.android.designsystem.LodyLightColors
import app.lody.android.designsystem.LodyOpacity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PageFadeTest {
    @Test fun emptyWhenHeightNonPositive() {
        assertEquals(0, bottomFadeStops(0f, 20f, 60f, LodyLightColors.bgBase).size)
        assertEquals(0, bottomFadeStops(-10f, 20f, 60f, LodyDarkColors.bgBase).size)
    }

    @Test fun raisedCosineRampFadesOverFadeHeightAndHoldsMaxAlpha() {
        val stops = bottomFadeStops(heightPx = 100f, overlapPx = 20f, fadeHeightPx = 60f, base = LodyLightColors.bgBase)
        assertEquals(18, stops.size)

        // Starts transparent at the top of the overlap region.
        assertEquals(0f, stops.first().first, 1e-5f)
        assertEquals(0f, stops.first().second.alpha, 1e-5f)

        // Midpoint of the fade reaches half of maxAlpha (raised cosine at progress = 0.5;
        // Compose sRGB Color quantizes alpha to 8 bits, so tolerance is 1/255).
        val mid = stops[8]
        assertEquals(0.25f, mid.first, 1e-5f)
        assertEquals(LodyOpacity.bottomFade * 0.5f, mid.second.alpha, 1f / 255f)

        // End of fade (60 / (100 + 20) = 0.5) reaches maxAlpha and holds to 1f.
        val rampEnd = stops[16]
        assertEquals(0.5f, rampEnd.first, 1e-5f)
        assertEquals(LodyOpacity.bottomFade, rampEnd.second.alpha, 1f / 255f)
        assertEquals(1f, stops.last().first, 1e-5f)
        assertEquals(LodyOpacity.bottomFade, stops.last().second.alpha, 1f / 255f)
    }

    @Test fun clampsWhenTotalHeightShorterThanFadeHeight() {
        val stops = bottomFadeStops(heightPx = 30f, overlapPx = 10f, fadeHeightPx = 60f, base = LodyDarkColors.bgBase)
        assertEquals(17, stops.size)
        assertTrue(stops.all { (pos, _) -> pos in 0f..1f })
        assertEquals(0f, stops.first().first, 1e-5f)
        assertEquals(0f, stops.first().second.alpha, 1e-5f)
        assertEquals(1f, stops.last().first, 1e-5f)
        assertEquals(LodyOpacity.bottomFade, stops.last().second.alpha, 1f / 255f)
    }

    @Test fun preservesLightAndDarkBaseRgbChannels() {
        for (base in listOf(LodyLightColors.bgBase, LodyDarkColors.bgBase)) {
            val stops = bottomFadeStops(heightPx = 100f, overlapPx = 20f, fadeHeightPx = 60f, base = base)
            for ((_, color) in stops) {
                assertColorRgbEquals(base, color)
            }
        }
    }

    private fun assertColorRgbEquals(expected: Color, actual: Color) {
        assertEquals(expected.red, actual.red, 1e-4f)
        assertEquals(expected.green, actual.green, 1e-4f)
        assertEquals(expected.blue, actual.blue, 1e-4f)
    }
}
