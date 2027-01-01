package com.hepai.mobile.media

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaFormattingTest {
  @Test
  fun preciseTimeFormatsTenths() {
    assertEquals("00:00.0", formatPreciseTime(0L))
    assertEquals("00:05.7", formatPreciseTime(5_700L))
    assertEquals("01:02.3", formatPreciseTime(62_300L))
  }

  @Test
  fun preciseTimeClampsNegativeToZero() {
    assertEquals("00:00.0", formatPreciseTime(-100L))
  }

  @Test
  fun secondsUsesOneDecimal() {
    assertEquals("20.0", formatSeconds(20_000L))
    assertEquals("0.0", formatSeconds(0L))
  }

  @Test
  fun coarseDurationShowsMinutesAndSeconds() {
    assertEquals("00:20", formatDuration(20_000L))
    assertEquals("--:--", formatDuration(0L))
  }

  @Test
  fun playbackClockKeepsOneTenthAndDropsLeadingMinuteZero() {
    assertEquals("0:06.2", formatPlaybackTime(6_250L))
    assertEquals("0:00.0", formatPlaybackTime(0L))
    assertEquals("12:03.4", formatPlaybackTime(723_450L))
    assertEquals("0:00.0", formatPlaybackTime(-100L))
  }
}
