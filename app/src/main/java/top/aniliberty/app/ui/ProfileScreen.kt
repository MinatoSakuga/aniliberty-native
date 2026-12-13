package top.aniliberty.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import top.aniliberty.app.MainViewModel
import top.aniliberty.app.data.*

@Composable
fun HistoryScreen(vm: MainViewModel) {
    val library by vm.repo.library.collectAsStateWithLifecycle()
    val releases by vm.repo.releases.collectAsStateWithLifecycle()
    val auth by vm.repo.auth.collectAsStateWithLifecycle()
    val entries = library.history.values.sortedByDescending { it.updatedAt }
    Column(Modifier.fillMaxSize()) {
        NativeBack("История просмотров", vm::back) { if (auth.profile == null && entries.isNotEmpty()) IconButton(onClick = vm::clearHistory) { Icon(Icons.Rounded.DeleteOutline, "Очистить историю", tint = TextSecondary) } }
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 120.dp)) {
            items(entries, key = { it.key }) { entry ->
                val release = releases[entry.releaseId]
                Surface(onClick = { vm.openPlayer(entry.releaseId, entry.ordinal) }, color = Color.Transparent, contentColor = TextPrimary) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        EpisodeArt(entry.releaseId, Episode(ordinal = entry.ordinal), Modifier.size(88.dp, 58.dp).clip(RoundedCornerShape(10.dp)), posterUrl = imageUrl(release?.poster))
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(release?.name?.main ?: "Релиз #${entry.releaseId}", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("Серия ${entry.ordinal.toInt()} · ${formatTime(entry.time)} / ${formatTime(entry.duration)}", color = TextSecondary, fontSize = 10.sp, modifier = Modifier.padding(top = 6.dp))
                        }
                        Icon(if (Rules.watched(entry)) Icons.Rounded.CheckCircle else Icons.Rounded.PlayArrow, null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            if (entries.isEmpty()) item { EmptyState(Icons.Rounded.History, "История пока пуста", "Начните смотреть — прогресс сохранится здесь.") }
        }
    }
}
private fun MainViewModel.clearHistory() { repo.clearGuestData(true) }
