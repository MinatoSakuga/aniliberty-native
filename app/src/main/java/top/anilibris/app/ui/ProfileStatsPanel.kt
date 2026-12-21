package top.anilibris.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import top.anilibris.app.MainViewModel
import top.anilibris.app.data.CollectionKind
import top.anilibris.app.data.Rules

private data class BookmarkSlice(val label: String, val count: Int, val color: Color)

/** Панелька статистики в профиле: кольцевой график закладок, список и «Всего просмотрено». */
@Composable
fun ProfileStatsPanel(vm: MainViewModel, modifier: Modifier = Modifier) {
    val library by vm.repo.library.collectAsStateWithLifecycle()
    fun count(kind: CollectionKind) = library.collections[kind.key].orEmpty().size
    val slices = listOf(
        BookmarkSlice("Избранное", count(CollectionKind.FAVORITE), Color(0xFF8B3DF5)),
        BookmarkSlice("Просмотрено", count(CollectionKind.WATCHED), Color(0xFF3574E8)),
        BookmarkSlice("Смотрю", count(CollectionKind.WATCHING), Color(0xFF22A6E0)),
        BookmarkSlice("В планах", count(CollectionKind.PLANNED), Color(0xFF3DB58F)),
        BookmarkSlice("Отложено", count(CollectionKind.POSTPONED), Color(0xFFF5842E)),
        BookmarkSlice("Брошено", count(CollectionKind.ABANDONED), Color(0xFF8E7BB0)),
    )
    val total = slices.sumOf { it.count }
    // Всё просмотренное из истории, включая тайтлы вне закладок.
    val watchedEntries = library.history.values.filter { Rules.watched(it) }
    val watchedTitles = watchedEntries.map { it.releaseId }.distinct().size
    val watchedEpisodes = watchedEntries.size

    Panel(modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text("Закладки", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Donut(slices, total, Modifier.size(128.dp))
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    slices.forEach { slice ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(slice.color))
                            Spacer(Modifier.width(8.dp))
                            Text(slice.label, color = TextSecondary, fontSize = 12.sp, maxLines = 1, modifier = Modifier.weight(1f))
                            Text("${slice.count}", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            Box(Modifier.padding(vertical = 12.dp).fillMaxWidth().height(1.dp).background(DividerColor))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Всего просмотрено", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text("серий: $watchedEpisodes", color = TextSecondary, fontSize = 10.sp, modifier = Modifier.padding(top = 3.dp))
                }
                Text("$watchedTitles", color = MaterialTheme.colorScheme.primary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun Donut(slices: List<BookmarkSlice>, total: Int, modifier: Modifier) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, mtween(900, easing = IosEasing)) }
    val track = LocalAppPalette.current.surfaceHigh
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 16.dp.toPx()
            val inset = stroke / 2 + 2.dp.toPx()
            val arcSize = Size(this.size.width - inset * 2, this.size.height - inset * 2)
            val topLeft = Offset(inset, inset)
            if (total == 0) {
                drawArc(track, 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
            } else {
                val nonEmpty = slices.count { it.count > 0 }
                val gap = if (nonEmpty > 1) 6f else 0f
                var start = -90f
                slices.filter { it.count > 0 }.forEach { s ->
                    val full = 360f * s.count / total
                    drawArc(s.color, start + gap / 2, ((full - gap) * progress.value).coerceAtLeast(0f), false, topLeft, arcSize, style = Stroke(stroke))
                    start += full
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$total", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text("Всего", color = TextSecondary, fontSize = 10.sp)
        }
    }
}
