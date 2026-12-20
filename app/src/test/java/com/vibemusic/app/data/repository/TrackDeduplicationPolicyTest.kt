package com.vibemusic.app.data.repository

import com.vibemusic.app.data.local.TrackSource
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackDeduplicationPolicyTest {
    @Test
    fun syncedRowsNeverParticipateInFuzzyMetadataMerges() {
        assertFalse(canFuzzyMergeByMetadata(TrackSource.SYNCED, TrackSource.DOWNLOADED))
        assertFalse(canFuzzyMergeByMetadata(TrackSource.DOWNLOADED, TrackSource.SYNCED))
        assertFalse(canFuzzyMergeByMetadata(TrackSource.SYNCED, TrackSource.LOCAL))
        assertFalse(canFuzzyMergeByMetadata(TrackSource.LOCAL, TrackSource.SYNCED))
        assertFalse(canFuzzyMergeByMetadata(TrackSource.SYNCED, TrackSource.SYNCED))
    }

    @Test
    fun localAndDownloadedRowsKeepExistingMetadataDeduplicationBehavior() {
        assertTrue(canFuzzyMergeByMetadata(TrackSource.LOCAL, TrackSource.LOCAL))
        assertTrue(canFuzzyMergeByMetadata(TrackSource.LOCAL, TrackSource.DOWNLOADED))
        assertTrue(canFuzzyMergeByMetadata(TrackSource.DOWNLOADED, TrackSource.LOCAL))
        assertTrue(canFuzzyMergeByMetadata(TrackSource.DOWNLOADED, TrackSource.DOWNLOADED))
    }
    @Test
    fun playableSourcesAlwaysOutrankSyncedMetadataForExactDuplicates() {
        assertTrue(deduplicationSourcePriority(TrackSource.LOCAL) > deduplicationSourcePriority(TrackSource.SYNCED))
        assertTrue(deduplicationSourcePriority(TrackSource.DOWNLOADED) > deduplicationSourcePriority(TrackSource.SYNCED))
        assertTrue(deduplicationSourcePriority(TrackSource.LOCAL) > deduplicationSourcePriority(TrackSource.DOWNLOADED))
    }

}
