package io.github.jherobred.silentshot.capture

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Formats timestamped PNG screenshot filenames and deduplicates same-millisecond captures.
 */
class ScreenshotFilenameGenerator(private val zoneId: ZoneId = ZoneId.systemDefault()) {
    private var hasLastTimestamp = false
    private var lastEpochMillis: Long = 0L
    private var sameMilliCount: Int = 0

    @Synchronized
    fun next(epochMillis: Long): String {
        val suffix = if (hasLastTimestamp && epochMillis == lastEpochMillis) {
            sameMilliCount += 1
            "_$sameMilliCount"
        } else {
            hasLastTimestamp = true
            lastEpochMillis = epochMillis
            sameMilliCount = 0
            ""
        }
        val timestamp = FORMATTER.format(Instant.ofEpochMilli(epochMillis).atZone(zoneId))
        return "Screenshot_${timestamp}${suffix}.png"
    }

    private companion object {
        val FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS", Locale.ROOT)
    }
}
