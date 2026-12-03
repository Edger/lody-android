package app.lody.android.chat

import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** The usage panel's token detail follows iOS's compact number notation. */
@RunWith(AndroidJUnit4::class)
class SessionUsageFormatTest {
    @Test
    fun formatsTokenCountsWithLocaleCompactUnits() {
        assertEquals("18万", formatUsageTokens(175_358.0, Locale.SIMPLIFIED_CHINESE))
        assertEquals("105万", formatUsageTokens(1_048_576.0, Locale.SIMPLIFIED_CHINESE))
        assertEquals("1.3万", formatUsageTokens(12_600.0, Locale.SIMPLIFIED_CHINESE))
        assertEquals("175K", formatUsageTokens(175_358.0, Locale.US))
        assertEquals("1M", formatUsageTokens(1_048_576.0, Locale.US))
        assertEquals("105萬", formatUsageTokens(1_048_576.0, Locale.TRADITIONAL_CHINESE))
        assertEquals("1.3万", formatUsageTokens(12_600.0, Locale.JAPANESE))
    }
}
