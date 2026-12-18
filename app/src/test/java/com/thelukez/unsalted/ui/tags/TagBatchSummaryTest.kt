package com.thelukez.unsalted.ui.tags

import com.thelukez.unsalted.data.tags.TagBatchState
import com.thelukez.unsalted.data.tags.TagFileProblem
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TagBatchSummaryTest {
    /** Owner change: a clean result is a self-dismissing toast; problems keep the dialog. */
    @Test fun cleanBatchNeedsNoDialog() {
        assertFalse(TagBatchState.Finished(2, emptyList()).needsSummaryDialog)
    }

    @Test fun batchWithProblemsKeepsTheDialog() {
        assertTrue(TagBatchState.Finished(1, listOf(TagFileProblem("a.flac", "failed"))).needsSummaryDialog)
        assertTrue(TagBatchState.Finished(0, listOf(TagFileProblem("a.flac", "failed"))).needsSummaryDialog)
    }
}
