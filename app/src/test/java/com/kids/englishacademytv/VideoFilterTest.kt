package com.kids.englishacademytv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoFilterTest {
    @Test
    fun parsesYouTubeDurations() {
        assertEquals(45, MainActivity.parseDurationSeconds("PT45S"))
        assertEquals(180, MainActivity.parseDurationSeconds("PT3M"))
        assertEquals(185, MainActivity.parseDurationSeconds("PT3M5S"))
        assertEquals(3723, MainActivity.parseDurationSeconds("PT1H2M3S"))
        assertEquals(0, MainActivity.parseDurationSeconds(""))
    }

    @Test
    fun parsesChannelInputs() {
        assertEquals("@SuperSimpleSongs", MainActivity.extractHandle("https://youtube.com/@SuperSimpleSongs"))
        assertEquals("@CoComelon", MainActivity.extractHandle("@CoComelon"))
        assertEquals(
            "UCbCmjCuTUZos6Inko4u57UQ",
            MainActivity.extractChannelId("https://youtube.com/channel/UCbCmjCuTUZos6Inko4u57UQ")
        )
    }

    @Test
    fun shortsAreCompletelyDisabled() {
        assertFalse(MainActivity.isNonShort(45, "ABC song"))
        assertFalse(MainActivity.isNonShort(180, "ABC song"))
        assertFalse(MainActivity.isNonShort(600, "ABC song #shorts"))
        assertTrue(MainActivity.isNonShort(181, "ABC song"))
        assertTrue(MainActivity.isNonShort(600, "ABC song"))
    }
}
