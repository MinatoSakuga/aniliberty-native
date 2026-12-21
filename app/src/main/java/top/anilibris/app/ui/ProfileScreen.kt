package top.anilibris.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import top.anilibris.app.MainViewModel
import top.anilibris.app.data.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Один тайтл в истории: все его серии, последняя из них и счётчики. */
private data class HistoryGroup(val releaseId: Int, val last: WatchEntry, val watched: Int, val total: Int)

private enum class HistorySection(val title: String) { TODAY("Сегодня"), YESTERDAY("Вчера"), WEEK("На этой неделе"), EARLIER("Раньше") }

@Composable
fun HistoryScreen(vm: MainViewModel) {
    val library by vm.repo.library.collectAsStateWithLifecycle()
    val releases by vm.repo.releases.collectAsStateWithLifecycle()
    val auth by vm.repo.auth.collectAsStateWithLifecycle()
    val groups = remember(library.history, releases) {
        library.history.values.groupBy { it.releaseId }.map { (id, list) ->
            val last = list.maxByOrNull { it.updatedAt } ?: list.first()
            val total = releases[id]?.episodesTotal?.takeIf { it > 0 } ?: list.size
            HistoryGroup(id, last, list.count { Rules.watched(it) }, total)
        }.sortedByDescending { it.last.updatedAt }
    }
    val stats = remember(library) { ProfileRules.stats(library, customImages = false, installedAt = 0L) }
    val entriesCount = groups.size
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)

    Column(Modifier.fillMaxSize()) {
        NativeBack("История просмотров", vm::back) { if (auth.profile == null && groups.isNotEmpty()) IconButton(onClick = vm::clearHistory) { Icon(Icons.Rounded.DeleteOutline, "Очистить историю", tint = TextSecondary) } }
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 120.dp)) {
            if (groups.isEmpty()) {
                item { EmptyState(Icons.Rounded.History, "История пока пуста", "Начните смотреть — прогресс сохранится здесь.") }
            } else {
                item {
                    Panel(Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 16.dp, horizontal = 8.dp)) {
                            HistoryStat("$entriesCount", "тайтлов", Modifier.weight(1f))
                            HistoryStat("${stats.watched}", "серий", Modifier.weight(1f))
                            HistoryStat(String.format(Locale.getDefault(), "%.1f", stats.hours), "часов", Modifier.weight(1f))
                            HistoryStat("${stats.streakDays}", "дней подряд", Modifier.weight(1f))
                        }
                    }
                }
                HistorySection.entries.forEach { section ->
                    val inSection = groups.filter { sectionOf(it.last.updatedAt, zone, today) == section }
                    if (inSection.isNotEmpty()) {
                        item(key = "h-${section.name}") {
                            Text(section.title.uppercase(), color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, modifier = Modifier.padding(start = 4.dp, top = 6.dp, bottom = 8.dp))
                        }
                        items(inSection, key = { "g-${it.releaseId}" }) { group ->
                            val release = releases[group.releaseId]
                            HistoryGroupCard(
                                group = group,
                                release = release,
                                onOpen = { vm.openEpisodes(group.releaseId) },
                                onPlay = { vm.openPlayer(group.last.releaseId, group.last.ordinal) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryStat(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text(label, color = TextSecondary, fontSize = 10.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun HistoryGroupCard(group: HistoryGroup, release: Release?, onOpen: () -> Unit, onPlay: () -> Unit) {
    val fraction = if (group.total > 0) (group.watched.toFloat() / group.total).coerceIn(0f, 1f) else 0f
    Panel(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
        Row(Modifier.fillMaxWidth().pressTap(onClick = onOpen).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            EpisodeArt(group.releaseId, Episode(ordinal = group.last.ordinal), Modifier.size(64.dp, 88.dp).clip(RoundedCornerShape(14.dp)), posterUrl = imageUrl(release?.poster))
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(release?.name?.main ?: "Релиз #${group.releaseId}", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Серия ${group.last.ordinal.toInt()} · ${relativeTime(group.last.updatedAt)}", color = TextSecondary, fontSize = 10.sp, modifier = Modifier.padding(top = 4.dp))
                Text("Смотрено ${group.watched} из ${group.total}", color = TextSecondary, fontSize = 10.sp, modifier = Modifier.padding(top = 2.dp))
                Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(4.dp).clip(CircleShape).background(LocalAppPalette.current.surfaceHigh)) {
                    Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().clip(CircleShape).background(MaterialTheme.colorScheme.primary))
                }
            }
            Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary).pressTap(onClick = onPlay), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.PlayArrow, "Смотреть", Modifier.size(22.dp), tint = Color.White)
            }
        }
    }
}

private fun sectionOf(ms: Long, zone: ZoneId, today: LocalDate): HistorySection {
    val days = ChronoUnit.DAYS.between(Instant.ofEpochMilli(ms).atZone(zone).toLocalDate(), today)
    return when {
        days <= 0 -> HistorySection.TODAY
        days == 1L -> HistorySection.YESTERDAY
        days < 7 -> HistorySection.WEEK
        else -> HistorySection.EARLIER
    }
}

private fun relativeTime(ms: Long, now: Long = System.currentTimeMillis()): String {
    val minutes = (now - ms) / 60_000
    return when {
        minutes < 1 -> "только что"
        minutes < 60 -> "$minutes мин назад"
        minutes < 24 * 60 -> "${minutes / 60} ч назад"
        else -> Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMM", Locale("ru")))
    }
}

private fun MainViewModel.clearHistory() { repo.clearGuestData(true) }
