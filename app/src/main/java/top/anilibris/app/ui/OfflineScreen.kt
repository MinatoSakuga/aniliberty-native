package top.anilibris.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import top.anilibris.app.MainViewModel
import top.anilibris.app.R
import top.anilibris.app.data.Rules
import top.anilibris.app.data.imageUrl
import top.anilibris.app.download.Downloads
import top.anilibris.app.download.OfflineEpisode
import top.anilibris.app.download.OfflineStore
import top.anilibris.app.download.OfflineTitle

/** Офлайн-режим: только скачанные тайтлы и их скачанные серии. Без вкладок и нижней панели. */
@Composable
fun OfflineShell(vm: MainViewModel) {
    val context = LocalContext.current
    val downloads by Downloads.state.collectAsStateWithLifecycle()
    var openId by rememberSaveable { mutableStateOf<Int?>(null) }
    BackHandler(enabled = openId != null) { openId = null }

    // Тайтлы с хотя бы одной полностью скачанной серией; серии берём из состояния загрузок.
    val titles = remember(downloads) {
        OfflineStore.all(context).mapNotNull { title ->
            // Живое состояние загрузчика главнее сохранённой отметки.
            val done = title.episodes.filter { (downloads[Downloads.key(title.releaseId, it.episode.ordinal)]?.let { d -> d.done } ?: it.completed) }
            if (done.isEmpty()) null else title.copy(episodes = done)
        }.sortedBy { it.release?.name?.main.orEmpty() }
    }
    val current = openId?.let { wanted -> titles.firstOrNull { it.releaseId == wanted } }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Brand(Modifier.size(28.dp))
            Text("AniLibris", color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 10.dp).weight(1f))
            Panel(Modifier.height(30.dp), shape = CircleShape) {
                Row(Modifier.fillMaxHeight().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CloudOff, null, Modifier.size(14.dp), tint = TextSecondary)
                    Text("Офлайн", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 6.dp))
                }
            }
        }

        AnimatedContent(
            targetState = current,
            transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(180)) },
            modifier = Modifier.fillMaxSize(),
            label = "offlinePage"
        ) { page ->
            if (page == null) OfflineList(titles) { openId = it }
            else OfflineTitlePage(page, vm) { openId = null }
        }
    }
}

@Composable
private fun OfflineList(titles: List<OfflineTitle>, onOpen: (Int) -> Unit) {
    if (titles.isEmpty()) {
        Panel(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Column(Modifier.padding(20.dp)) {
                Text("Скачанных серий пока нет", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("Скачайте серии, когда будет интернет. Тогда они появятся здесь и будут доступны без сети.", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
            }
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        items(titles, key = { it.releaseId }) { title ->
            Panel(Modifier.fillMaxWidth().padding(vertical = 5.dp).pressTap { onOpen(title.releaseId) }) {
                Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(64.dp, 88.dp).clip(RoundedCornerShape(14.dp))) {
                        Artwork(imageUrl(title.release?.poster), R.drawable.ic_brand, Modifier.fillMaxSize())
                    }
                    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                        Text(title.release?.name?.main ?: "Без названия", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("Серий без сети: ${title.episodes.size}", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                    }
                    Icon(Icons.Rounded.ChevronRight, null, Modifier.size(18.dp), tint = TextDim)
                }
            }
        }
    }
}

@Composable
private fun OfflineTitlePage(title: OfflineTitle, vm: MainViewModel, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        NativeBack(title.release?.name?.main ?: "Без названия", onBack = onBack)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            items(title.episodes, key = { it.episode.ordinal }) { saved: OfflineEpisode ->
                val entry = vm.repo.entry(title.releaseId, saved.episode.ordinal)
                EpisodeRow(
                    releaseId = title.releaseId,
                    episode = saved.episode,
                    watched = Rules.watched(entry),
                    progress = entry,
                    seen = Rules.seen(entry),
                    posterUrl = imageUrl(title.release?.poster),
                    downloaded = false
                ) { vm.openOfflinePlayer(title.releaseId, saved.episode.ordinal) }
            }
        }
    }
}
