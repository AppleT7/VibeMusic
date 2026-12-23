package com.vibemusic.app.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamCandidatePolicyTest {
    @Test
    fun detectsOnlyNonEmptyNQueryParameter() {
        assertTrue(StreamCandidatePolicy.hasNParam("https://rr1---sn.googlevideo.com/videoplayback?expire=1&n=abc123&sig=x"))
        assertTrue(StreamCandidatePolicy.hasNParam("https://rr1---sn.googlevideo.com/videoplayback?n=abc"))
        assertTrue(StreamCandidatePolicy.hasNParam("https://rr1---sn.googlevideo.com/videoplayback?n=abc#frag"))

        assertFalse(StreamCandidatePolicy.hasNParam("https://rr1---sn.googlevideo.com/videoplayback?expire=1&nn=abc"))
        assertFalse(StreamCandidatePolicy.hasNParam("https://rr1---sn.googlevideo.com/videoplayback?expire=1&n="))
        assertFalse(StreamCandidatePolicy.hasNParam("https://rr1---sn.googlevideo.com/n=abc/videoplayback?expire=1"))
        assertFalse(StreamCandidatePolicy.hasNParam("https://rr1---sn.googlevideo.com/videoplayback"))
    }

    @Test
    fun audioCandidateRequiresDirectM4aAndPenalizesNParam() {
        val mime = """audio/mp4; codecs="mp4a.40.2""""
        assertEquals(128_000, StreamCandidatePolicy.scoreAudioCandidate(mime, "https://rr.googlevideo.com/videoplayback?expire=1", 128_000))
        assertEquals(
            128_000 - 1_000_000,
            StreamCandidatePolicy.scoreAudioCandidate(mime, "https://rr.googlevideo.com/videoplayback?expire=1&n=abc", 128_000)
        )
        assertTrue(
            StreamCandidatePolicy.scoreAudioCandidate(mime, "https://rr.googlevideo.com/videoplayback?n=abc", 128_000)!! <
                StreamCandidatePolicy.scoreAudioCandidate(mime, "https://rr.googlevideo.com/videoplayback", 48_000)!!
        )
        assertNull(StreamCandidatePolicy.scoreAudioCandidate("""audio/webm; codecs="opus"""", "https://rr.googlevideo.com/a", 160_000))
        assertNull(StreamCandidatePolicy.scoreAudioCandidate("video/mp4", "https://rr.googlevideo.com/a", 128_000))
        assertNull(StreamCandidatePolicy.scoreAudioCandidate(mime, "/relative", 128_000))
    }

    @Test
    fun playbackAllowsWebmOpusButDownloadPolicyRemainsM4aOnly() {
        val opus = """audio/webm; codecs="opus""""
        val url = "https://rr.googlevideo.com/videoplayback?expire=1"

        assertNull(StreamCandidatePolicy.scoreAudioCandidate(opus, url, 160_000))
        assertEquals(160_000, StreamCandidatePolicy.scorePlaybackAudioCandidate(opus, url, 160_000))
        assertNull(StreamCandidatePolicy.scorePlaybackAudioCandidate("audio/mpeg", url, 160_000))
        assertNull(StreamCandidatePolicy.scorePlaybackAudioCandidate(opus, "/relative", 160_000))
    }

    @Test
    fun adaptiveVideoPrefersCompatibleMp4AndPenalizesNParam() {
        val avcMp4 = """video/mp4; codecs="avc1.4d401f""""
        val vp9Webm = """video/webm; codecs="vp9""""

        assertEquals(1920, StreamCandidatePolicy.scoreAdaptiveVideoCandidate(avcMp4, "https://rr.googlevideo.com/v", 720))
        assertEquals(1560, StreamCandidatePolicy.scoreAdaptiveVideoCandidate(avcMp4, "https://rr.googlevideo.com/v", 360))
        assertEquals(920, StreamCandidatePolicy.scoreAdaptiveVideoCandidate(vp9Webm, "https://rr.googlevideo.com/v", 720))
        assertTrue(
            StreamCandidatePolicy.scoreAdaptiveVideoCandidate(avcMp4, "https://rr.googlevideo.com/v?n=abc", 360)!! <
                StreamCandidatePolicy.scoreAdaptiveVideoCandidate(avcMp4, "https://rr.googlevideo.com/v", 240)!!
        )
        assertNull(StreamCandidatePolicy.scoreAdaptiveVideoCandidate(avcMp4, "https://rr.googlevideo.com/v", 1080))
        assertNull(StreamCandidatePolicy.scoreAdaptiveVideoCandidate(avcMp4, "https://rr.googlevideo.com/v", 144))
        assertNull(StreamCandidatePolicy.scoreAdaptiveVideoCandidate("audio/mp4", "https://rr.googlevideo.com/v", 360))
    }

    @Test
    fun muxedVideoCandidateRejectsHeightsAbove720AndPenalizesNParam() {
        val mime = "video/mp4"
        assertEquals(1220, StreamCandidatePolicy.scoreMuxedVideoCandidate(mime, "https://rr.googlevideo.com/v", 720))
        assertNull(StreamCandidatePolicy.scoreMuxedVideoCandidate(mime, "https://rr.googlevideo.com/v", 1080))
        assertTrue(
            StreamCandidatePolicy.scoreMuxedVideoCandidate(mime, "https://rr.googlevideo.com/v?n=abc", 720)!! <
                StreamCandidatePolicy.scoreMuxedVideoCandidate(mime, "https://rr.googlevideo.com/v", 144)!!
        )
    }

    @Test
    fun hlsDetectionCoversManifestAndPlaylistPaths() {
        assertTrue(StreamCandidatePolicy.isHlsUrl("https://rr.googlevideo.com/file/index.m3u8?x=1"))
        assertTrue(StreamCandidatePolicy.isHlsUrl("https://api-v2.soundcloud.com/playlist/abc"))
        assertFalse(StreamCandidatePolicy.isHlsUrl("https://rr.googlevideo.com/videoplayback?mime=audio%2Fmp4"))
    }
}
