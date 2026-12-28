package com.vibemusic.app.data.remote

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistImporterTest {

    @Test
    fun parsesUtf8BomExportifyCsvWithQuotedFields() {
        val csv = "\uFEFF\" Track Name \",\"Artist Name(s)\",\"Album\"\r\n" +
            "\"Song, With Comma\",\"5opka, MellSher\",\"Album 1\"\r\n" +
            "\"Track \"\"Two\"\"\",\"Artist X\",\"Album 2\""
        val parsed = PlaylistImporter().parseTextList(csv)
        assertEquals("Импорт из CSV", parsed.name)
        assertEquals(
            listOf("5opka, MellSher - Song, With Comma", "Artist X - Track \"Two\""),
            parsed.queries
        )
    }
}
