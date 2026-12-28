package top.anilibris.app.player

import top.anilibris.app.ui.AccentText

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import android.content.Context
import android.media.AudioManager
import android.provider.Settings
import android.app.Activity
import android.content.Intent
import kotlin.math.roundToInt
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.ui.text.style.TextAlign as TextAlignStyle
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import top.anilibris.app.ui.pressTap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay
import top.anilibris.app.MainViewModel
import top.anilibris.app.ui.AppButton
import top.anilibris.app.player.NextEpisodeCard
import top.anilibris.app.data.*

@androidx.annotation.OptIn(UnstableApi::class)
@Composable fun PlayerScreen(vm: MainViewModel, request: PlayerRequest) {
    val context = LocalContext.current
    val view = LocalView.current
    val settings by vm.repo.settings.collectAsStateWithLifecycle()
    val release = vm.repo.release(request.releaseId)
    val episodes = remember(request.releaseId, request.episode.id) { vm.playerEpisodes(request.releaseId) }
    val index = episodes.indexOfFirst { it.ordinal == request.episode.ordinal }
    // Качество по умолчанию из настроек; если его нет у серии — прежний выбор (720, затем 1080, затем 480).
    // Скачанная серия: играем её сохранённое качество из кэша, без сети.
    val offlineCopy = remember(request.episode.id) {
        top.anilibris.app.download.OfflineStore.load(context, request.releaseId)?.episodes?.firstOrNull { it.completed && it.episode.ordinal == request.episode.ordinal }
    }
    fun urlFor(q: Int): String? = if (offlineCopy != null) offlineCopy.url.takeIf { q == offlineCopy.quality } else request.episode.url(q)
    val preferred = remember(request.episode.id, settings.defaultQuality) { preferredQuality(request.episode, settings.defaultQuality) }
    var quality by remember(request.episode.id) { mutableIntStateOf(offlineCopy?.quality ?: preferred?.first ?: if (request.episode.hls720 != null) 720 else if (request.episode.hls1080 != null) 1080 else 480) }
    // «720+» и «1080+» — тот же поток, но с повышением чёткости на устройстве.
    var sharp by remember(request.episode.id) { mutableStateOf(preferred?.second ?: false) }
    var speed by remember(request.episode.id) { mutableFloatStateOf(1f) }
    var retry by remember(request.episode.id) { mutableIntStateOf(0) }
    // Плеер общий для приложения (его держит и сервис фонового воспроизведения).
    val player = remember { PlaybackHolder.ensure(context) }
    val activity = remember(context) { context.findActivity() }
    val audio = remember(context) { context.getSystemService(AudioManager::class.java) }
    var gestureFeedback by remember { mutableStateOf<Pair<String, Float>?>(null) }
    val inPip by PlaybackHolder.inPip.collectAsState()
    var playing by remember { mutableStateOf(true) }
    var buffering by remember { mutableStateOf(true) }
    // Серия доиграла до конца по событию плеера (надёжнее сравнения позиции с длительностью).
    var ended by remember(request.episode.id) { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(request.resumeMs) }
    var duration by remember { mutableLongStateOf(((request.episode.duration ?: 0.0) * 1000).toLong()) }
    var error by remember { mutableStateOf<String?>(null) }
    var controls by remember { mutableStateOf(true) }
    var seeking by remember { mutableStateOf(false) }
    var panel by remember { mutableStateOf<String?>(null) }
    // Таймер сна: момент (по elapsedRealtime), когда плеер сам остановится. null — таймер выключен.
    var sleepEndsAt by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(sleepEndsAt) {
        val end = sleepEndsAt ?: return@LaunchedEffect
        val left = end - android.os.SystemClock.elapsedRealtime()
        if (left > 0) delay(left)
        if (sleepEndsAt == end) { player.pause(); sleepEndsAt = null; vm.repo.message("Таймер сна: воспроизведение остановлено") }
    }
    var locked by remember { mutableStateOf(false) }
    var resizeMode by remember { mutableIntStateOf(androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var seekFeedback by remember { mutableStateOf<Pair<Int, Long>?>(null) }
    var seekAccum by remember { mutableLongStateOf(0L) }
    var lastSeekAt by remember { mutableLongStateOf(0L) }
    var opened by remember(request.episode.id) { mutableStateOf(false) }

    fun save(watched: Boolean = false) {
        if (player.currentPosition > 1000 || watched) vm.repo.saveProgress(request.releaseId, request.episode, player.currentPosition, player.duration.takeIf { it > 0 } ?: duration, watched)
    }
    fun seekBy(deltaMs: Long) {
        val now = System.currentTimeMillis()
        seekAccum = if (now - lastSeekAt < 900) seekAccum + deltaMs else deltaMs
        lastSeekAt = now
        val target = Rules.seekTarget(player.currentPosition, player.duration.takeIf { it > 0 } ?: duration, deltaMs)
        player.seekTo(target)
        position = target
        seekFeedback = (if (deltaMs < 0) -1 else 1) to seekAccum
        controls = true
    }
    // Выход из плеера: остановить воспроизведение (но не при переходе в картинку в картинке) и вернуть яркость.
    DisposableEffect(Unit) {
        PlaybackHolder.playerOpen = true
        PlaybackHolder.attachBoost(player.audioSessionId)
        context.startService(Intent(context, PlaybackService::class.java))
        onDispose {
            PlaybackHolder.playerOpen = false
            PlaybackHolder.setBoostMb(0)
            activity?.window?.let { w -> w.attributes = w.attributes.also { it.screenBrightness = -1f } }
            if (!PlaybackHolder.inPip.value) PlaybackHolder.stop()
        }
    }
    DisposableEffect(request.episode.id) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(value: Boolean) { playing = value }
            override fun onAudioSessionIdChanged(audioSessionId: Int) { PlaybackHolder.attachBoost(audioSessionId) }
            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) {
                    duration = player.duration.coerceAtLeast(0)
                    if (!opened) { opened = true; vm.repo.markOpened(request.releaseId, request.episode, player.currentPosition, player.duration) }
                }
                if (state == Player.STATE_ENDED) { ended = true; save(true) }
            }
            override fun onPlayerError(e: PlaybackException) { error = "Не удалось загрузить видео. Проверьте интернет или выберите другое качество."; buffering = false }
        }
        player.addListener(listener)
        onDispose { save(); player.removeListener(listener); view.keepScreenOn = false }
    }
    // Эффект резкости подключается к плееру; без «+» эффекта нет и картинка идёт как обычно.
    LaunchedEffect(sharp, quality) {
        player.setVideoEffects(if (sharp) listOf(SharpenEffect(if (quality == 720) 0.35f else 0.25f)) else emptyList())
    }
    LaunchedEffect(request.episode.id, quality, retry) {
        error = null; buffering = true
        val url = urlFor(quality)
        if (url == null) { error = "Это качество недоступно"; buffering = false; return@LaunchedEffect }
        val sameEpisode = PlaybackHolder.episodeId == request.episode.id
        PlaybackHolder.episodeId = request.episode.id
        val resume = if (sameEpisode && player.currentPosition > 1000) player.currentPosition else request.resumeMs
        val source = HlsMediaSource.Factory(if (offlineCopy != null) top.anilibris.app.download.Downloads.offlineDataSource() else top.anilibris.app.download.Downloads.playbackDataSource()).createMediaSource(MediaItem.fromUri(url))
        player.setMediaSource(source); player.prepare(); if (resume > 0) player.seekTo(resume); player.playWhenReady = true; player.setPlaybackSpeed(speed)
    }
    LaunchedEffect(player) { while (true) { delay(250); if (!seeking) position = player.currentPosition.coerceAtLeast(0); if (player.duration > 0) duration = player.duration; if (Rules.shouldSkipOpening(position, request.episode.opening, settings.skipOpening)) { player.seekTo(((request.episode.opening?.stop ?: 0.0) * 1000).toLong()); vm.repo.message("Опенинг пропущен") } } }
    LaunchedEffect(player) { while (true) { delay(10_000); if (player.isPlaying) save() } }
    LaunchedEffect(playing, buffering) { view.keepScreenOn = playing || buffering }
    LaunchedEffect(controls, playing, panel) { if (controls && playing && panel == null) { delay(3800); controls = false } }
    LaunchedEffect(seekFeedback) { if (seekFeedback != null) { delay(800); seekFeedback = null; seekAccum = 0L } }
    val close = { save(); PlaybackHolder.stop(); vm.closePlayer() }

    Box(Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) {
        detectTapGestures(
            onTap = { controls = !controls },
            onDoubleTap = { offset -> if (!locked) seekBy(if (offset.x < size.width / 2f) -10_000L else 10_000L) }
        )
    }.pointerInput(locked) {
        if (!locked) {
            var side = 0
            var level = 0f
            var allowBoost = false
            var active = false
            detectVerticalDragGestures(
                onDragStart = { off ->
                    // Зоны: только средняя часть высоты и узкие полосы у краёв, чтобы не мешать системным жестам.
                    val fx = off.x / size.width
                    val fy = off.y / size.height
                    active = fy in 0.2f..0.8f && (fx in 0.06f..0.35f || fx in 0.65f..0.94f)
                    if (!active) return@detectVerticalDragGestures
                    side = if (off.x < size.width / 2f) 0 else 1
                    level = if (side == 0) currentBrightness(activity, context)
                    else if (PlaybackHolder.boostMb > 0) Math.pow(10.0, PlaybackHolder.boostMb / 2000.0).toFloat()
                    else currentVolume(audio)
                    // Усиление только если свайп начался уже со 100%: один свайп от нуля останавливается на 100%.
                    allowBoost = side == 1 && level >= 0.999f
                },
                onVerticalDrag = { change, dragAmount ->
                    if (!active) return@detectVerticalDragGestures
                    change.consume()
                    if (side == 0) {
                        level = (level - dragAmount / size.height * 1.5f).coerceIn(0f, 1f)
                        activity?.window?.let { w -> w.attributes = w.attributes.also { it.screenBrightness = level.coerceAtLeast(0.01f) } }
                        gestureFeedback = "Яркость" to level
                    } else {
                        // 0..100% — системная громкость, 100..200% — усиление сверх максимума (полоска второго цвета).
                        val before = level
                        level = (level - dragAmount / size.height * 3f).coerceIn(0f, if (allowBoost) 2f else 1f)
                        if (allowBoost && before <= 1f && level > 1f) vibrateTick(context)
                        val max = audio?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 0
                        audio?.setStreamVolume(AudioManager.STREAM_MUSIC, (level.coerceAtMost(1f) * max).roundToInt(), 0)
                        PlaybackHolder.setBoostMb(if (level > 1f) (20 * Math.log10(level.toDouble()) * 100).roundToInt() else 0)
                        gestureFeedback = "Громкость" to level
                    }
                }
            )
        }
    }) {
        AndroidView(factory = { PlayerView(context).apply { useController = false; setShutterBackgroundColor(android.graphics.Color.BLACK); resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT; this.player = player } }, update = { it.player = player; it.resizeMode = resizeMode }, modifier = Modifier.fillMaxSize())
        if (buffering && error == null) CircularProgressIndicator(Modifier.align(Alignment.Center).size(42.dp), color = AccentText, strokeWidth = 3.dp)
        if (error != null) Column(Modifier.align(Alignment.Center).padding(30.dp), horizontalAlignment = Alignment.CenterHorizontally) { Icon(Icons.Rounded.WifiOff, null, Modifier.size(38.dp), tint = Color.White); Text(error!!, color = Color.White, fontSize = 13.sp, modifier = Modifier.padding(top = 12.dp)); AppButton("Повторить", Modifier.padding(top = 16.dp)) { retry++ } }

        LaunchedEffect(gestureFeedback) { if (gestureFeedback != null) { delay(900); gestureFeedback = null } }
        gestureFeedback?.let { (label, value) ->
            val accent = MaterialTheme.colorScheme.primary
            val boosted = label == "Громкость" && value > 1f
            Surface(Modifier.align(if (label == "Яркость") Alignment.CenterStart else Alignment.CenterEnd).padding(horizontal = 28.dp), shape = RoundedCornerShape(18.dp), color = Color.Black.copy(alpha = .55f), contentColor = Color.White) {
                Column(Modifier.width(140.dp).padding(horizontal = 18.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(if (label == "Яркость") Icons.Rounded.BrightnessMedium else Icons.Rounded.VolumeUp, null, Modifier.size(24.dp))
                    GestureBar(value, if (label == "Громкость") 2f else 1f, accent, Modifier.padding(vertical = 8.dp))
                    Text("$label ${(value * 100).roundToInt()}%", color = if (boosted) accent else Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, textAlign = TextAlignStyle.Center, modifier = Modifier.fillMaxWidth())
                }
            }
        }
        if (!inPip) seekFeedback?.let { (direction, amount) ->
            Surface(Modifier.align(if (direction < 0) Alignment.CenterStart else Alignment.CenterEnd).padding(horizontal = 28.dp), shape = RoundedCornerShape(18.dp), color = Color.Black.copy(alpha = .55f), contentColor = Color.White) {
                Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(if (direction < 0) Icons.Rounded.FastRewind else Icons.Rounded.FastForward, null, Modifier.size(28.dp))
                    Text("${if (amount > 0) "+" else ""}${amount / 1000} сек", fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }

        val opening = request.episode.opening
        val openingStart = opening?.start ?: 0.0
        val openingStop = opening?.stop
        // Кнопка пропуска опенинга: только если автопропуск выключен, и только первые 10 секунд опенинга.
        val inOpening = openingStop != null && openingStop > openingStart && position / 1000.0 >= openingStart && position / 1000.0 < openingStop
        var openingWindowDone by remember(request.episode.id) { mutableStateOf(false) }
        LaunchedEffect(inOpening) { if (inOpening && !openingWindowDone) { delay(10_000); openingWindowDone = true } }
        if (!inPip && !settings.skipOpening && inOpening && !openingWindowDone && error == null) {
            Surface(onClick = { player.seekTo((openingStop * 1000).toLong()) }, modifier = Modifier.align(Alignment.BottomEnd).padding(end = 18.dp, bottom = 76.dp), shape = RoundedCornerShape(12.dp), color = Color.Black.copy(alpha = .6f), contentColor = Color.White) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.FastForward, null, Modifier.size(16.dp))
                    Text("Пропустить опенинг", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 6.dp))
                }
            }
        }

        // Следующая серия: карточка появляется в начале титров (или за 90 секунд до конца, если времени титров нет).
        // Когда серия закончилась, 10 секунд отсчёт — и переход. Нажатие переключает сразу.
        val next = episodes.getOrNull(index + 1)
        var nextDismissed by remember(request.episode.id) { mutableStateOf(false) }
        var nextShown by remember(request.episode.id) { mutableStateOf(false) }
        val countdown = remember(request.episode.id) { androidx.compose.animation.core.Animatable(0f) }
        val creditsStartMs = request.episode.ending?.start?.takeIf { it > 0 }?.let { (it * 1000).toLong() }
            ?: (duration - 90_000).coerceAtLeast(0L)
        val finished = ended || (duration > 0 && position >= duration - 500)
        LaunchedEffect(next?.ordinal, nextDismissed, duration, position) {
            if (next != null && !nextDismissed && duration > 0 && position >= creditsStartMs) nextShown = true
        }
        // Предзагрузка: когда текущая серия прошла примерно 80 %, докачиваем начало следующей (если включено).
        LaunchedEffect(request.episode.id, settings.preloadNext) {
            if (!settings.preloadNext || next == null) return@LaunchedEffect
            while (true) {
                delay(3_000)
                if (player.duration > 0 && player.currentPosition > player.duration * 0.8) {
                    next.url(quality)?.let { top.anilibris.app.download.Downloads.prefetch(it) }
                    break
                }
            }
        }
        LaunchedEffect(nextShown, finished) {
            if (nextShown && finished && next != null) {
                countdown.animateTo(1f, androidx.compose.animation.core.tween(10_000, easing = androidx.compose.animation.core.LinearEasing))
                save(); vm.stepEpisode(1)
            }
        }
        if (!inPip && nextShown && next != null && error == null) {
            NextEpisodeCard(
                release = release,
                next = next,
                countdown = countdown,
                finished = finished,
                onPlayNow = { save(); vm.stepEpisode(1) },
                onCancel = { nextDismissed = true; nextShown = false },
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 96.dp)
            )
        }

        AnimatedVisibility(visible = !inPip && (controls || !playing), enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize()) {
                if (!locked) {
                    Row(Modifier.fillMaxWidth().align(Alignment.TopStart).background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .8f), Color.Transparent))).padding(horizontal = 8.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        PlayerBarIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Закрыть плеер", onClick = close)
                        Column(Modifier.weight(1f).padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(release?.name?.main ?: "AniLibris", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                            Text("Серия ${request.episode.number}${request.episode.name?.let { " · $it" } ?: ""}", color = Color.White.copy(alpha = .7f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                        }
                        PlayerBarIcon(Icons.AutoMirrored.Rounded.PlaylistPlay, "Список серий") { panel = "episodes" }
                    }
                    Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(26.dp)) {
                        PlayerRoundButton(Icons.Rounded.SkipPrevious, "Предыдущая серия", index > 0, 56.dp, 30.dp) { save(); vm.stepEpisode(-1) }
                        Box(Modifier.size(78.dp).clip(CircleShape).background(Color.Black.copy(alpha = .45f)).pressTap { if (player.isPlaying) player.pause() else player.play() }, contentAlignment = Alignment.Center) {
                            Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "Пауза" else "Играть", Modifier.size(42.dp), tint = Color.White)
                        }
                        PlayerRoundButton(Icons.Rounded.SkipNext, "Следующая серия", index < episodes.lastIndex, 56.dp, 30.dp) { save(); vm.stepEpisode(1) }
                    }
                    Column(Modifier.fillMaxWidth().align(Alignment.BottomStart).background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .85f)))).padding(horizontal = 18.dp, vertical = 10.dp)) {
                        PlayerSeekBar(positionMs = position, durationMs = duration, accent = MaterialTheme.colorScheme.primary, onSeek = { seeking = true; position = it }, onSeekStart = { seeking = true }, onSeekEnd = { player.seekTo(position); seeking = false; save() }, modifier = Modifier.fillMaxWidth())
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${formatTime(position / 1000.0)} / ${formatTime(duration / 1000.0)}", color = Color.White.copy(alpha = .85f), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.weight(1f))
                            PlayerBarIcon(Icons.Rounded.Bedtime, "Таймер сна") { panel = "sleep" }
                            PlayerBarIcon(Icons.Rounded.CloudDownload, "Предзагрузка следующей серии") { panel = "preload" }
                            PlayerBarIcon(Icons.Rounded.PictureInPicture, "Картинка в картинке") { activity?.enterPip() }
                            PlayerBarIcon(Icons.Rounded.Lock, "Заблокировать") { locked = true; controls = true }
                            PlayerBarIcon(Icons.Rounded.AspectRatio, "Масштаб") {
                                resizeMode = when (resizeMode) { androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT -> androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FILL; androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FILL -> androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM; else -> androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT }
                                vm.repo.message(when (resizeMode) { androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FILL -> "Масштаб: растянуть"; androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "Масштаб: обрезать"; else -> "Масштаб: по размеру" })
                            }
                            PlayerBarIcon(Icons.Rounded.Settings, "Скорость и качество") { panel = "settings" }
                        }
                    }
                } else {
                    Box(Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 16.dp)) {
                        PlayerBarIcon(Icons.Rounded.LockOpen, "Разблокировать") { locked = false; controls = true }
                    }
                }
            }
        }

        if (panel != null && !locked) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .4f)).pressTap(scale = 1f) { panel = null })
            if (panel == "settings") {
                Column(Modifier.align(Alignment.Center).width(320.dp).clip(RoundedCornerShape(22.dp)).background(Color(0xF2191A1F)).pointerInput(Unit) { detectTapGestures { } }.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Скорость", color = Color.White.copy(alpha = .6f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0.75f, 1f, 1.25f, 1.5f, 2f).forEach { sp ->
                            PlayerCapsule("${sp}x", sp == speed, Modifier.weight(1f)) { speed = sp; player.setPlaybackSpeed(sp) }
                        }
                    }
                    Text("Качество", color = Color.White.copy(alpha = .6f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(1080 to true, 1080 to false, 720 to true, 720 to false, 480 to false).forEach { (q, plus) ->
                            PlayerCapsule(if (plus) "${q}+" else "${q}p", q == quality && plus == sharp, Modifier.weight(1f), enabled = urlFor(q) != null) { save(); quality = q; sharp = plus }
                        }
                    }
                }
            }
            if (panel == "sleep") {
                Column(Modifier.align(Alignment.Center).width(320.dp).clip(RoundedCornerShape(22.dp)).background(Color(0xF2191A1F)).pointerInput(Unit) { detectTapGestures { } }.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Таймер сна", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(if (sleepEndsAt != null) "Таймер включён. Можно выбрать другое время." else "Остановить воспроизведение через:", color = Color.White.copy(alpha = .6f), fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(20, 30, 60).forEach { m ->
                            PlayerCapsule("$m мин", false, Modifier.weight(1f)) {
                                sleepEndsAt = android.os.SystemClock.elapsedRealtime() + m * 60_000L
                                panel = null
                                vm.repo.message("Таймер сна: $m мин")
                            }
                        }
                    }
                    if (sleepEndsAt != null) PlayerCapsule("Выключить таймер", false, Modifier.fillMaxWidth()) {
                        sleepEndsAt = null
                        panel = null
                        vm.repo.message("Таймер сна выключен")
                    }
                }
            }
            if (panel == "preload") {
                Column(Modifier.align(Alignment.Center).width(320.dp).clip(RoundedCornerShape(22.dp)).background(Color(0xF2191A1F)).pointerInput(Unit) { detectTapGestures { } }.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Предзагрузка", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text("Когда до конца серии остаётся немного, в фоне докачивается начало следующей (до 60 МБ).", color = Color.White.copy(alpha = .6f), fontSize = 12.sp)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Следующая серия", color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Switch(checked = settings.preloadNext, onCheckedChange = { value -> vm.repo.store.updateSettings { it.copy(preloadNext = value) } })
                    }
                }
            }
            if (panel == "episodes") {
                Column(Modifier.align(Alignment.CenterEnd).padding(end = 12.dp, top = 64.dp, bottom = 64.dp).width(300.dp).fillMaxHeight().clip(RoundedCornerShape(22.dp)).background(Color(0xF2191A1F)).pointerInput(Unit) { detectTapGestures { } }.padding(vertical = 14.dp)) {
                    Text("Серии", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(horizontal = 18.dp))
                    LazyColumn(Modifier.fillMaxSize().padding(top = 8.dp)) {
                        items(episodes, key = { it.ordinal }) { ep ->
                            val current = ep.ordinal == request.episode.ordinal
                            Row(Modifier.fillMaxWidth().pressTap { panel = null; vm.openPlayer(request.releaseId, ep.ordinal) }.padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("Серия ${ep.number}", color = if (current) AccentText else Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                    ep.name?.let { Text(it, color = Color.White.copy(alpha = .6f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                }
                                if (current) Icon(Icons.Rounded.PlayArrow, null, tint = AccentText)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerRoundButton(icon: ImageVector, desc: String, enabled: Boolean, size: Dp, iconSize: Dp, onClick: () -> Unit) {
    Box(Modifier.size(size).clip(CircleShape).background(Color.Black.copy(alpha = .45f)).then(if (enabled) Modifier.pressTap(onClick = onClick) else Modifier), contentAlignment = Alignment.Center) {
        Icon(icon, desc, Modifier.size(iconSize), tint = if (enabled) Color.White else Color.White.copy(alpha = .3f))
    }
}

@Composable
private fun PlayerBarIcon(icon: ImageVector, desc: String, onClick: () -> Unit) {
    Box(Modifier.size(42.dp).pressTap(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, desc, Modifier.size(22.dp), tint = Color.White)
    }
}

@Composable
private fun PlayerCapsule(label: String, selected: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val fg = when { selected -> MaterialTheme.colorScheme.onPrimary; enabled -> Color.White; else -> Color.White.copy(alpha = .3f) }
    Box(modifier.height(36.dp).clip(CircleShape).background(if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = .08f)).then(if (enabled) Modifier.pressTap(onClick = onClick) else Modifier), contentAlignment = Alignment.Center) {
        Text(label, color = fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun PlayerSeekBar(positionMs: Long, durationMs: Long, accent: Color, onSeek: (Long) -> Unit, onSeekStart: () -> Unit, onSeekEnd: () -> Unit, modifier: Modifier = Modifier) {
    val total = durationMs.coerceAtLeast(1L)
    val fraction = (positionMs.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    Canvas(modifier.height(24.dp)
        .pointerInput(total) {
            detectTapGestures { offset ->
                onSeekStart()
                onSeek((offset.x / size.width.coerceAtLeast(1) * total).toLong().coerceIn(0L, total))
                onSeekEnd()
            }
        }
        .pointerInput(total) {
            detectHorizontalDragGestures(onDragStart = { onSeekStart() }, onDragEnd = { onSeekEnd() }, onDragCancel = { onSeekEnd() }) { change, _ ->
                onSeek((change.position.x / size.width.coerceAtLeast(1) * total).toLong().coerceIn(0L, total))
            }
        }
    ) {
        val y = size.height / 2f
        val x = fraction * size.width
        val track = 3.dp.toPx()
        val thumb = 6.dp.toPx()
        drawLine(Color.White.copy(alpha = .25f), Offset(0f, y), Offset(size.width, y), strokeWidth = track, cap = StrokeCap.Round)
        if (x > 0f) drawLine(accent, Offset(0f, y), Offset(x, y), strokeWidth = track, cap = StrokeCap.Round)
        drawCircle(accent, radius = thumb, center = Offset(x, y))
        drawCircle(Color.White, radius = thumb * .42f, center = Offset(x, y))
    }
}


/** Качество по умолчанию из настроек: (высота, с повышением чёткости) или null, если у серии его нет. */
private fun preferredQuality(episode: top.anilibris.app.data.Episode, value: String): Pair<Int, Boolean>? {
    val sharp = value.endsWith("+")
    val q = value.removeSuffix("+").toIntOrNull() ?: return null
    return if (episode.url(q) != null) q to sharp else null
}

private fun currentBrightness(activity: Activity?, context: Context): Float {
    activity?.window?.attributes?.screenBrightness?.takeIf { it >= 0f }?.let { return it }
    return runCatching { Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f }.getOrDefault(0.5f)
}

private fun currentVolume(audio: AudioManager?): Float {
    if (audio == null) return 0f
    return audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
}

/** Полоска громкости/яркости: первый проход белым до 100%, второй (для усиления) цветом акцента. */
@Composable private fun GestureBar(value: Float, maxValue: Float, accent: Color, modifier: Modifier = Modifier) {
    val base = value.coerceIn(0f, 1f)
    val extra = if (maxValue > 1f) (value - 1f).coerceIn(0f, 1f) else 0f
    Box(modifier.width(10.dp).height(150.dp).clip(RoundedCornerShape(5.dp)).background(Color.White.copy(alpha = .2f))) {
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(base).background(Color.White))
        if (extra > 0f) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(extra).background(accent))
    }
}

/** Короткая точечная вибрация, когда свайп перешёл порог 100% в усиление. */
private fun vibrateTick(context: Context) {
    val v = context.getSystemService(Vibrator::class.java) ?: return
    runCatching {
        if (Build.VERSION.SDK_INT >= 29) v.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
        else v.vibrate(VibrationEffect.createOneShot(12, 80))
    }
}
