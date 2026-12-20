package com.vibemusic.app.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CommunityPlayCountPolicyTest {
    @Test
    fun onlyLocalCommunityQueueMarkersResolveToDatabaseIds() {
        assertEquals(42L, communityLocalIdFromPlaybackRemoteId("community_42"))
        assertEquals(987654321L, communityLocalIdFromPlaybackRemoteId("community_987654321"))
        assertNull(communityLocalIdFromPlaybackRemoteId(null))
        assertNull(communityLocalIdFromPlaybackRemoteId(""))
        assertNull(communityLocalIdFromPlaybackRemoteId("42"))
        assertNull(communityLocalIdFromPlaybackRemoteId("itunes_42"))
        assertNull(communityLocalIdFromPlaybackRemoteId("community_unknown"))
        assertNull(communityLocalIdFromPlaybackRemoteId("community_0"))
        assertNull(communityLocalIdFromPlaybackRemoteId("community_-42"))
    }
}
