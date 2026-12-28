package com.hepai.mobile.ui.import

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportDraftTest {
  @Test
  fun readinessExplainsWhichSlotIsStillMissing() {
    assertEquals(ImportReadiness.MissingBoth, importReadiness(false, false, busy = false))
    assertEquals(ImportReadiness.MissingReference, importReadiness(false, true, busy = false))
    assertEquals(ImportReadiness.MissingPractice, importReadiness(true, false, busy = false))
    assertEquals(ImportReadiness.Ready, importReadiness(true, true, busy = false))
    assertEquals(ImportReadiness.Loading, importReadiness(true, true, busy = true))
  }

  @Test
  fun emptyAndLoadingDraftCannotConfirmOrClaimMedia() {
    val empty = ImportDraft()
    val loading = ImportDraft(reference = ImportSlotState(isLoading = true))

    assertFalse(empty.isComplete)
    assertFalse(empty.isBusy)
    assertTrue(empty.readiness == ImportReadiness.MissingBoth)
    assertTrue(loading.isBusy)
    assertTrue(loading.readiness == ImportReadiness.Loading)
  }

  @Test
  fun onlyAChangedVideoCountsAsACommittedMediaChange() {
    assertFalse(mediaChanged("content://ref", "content://practice", "content://ref", "content://practice"))
    assertTrue(mediaChanged("content://ref", "content://practice", "content://other", "content://practice"))
    assertTrue(mediaChanged("content://ref", "content://practice", "content://ref", "content://other"))
    assertTrue(mediaChanged(null, null, "content://ref", null))
    assertFalse(mediaChanged(null, null, null, null))
  }
}
