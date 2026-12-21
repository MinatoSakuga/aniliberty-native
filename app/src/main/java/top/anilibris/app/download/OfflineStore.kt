package top.anilibris.app.download

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import top.anilibris.app.data.Episode
import top.anilibris.app.data.Network
import top.anilibris.app.data.Release
import java.io.File

/** Серия, которую скачали: сама серия, качество и адрес потока (он же ключ кэша загрузок). */
@Serializable data class OfflineEpisode(val episode: Episode, val quality: Int, val url: String)

/** Тайтл для офлайн-режима: название, описание, постер и скачанные серии. */
@Serializable data class OfflineTitle(val releaseId: Int, val release: Release? = null, val episodes: List<OfflineEpisode> = emptyList())

object OfflineStore {
    private fun dir(context: Context) = File(context.filesDir, "offline").apply { mkdirs() }
    private fun file(context: Context, releaseId: Int) = File(dir(context), "$releaseId.json")

    fun load(context: Context, releaseId: Int): OfflineTitle? = runCatching {
        Network.json.decodeFromString<OfflineTitle>(file(context, releaseId).readText())
    }.getOrNull()

    fun all(context: Context): List<OfflineTitle> = dir(context).listFiles().orEmpty()
        .mapNotNull { f -> runCatching { Network.json.decodeFromString<OfflineTitle>(f.readText()) }.getOrNull() }

    /** Запоминает скачанную серию вместе с данными тайтла, чтобы открыть её без сети. */
    fun record(context: Context, releaseId: Int, release: Release?, episode: OfflineEpisode) {
        val previous = load(context, releaseId)
        val episodes = (previous?.episodes.orEmpty().filter { it.episode.ordinal != episode.episode.ordinal } + episode)
            .sortedBy { it.episode.ordinal }
        val title = OfflineTitle(releaseId, release ?: previous?.release, episodes)
        runCatching { file(context, releaseId).writeText(Network.json.encodeToString(title)) }
    }
}
