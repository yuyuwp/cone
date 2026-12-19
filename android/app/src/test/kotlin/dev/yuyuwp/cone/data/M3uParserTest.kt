package dev.yuyuwp.cone.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class M3uParserTest {

    @Test
    fun parsesStandardM3uWithMetadataAndHeaders() {
        val m3u = """
            #EXTM3U
            #EXTINF:-1 tvg-logo="https://example.com/logo.png" group-title="News;World" tvg-country="DE",DW News
            #EXTVLCOPT:http-referrer=https://www.dw.com
            #EXTVLCOPT:http-user-agent=ConeTest/1.0
            https://example.com/dw/master.m3u8
            #EXTINF:-1 group-title="Movies",Sample Movie
            https://example.com/movie.mp4|Referer=https://ref.test&User-Agent=KodiAgent
        """.trimIndent()

        val channels = M3uParser.parse(m3u, playlistId = "testpl")
        assertEquals(2, channels.size)

        val first = channels[0]
        assertEquals("DW News", first.name)
        assertEquals("News", first.group)
        assertEquals("https://example.com/logo.png", first.logo)
        assertEquals("DE", first.country)
        assertEquals("https://www.dw.com", first.referer)
        assertEquals("ConeTest/1.0", first.userAgent)
        assertTrue(first.isHls)

        val second = channels[1]
        assertEquals("Sample Movie", second.name)
        assertEquals("Movies", second.group)
        assertEquals("https://example.com/movie.mp4", second.url)
        assertEquals("https://ref.test", second.referer)
        assertEquals("KodiAgent", second.userAgent)
    }

    @Test
    fun exportsAndReparsesChannels() {
        val playlist = Playlist(
            id = "p1",
            name = "My List",
            channels = listOf(
                Channel(
                    id = "c1",
                    name = "Test Channel",
                    url = "https://stream.test/live.m3u8",
                    group = "Sports",
                    logo = "https://img.test/logo.png",
                ),
            ),
        )
        val exported = M3uParser.export(listOf(playlist))
        val reparsed = M3uParser.parse(exported, "p1")
        assertEquals(1, reparsed.size)
        assertEquals("Test Channel", reparsed[0].name)
        assertEquals("Sports", reparsed[0].group)
        assertEquals("https://stream.test/live.m3u8", reparsed[0].url)
    }
}
