package com.vibemusic.app.data.remote

import org.junit.Assert.assertEquals
import org.junit.Test

class StreamHttpConfigTest {
    @Test
    fun resolvesRegisteredUserAgentFirst() {
        val url = "https://rr1---sn-test.googlevideo.com/videoplayback?id=abc&c=IOS"
        val customUa = "CustomAgent/9.9"
        StreamHttpConfig.registerStreamUserAgent(url, customUa)
        assertEquals(customUa, StreamHttpConfig.userAgentForUrl(url))
    }

    @Test
    fun resolvesInnertubeClientFromGooglevideoQueryParam() {
        assertEquals(
            StreamHttpConfig.UA_IOS_PRODUCER,
            StreamHttpConfig.userAgentForUrl("https://rr1.googlevideo.com/videoplayback?itag=140&c=IOS_PRODUCER&sig=1")
        )
        assertEquals(
            StreamHttpConfig.UA_IOS,
            StreamHttpConfig.userAgentForUrl("https://rr1.googlevideo.com/videoplayback?c=IOS&itag=140")
        )
        assertEquals(
            StreamHttpConfig.UA_ANDROID_VR,
            StreamHttpConfig.userAgentForUrl("https://rr1.googlevideo.com/videoplayback?c=ANDROID_VR&itag=140")
        )
        assertEquals(
            StreamHttpConfig.UA_TVHTML5,
            StreamHttpConfig.userAgentForUrl("https://rr1.googlevideo.com/videoplayback?c=TVHTML5&itag=140")
        )
    }

    @Test
    fun fallsBackToDefaultUserAgentForNonGooglevideoOrUnknownUrls() {
        assertEquals(
            StreamHttpConfig.USER_AGENT,
            StreamHttpConfig.userAgentForUrl("https://cf-media.sndcdn.com/audio.mp3")
        )
        assertEquals(
            StreamHttpConfig.USER_AGENT,
            StreamHttpConfig.userAgentForUrl("https://rr1.googlevideo.com/videoplayback?itag=140")
        )
    }
}
