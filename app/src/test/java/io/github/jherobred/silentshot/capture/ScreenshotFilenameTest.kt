package io.github.jherobred.silentshot.capture

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

class ScreenshotFilenameTest {

    @Test
    fun formatsTimestampedPngAndDeduplicatesSameMillisecondCalls() {
        val utcEpochMillis = ZonedDateTime.of(
            2026,
            12,
            9,
            3,
            9,
            29,
            45_000_000,
            ZoneOffset.UTC
        ).toInstant().toEpochMilli()

        val utcGenerator = ScreenshotFilenameGenerator(ZoneOffset.UTC)
        assertEquals("Screenshot_20261209_030929_045.png", utcGenerator.next(utcEpochMillis))
        assertEquals("Screenshot_20261209_030929_045_1.png", utcGenerator.next(utcEpochMillis))
        assertEquals("Screenshot_20261209_030929_045_2.png", utcGenerator.next(utcEpochMillis))

        // Advancing timestamp resets the duplicate suffix counter
        assertEquals("Screenshot_20261209_030929_046.png", utcGenerator.next(utcEpochMillis + 1))
        assertEquals("Screenshot_20261209_030929_046_1.png", utcGenerator.next(utcEpochMillis + 1))

        // Respects supplied ZoneId (+08:00)
        val manilaGenerator = ScreenshotFilenameGenerator(ZoneId.of("Asia/Manila"))
        assertEquals("Screenshot_20261209_110929_045.png", manilaGenerator.next(utcEpochMillis))
    }

    @Test
    fun mapsStandardAccessibilityScreenshotErrorCodes() {
        assertEquals("Internal screenshot error", CaptureErrorMapper.describe(1))
        assertEquals("Accessibility screenshot permission missing", CaptureErrorMapper.describe(2))
        assertEquals("Screenshot cooldown active, wait a moment", CaptureErrorMapper.describe(3))
        assertEquals("Display unavailable for capture", CaptureErrorMapper.describe(4))
        assertEquals("Window unavailable for capture", CaptureErrorMapper.describe(5))
        assertEquals("Blocked by secure screen (FLAG_SECURE)", CaptureErrorMapper.describe(6))
        assertEquals("Screenshot failed (code 0)", CaptureErrorMapper.describe(0))
        assertEquals("Screenshot failed (code 99)", CaptureErrorMapper.describe(99))
    }
}
