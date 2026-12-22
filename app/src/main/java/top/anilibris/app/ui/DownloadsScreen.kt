package top.anilibris.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import top.anilibris.app.MainViewModel
import top.anilibris.app.data.Rules
import top.anilibris.app.data.imageUrl
import top.anilibris.app.download.Downloads
import top.anilibris.app.download.OfflineEpisode
import top.anilibris.app.download.OfflineStore
import top.anilibris.app.download.OfflineTitle

/** «Скачанное» в профиле: тайтлы с сохранёнными сериями. Работает и онлайн, и офлайн. Долгое нажатие — удаление. */
@Composable
fun DownloadsScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val downloads by Downloads.state.collectAsStateWithLifecycle()
    var openId by rememberSaveable { mutableStateOf<Int?>(null) }
    var toDelete by remember { mutableStateOf<OfflineTitle?>(null) }
    BackHandler(enabled = openId != null) { openId = null }

    val titles = remember(downloads) { downloadedTitles(context, downloads) }
    val current = openId?.let { wanted -> titles.firstOrNull { it.releaseId == wanted } }

    AnimatedContent(
        targetState = current,
        transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(180)) },
        modifier = Modifier.fillMaxSize(),
        label = "downloadsPage"
    ) { page ->
        if (page == null) Column(Modifier.fillMaxSize()) {
            NativeBack("Скачанное", vm::back)
            if (titles.isEmpty()) EmptyState(
                Icons.Rounded.Download,
                "Скачанного пока нет",
                "Скачайте серии на странице тайтла — и они появятся здесь. Долгое нажатие на тайтл удаляет сохранённое."
            )
            else OfflineList(titles, Modifier.weight(1f), onLong = { toDelete = it }) { openId = it }
        } else OfflineTitlePage(page, vm) { openId = null }
    }

    toDelete?.let { title ->
        DeleteDownloadsDialog(
            title = title.release?.name?.main ?: "Без названия",
            onConfirm = { vm.removeDownloadedTitle(title.releaseId); toDelete = null },
            onDismiss = { toDelete = null }
        )
    }
}

/** Красивая табличка подтверждения удаления скачанного тайтла. */
@Composable
fun DeleteDownloadsDialog(title: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Panel(Modifier.fillMaxWidth().padding(horizontal = 24.dp), shape = RoundedCornerShape(28.dp)) {
            Column(Modifier.padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(56.dp).clip(CircleShape).background(SurfaceHigh), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.DeleteOutline, null, Modifier.size(26.dp), tint = AccentText)
                }
                Text("Удалить сохранённое?", color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp))
                Text(
                    "«$title»: скачанные серии удалятся с телефона. Онлайн-просмотр не изменится.",
                    color = TextSecondary, fontSize = 13.sp, lineHeight = 19.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 8.dp)
                )
                CapsuleButton("Удалить", Modifier.fillMaxWidth().padding(top = 18.dp), onClick = onConfirm)
                CapsuleButton("Отмена", Modifier.fillMaxWidth().padding(top = 10.dp), filled = false, onClick = onDismiss)
            }
        }
    }
}
