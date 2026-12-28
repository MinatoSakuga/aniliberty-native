package top.anilibris.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.exoplayer.offline.Download
import top.anilibris.app.MainViewModel
import top.anilibris.app.data.Episode
import top.anilibris.app.data.Rules
import top.anilibris.app.download.DownloadInfo
import top.anilibris.app.download.Downloads

/** Выбор серий для скачивания: галочки, качество, одна кнопка «Скачать N». */
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun DownloadSheet(vm: MainViewModel, id: Int, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val details by vm.repo.details.collectAsStateWithLifecycle()
    val downloads by Downloads.state.collectAsStateWithLifecycle()
    val release = vm.repo.release(id)
    val episodes = Rules.releasedEpisodes(details[id])
    var quality by remember { mutableIntStateOf(720) }
    val selected = remember { mutableStateListOf<Double>() }
    var pending by remember { mutableStateOf<List<Double>?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        pending?.let { vm.startDownloads(id, it, quality) }
        pending = null
    }

    fun stateOf(ordinal: Double): Int? = downloads[Downloads.key(id, ordinal)]?.state
    fun isBusy(state: Int?) = state == Download.STATE_QUEUED || state == Download.STATE_DOWNLOADING || state == Download.STATE_STOPPED
    val doneCount = episodes.count { downloads[Downloads.key(id, it.ordinal)]?.done == true }
    val selectable = episodes.filter { downloads[Downloads.key(id, it.ordinal)]?.done != true && !isBusy(stateOf(it.ordinal)) }.map { it.ordinal }
    val chosen = selected.filter { it in selectable }
    val allChosen = selectable.isNotEmpty() && chosen.size == selectable.size

    fun start() {
        val list = chosen.toList()
        if (list.isEmpty()) return
        selected.clear()
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            pending = list
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            vm.startDownloads(id, list, quality)
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = SurfaceDark, contentColor = TextPrimary, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(.9f).padding(horizontal = 16.dp)) {
            Panel(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text(release?.name?.main ?: "Скачивание серий", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Скачано $doneCount из ${episodes.size}", color = TextSecondary, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(1080, 720, 480).forEach { q ->
                    SheetCapsule("${q}p", quality == q, Modifier.weight(1f)) { quality = q }
                }
            }
            Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                SheetCapsule(if (allChosen) "Снять выбор" else "Выбрать все", allChosen, Modifier.fillMaxWidth()) {
                    if (allChosen) selected.clear() else { selected.clear(); selected.addAll(selectable) }
                }
            }
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 8.dp)) {
                items(episodes, key = { it.ordinal }) { episode ->
                    val info = downloads[Downloads.key(id, episode.ordinal)]
                    DownloadRow(
                        episode = episode,
                        info = info,
                        checked = episode.ordinal in chosen,
                        onToggle = { if (episode.ordinal in selected) selected.remove(episode.ordinal) else selected.add(episode.ordinal) },
                        onRemove = { vm.removeDownload(id, episode.ordinal) },
                        onCancel = {
                            val state = stateOf(episode.ordinal)
                            // Ожидание, скачивание или ошибка: отменяем и удаляем, что успело скачаться. Иначе — снимаем выбор.
                            if (state == Download.STATE_QUEUED || state == Download.STATE_DOWNLOADING || state == Download.STATE_STOPPED || state == Download.STATE_FAILED) vm.removeDownload(id, episode.ordinal)
                            else selected.remove(episode.ordinal)
                        }
                    )
                }
            }
            val active = chosen.isNotEmpty()
            val bg by animateColorAsState(if (active) MaterialTheme.colorScheme.primary else SurfaceHigh, mtween(340, easing = IosEasing), label = "dlBg")
            val fg by animateColorAsState(if (active) MaterialTheme.colorScheme.onPrimary else TextDim, mtween(340, easing = IosEasing), label = "dlFg")
            Box(Modifier.fillMaxWidth().padding(vertical = 10.dp).height(52.dp).clip(CircleShape).background(bg)
                .then(if (active) Modifier.pressTap { start() } else Modifier), contentAlignment = Alignment.Center) {
                AnimatedContent(
                    targetState = chosen.size,
                    transitionSpec = { (fadeIn(mtween(220)) + slideInVertically(mtween(300, easing = IosEasing)) { it / 3 }) togetherWith fadeOut(mtween(160)) },
                    label = "dlCount"
                ) { count ->
                    Text(if (count == 0) "Выберите серии" else "Скачать $count ${episodesWord(count)}", color = fg, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SheetCapsule(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val bg by animateColorAsState(if (selected) MaterialTheme.colorScheme.primary else SurfaceHigh, mtween(340, easing = IosEasing), label = "capBg")
    val fg by animateColorAsState(if (selected) MaterialTheme.colorScheme.onPrimary else TextSecondary, mtween(340, easing = IosEasing), label = "capFg")
    Box(modifier.height(40.dp).clip(CircleShape).background(bg).pressTap(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(label, color = fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun DownloadRow(episode: Episode, info: DownloadInfo?, checked: Boolean, onToggle: () -> Unit, onRemove: () -> Unit, onCancel: () -> Unit) {
    val done = info?.done == true
    val failed = info?.state == Download.STATE_FAILED
    val busy = info?.state == Download.STATE_QUEUED || info?.state == Download.STATE_DOWNLOADING || info?.state == Download.STATE_STOPPED
    val fill by animateColorAsState(if (checked) MaterialTheme.colorScheme.primary else Color.Transparent, mtween(280, easing = IosEasing), label = "rowFill")
    val ring by animateColorAsState(if (checked) MaterialTheme.colorScheme.primary else TextDim.copy(alpha = .5f), mtween(280, easing = IosEasing), label = "rowRing")
    val progress by animateFloatAsState(((info?.percent ?: 0f) / 100f).coerceIn(0f, 1f), mtween(400, easing = IosEasing), label = "rowProgress")
    val status = when {
        done -> "Скачано"
        failed -> "Не удалось скачать · ${info?.error ?: "нажмите, чтобы повторить"}"
        info?.state == Download.STATE_DOWNLOADING -> "Скачивается ${(info.percent).toInt()}%"
        busy -> "В очереди"
        else -> null
    }
    Panel(Modifier.fillMaxWidth().padding(vertical = 5.dp).then(if (!done && !busy) Modifier.pressTap(onClick = onToggle) else Modifier)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Серия ${episode.number}", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                episode.name?.let { Text(it, color = TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                AnimatedVisibility(
                    visible = status != null,
                    enter = fadeIn(mtween(250)) + expandVertically(mtween(300, easing = IosEasing)),
                    exit = fadeOut(mtween(180)) + shrinkVertically(mtween(260, easing = IosEasing))
                ) {
                    Column {
                        if (busy) LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(4.dp).clip(CircleShape), color = MaterialTheme.colorScheme.primary, trackColor = SurfaceHigh)
                        Text(status ?: "", color = if (failed) MaterialTheme.colorScheme.error else TextDim, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            when {
                done -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(32.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = .14f)).pressTap(onClick = onRemove), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.DeleteOutline, "Удалить", Modifier.size(17.dp), tint = AccentText)
                    }
                    Spacer(Modifier.width(10.dp))
                    Icon(Icons.Rounded.CheckCircle, "Скачано", Modifier.size(26.dp), tint = MaterialTheme.colorScheme.primary)
                }
                busy -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(22.dp), color = AccentText, strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    CancelDot(onCancel)
                }
                else -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CancelDot(onCancel)
                    Spacer(Modifier.width(10.dp))
                    CheckBox(checked = checked, fill = fill, ring = ring)
                }
            }
        }
    }
}

@Composable
private fun CancelDot(onClick: () -> Unit) {
    Box(Modifier.size(30.dp).clip(CircleShape).background(SurfaceHigh).pressTap(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.Close, "Отменить", Modifier.size(16.dp), tint = TextSecondary)
    }
}

@Composable
private fun CheckBox(checked: Boolean, fill: Color, ring: Color) {
    Box(Modifier.size(26.dp).clip(CircleShape).background(fill).border(1.5.dp, ring, CircleShape), contentAlignment = Alignment.Center) {
        AnimatedVisibility(
            visible = checked,
            enter = fadeIn(mtween(200)) + scaleIn(initialScale = .4f, animationSpec = mtween(320, easing = IosEasing)),
            exit = fadeOut(mtween(160)) + scaleOut(targetScale = .4f, animationSpec = mtween(200))
        ) { Icon(Icons.Rounded.Check, null, Modifier.size(16.dp), tint = Color.White) }
    }
}

private fun episodesWord(n: Int): String {
    val m10 = n % 10
    val m100 = n % 100
    return when {
        m10 == 1 && m100 != 11 -> "серию"
        m10 in 2..4 && m100 !in 12..14 -> "серии"
        else -> "серий"
    }
}
