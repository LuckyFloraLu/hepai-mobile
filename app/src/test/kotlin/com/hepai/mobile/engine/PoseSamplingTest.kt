package com.hepai.mobile.engine

import com.hepai.mobile.media.MediaRole
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class PoseSamplingTest {
  @Test fun originalGridUsesFileClockAndSkipsMissedSlots() {
    val grid = PoseFrameGrid(327, 1100, 10, null)
    val times = mutableListOf<Long>()
    for (t in listOf(331L, 398L, 402L, 498L, 730L, 802L, 899L, 1000L, 1100L)) {
      grid.accept(t) { times += it }
    }
    assertEquals(listOf(402L, 730L, 802L, 1000L), times)
    grid.verifyComplete()
  }

  @Test fun shortTailMayBeShortenedButLargeGapsStillFallBack() {
    val shortTail = PoseFrameGrid(0, 1000, 10, null)
    for (t in 100L..800L step 100L) shortTail.accept(t) { }
    assertEquals(900L, shortTail.nextMs)
    assertThrows(IllegalStateException::class.java) { shortTail.verifyComplete() }
    shortTail.verifyComplete(tailToleranceMs = 250L, minimumFrames = 5)

    val largeGap = PoseFrameGrid(0, 1000, 10, null)
    for (t in 100L..500L step 100L) largeGap.accept(t) { }
    assertThrows(IllegalStateException::class.java) {
      largeGap.verifyComplete(tailToleranceMs = 250L, minimumFrames = 5)
    }

    val tooFew = PoseFrameGrid(0, 500, 10, null)
    for (t in 100L..300L step 100L) tooFew.accept(t) { }
    assertThrows(IllegalStateException::class.java) {
      tooFew.verifyComplete(tailToleranceMs = 250L, minimumFrames = 5)
    }
  }

  @Test fun slowPracticeCanReuseOnePresentationForSeveralDistinctGuideTimes() {
    val samples = LinearAlignment(5000, 6000, 100, 600).samples(10, true)
    val grid = PoseFrameGrid(100, 600, 10, samples)
    val times = mutableListOf<Long>()
    for (t in 100L..500L step 100L) grid.accept(t) { times += it }
    assertThrows(IllegalStateException::class.java) { grid.verifyComplete() }
    grid.accept(550) { times += it }
    grid.verifyComplete()
    assertEquals(samples.map { it.clockMs }, times)
  }

  @Test fun reuseIsIndependentByTrackAndRequiresTheEntireSampleClock() = runBlocking {
    val cache = PoseCache()
    val guide = MediaRole.Reference
    val take = MediaRole.Practice
    val initial = LinearAlignment(0, 1000, 0, 1500)
    val trimmed = initial.copy(practiceEndMs = 1200)
    fun key(plan: LinearAlignment, role: MediaRole) = PoseKey(
      role.name, 0, if (role == guide) plan.referenceEndMs else plan.practiceEndMs,
      10, plan.samples(10, role == take),
    )
    suspend fun read(role: MediaRole, key: PoseKey) = cache.getOrExtract(role, key) {
      PoseSequenceData(doubleArrayOf(0.0), FloatArray(198), 16, 16)
    }
    val ref = read(guide, key(initial, guide))
    val original = read(take, key(initial, take))
    assertSame(ref, read(guide, key(trimmed, guide)))
    assertSame(original, read(take, key(initial, take)))
    val cut = read(take, key(trimmed, take))
    assertNotSame(original, cut)
    val shifted = trimmed.copy(referenceStartMs = 500, referenceEndMs = 1500)
    assertNotSame(cut, read(take, key(shifted, take)))
    val first = key(initial, guide)
    val normal = read(guide, first.copy(samples = null))
    assertNotSame(ref, normal)
    assertNotSame(normal, read(guide, first.copy(samples = null, fps = 15)))
    val other = read(guide, first.copy(uri = "new"))
    assertNotSame(ref, other)
    cache.invalidate(guide)
    assertNotSame(other, read(guide, first.copy(uri = "new")))
  }

  @Test fun failedExtractionDoesNotPoisonTheCache() = runBlocking {
    val cache = PoseCache()
    val key = PoseKey("source", 0, 1000, 10, null)
    val role = MediaRole.Reference
    val failure = runCatching { cache.getOrExtract(role, key) { error("incomplete") } }
    assertTrue(failure.isFailure)
    val complete = PoseSequenceData(doubleArrayOf(0.0), FloatArray(198), 16, 16)
    assertSame(complete, cache.getOrExtract(role, key) { complete })
    assertSame(complete, cache.getOrExtract(role, key) { error("unexpected miss") })
  }
}
