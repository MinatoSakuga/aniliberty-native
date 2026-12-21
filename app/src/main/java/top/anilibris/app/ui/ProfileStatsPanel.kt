package top.anilibris.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import top.anilibris.app.MainViewModel
import top.anilibris.app.data.CollectionKind
import top.anilibris.app.data.Rules
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private data class BookmarkSlice(val label: String, val count: Int, val color: Color)

/** Панелька статистики в профиле. Заголовок всегда виден; тело сворачивается по тапу или при редактировании профиля. */
@Composable
fun ProfileStatsPanel(vm: MainViewModel, modifier: Modifier = Modifier, expanded: Boolean = true, onToggle: () -> Unit = {}) {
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
    // API v1 не отдаёт готовой статистики, поэтому считаем локально:
    // тайтлы из коллекции «Просмотрено» плюс тайтлы с просмотренными сериями из истории.
    val watchedEntries = library.history.values.filter { Rules.watched(it) }
    val watchedTitles = (library.collections[CollectionKind.WATCHED.key].orEmpty() + watchedEntries.map { it.releaseId }).distinct().size
    val watchedEpisodes = watchedEntries.size
    val arrow by animateFloatAsState(if (expanded) 180f else 0f, mtween(360, easing = IosEasing), label = "statsArrow")

    Panel(modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Row(Modifier.fillMaxWidth().pressTap(onClick = onToggle), verticalAlignment = Alignment.CenterVertically) {
                Text("Распределение закладок", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Icon(Icons.Rounded.KeyboardArrowDown, "Развернуть", Modifier.size(22.dp).rotate(arrow), tint = TextSecondary)
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(mtween(380, easing = IosEasing), expandFrom = Alignment.Top) + fadeIn(mtween(260)),
                exit = shrinkVertically(mtween(360, easing = IosEasing), shrinkTowards = Alignment.Top) + fadeOut(mtween(200))
            ) {
                Column(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Donut(slices, total, Modifier.size(140.dp))
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            slices.forEach { slice ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(12.dp).clip(CircleShape).background(slice.color))
                                    Spacer(Modifier.width(10.dp))
                                    Text(slice.label, color = TextPrimary, fontSize = 13.sp, maxLines = 1, modifier = Modifier.weight(1f))
                                    Text("${slice.count}", color = TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }
                    Box(Modifier.padding(vertical = 14.dp).fillMaxWidth().height(1.dp).background(DividerColor))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Всего просмотрено", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text("серий: $watchedEpisodes", color = TextSecondary, fontSize = 11.sp, modifier = Modifier.padding(top = 3.dp))
                        }
                        Text("$watchedTitles", color = MaterialTheme.colorScheme.primary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    }
                }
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
            val thickness = 20.dp.toPx()
            val outerR = size.minDimension / 2f - 2.dp.toPx()
            val innerR = outerR - thickness
            if (total == 0) {
                drawRing(track, 0f, 360f, outerR, innerR, 0f)
            } else {
                val gap = if (slices.count { it.count > 0 } > 1) 7f else 0f
                val corner = 7.dp.toPx()
                var start = -90f
                slices.filter { it.count > 0 }.forEach { s ->
                    val full = 360f * s.count / total
                    val sweep = (full - gap) * progress.value
                    if (sweep > 0.5f) drawRing(s.color, start + gap / 2, sweep, outerR, innerR, corner)
                    start += full
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$total", color = TextPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text("Всего", color = TextSecondary, fontSize = 12.sp)
        }
    }
}

/** Сегмент кольца со скруглёнными углами: контур из сэмплов дуг, углы срезаны и скруглены квадратичными кривыми. */
private fun DrawScope.drawRing(color: Color, startDeg: Float, sweepDeg: Float, outerR: Float, innerR: Float, cornerR: Float) {
    val c = Offset(size.width / 2f, size.height / 2f)
    fun pt(r: Float, deg: Float): Offset {
        val a = Math.toRadians(deg.toDouble())
        return Offset(c.x + r * cos(a).toFloat(), c.y + r * sin(a).toFloat())
    }
    val steps = (sweepDeg * 2f).toInt().coerceIn(2, 720)
    val outer = (0..steps).map { pt(outerR, startDeg + sweepDeg * it / steps) }
    val inner = (steps downTo 0).map { pt(innerR, startDeg + sweepDeg * it / steps) }
    val pts = outer + inner
    val n = pts.size
    val corners = setOf(0, steps, steps + 1, n - 1)
    val arcLen = Math.toRadians(sweepDeg.toDouble()).toFloat() * innerR
    val cr = minOf(cornerR, (outerR - innerR) / 2f, arcLen / 2f)

    fun dist(a: Offset, b: Offset) = sqrt((a.x - b.x) * (a.x - b.x) + (a.y - b.y) * (a.y - b.y))
    // Точка на расстоянии cr от угла по стороне: dir = -1 (назад) или +1 (вперёд).
    fun cut(k: Int, dir: Int): Offset {
        var prev = pts[k]
        var j = k
        repeat(n) {
            val nj = (j + dir + n) % n
            val cand = pts[nj]
            if (dist(cand, pts[k]) >= cr) {
                val dPrev = dist(prev, pts[k])
                val dCand = dist(cand, pts[k])
                val t = if (dCand - dPrev > 1e-4f) ((cr - dPrev) / (dCand - dPrev)).coerceIn(0f, 1f) else 1f
                return Offset(prev.x + (cand.x - prev.x) * t, prev.y + (cand.y - prev.y) * t)
            }
            prev = cand; j = nj
            if (j == k) return pts[k]
        }
        return pts[k]
    }
    val path = Path()
    val first = if (0 in corners) cut(0, 1) else pts[0]
    path.moveTo(first.x, first.y)
    for (step in 1..n) {
        val j = step % n
        if (j in corners) {
            val inCut = cut(j, -1)
            val outCut = cut(j, 1)
            path.lineTo(inCut.x, inCut.y)
            path.quadraticBezierTo(pts[j].x, pts[j].y, outCut.x, outCut.y)
        } else {
            path.lineTo(pts[j].x, pts[j].y)
        }
    }
    path.close()
    drawPath(path, color)
}
