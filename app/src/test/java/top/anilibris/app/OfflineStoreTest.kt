package top.anilibris.app

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import org.junit.Assert.*
import org.junit.Test
import top.anilibris.app.data.Episode
import top.anilibris.app.data.LocalizedTitle
import top.anilibris.app.data.Network
import top.anilibris.app.data.Release
import top.anilibris.app.download.OfflineEpisode
import top.anilibris.app.download.OfflineTitle

class OfflineStoreTest {
    /** Офлайн-запись должна переживать запись в JSON и чтение обратно, иначе офлайн-список пустой. */
    @Test fun offlineTitleSurvivesJsonRoundTrip() {
        val episode = Episode(id = "e1", ordinal = 1.0, hls720 = "https://example.test/720.m3u8")
        val title = OfflineTitle(7, Release(id = 7, name = LocalizedTitle(main = "Тест")), listOf(OfflineEpisode(episode, 720, "https://example.test/720.m3u8")))
        val text = Network.json.encodeToString(title)
        val back = Network.json.decodeFromString<OfflineTitle>(text)
        assertEquals(7, back.releaseId)
        assertEquals("Тест", back.release?.name?.main)
        val saved = back.episodes.single()
        assertEquals(1.0, saved.episode.ordinal, 0.0)
        assertEquals(720, saved.quality)
        assertEquals("https://example.test/720.m3u8", saved.url)
        assertFalse(saved.completed)
        val done = Network.json.decodeFromString<OfflineTitle>(Network.json.encodeToString(back.copy(episodes = listOf(saved.copy(completed = true)))))
        assertTrue(done.episodes.single().completed)
    }
}
