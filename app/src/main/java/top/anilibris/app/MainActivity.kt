package top.anilibris.app

import top.anilibris.app.ui.AccentText

import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.chrisbanes.haze.HazeDefaults
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.haze
import dev.chrisbanes.haze.hazeChild
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import top.anilibris.app.player.PlayerScreen
import top.anilibris.app.player.PlaybackHolder
import top.anilibris.app.player.enterPip
import top.anilibris.app.ui.*

class MainActivity : ComponentActivity() {
    private val incoming = MutableStateFlow<Int?>(null)
    // Нажатие «play» на виджете: сразу продолжить последнюю серию тайтла.
    private val continueIncoming = MutableStateFlow<Int?>(null)
    // Если открыт плеер и серия играет, при уходе из приложения окно уходит в картинку в картинке.
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (PlaybackHolder.playerOpen && PlaybackHolder.ensure(this).isPlaying) enterPip()
    }
    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        PlaybackHolder.inPip.value = isInPictureInPictureMode
    }
    override fun onDestroy() {
        if (isFinishing) PlaybackHolder.stop()
        super.onDestroy()
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        top.anilibris.app.notifications.EpisodeNotifications.clearTray(this)
        // Системные бары полностью прозрачные: приложение рисуется до краёв экрана, без серых полос и затемнения.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        )
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        incoming.value = intent?.getIntExtra("release_id", -1)?.takeIf { it > 0 }
        continueIncoming.value = intent?.getIntExtra("continue_release", -1)?.takeIf { it > 0 }
        setContent {
            val vm: MainViewModel = viewModel(); val settings by vm.repo.settings.collectAsStateWithLifecycle(); val player by vm.player.collectAsStateWithLifecycle()
            DisposableEffect(player != null) {
                val controller = WindowInsetsControllerCompat(window, window.decorView)
                if (player != null) { requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE; controller.hide(WindowInsetsCompat.Type.systemBars()); controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE }
                else { requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED; controller.show(WindowInsetsCompat.Type.systemBars()) }
                onDispose { requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED; controller.show(WindowInsetsCompat.Type.systemBars()) }
            }
            SideEffect { Motion.reduced = settings.reduceMotion }
            AniTheme(settings.accent, settings.themeMode) {
                // Фон окна = фон приложения, чтобы за прозрачными барами не просвечивал тёмный цвет темы по умолчанию.
                val windowBg = Bg.toArgb()
                SideEffect { window.decorView.setBackgroundColor(windowBg) }
                AppRoot(vm, incoming, continueIncoming)
            }
        }
    }
    override fun onStop() {
        super.onStop()
        // Без картинки в картинке фоновое воспроизведение не нужно: при сворачивании серия ставится на паузу.
        if (!isInPictureInPictureMode) PlaybackHolder.pauseBackground()
        (application as AniLibrisApplication).container.repository.store.syncLauncherIcon()
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent); setIntent(intent)
        incoming.value = intent.getIntExtra("release_id", -1).takeIf { it > 0 }
        continueIncoming.value = intent.getIntExtra("continue_release", -1).takeIf { it > 0 }
    }
}

@Composable
private fun AppRoot(vm: MainViewModel, incoming: MutableStateFlow<Int?>, continueIncoming: MutableStateFlow<Int?>) {
    val screen by vm.screen.collectAsStateWithLifecycle()
    val detail by vm.detailId.collectAsStateWithLifecycle()
    val player by vm.player.collectAsStateWithLifecycle()
    val loading by vm.playerLoading.collectAsStateWithLifecycle()
    val login by vm.loginVisible.collectAsStateWithLifecycle()
    val account by vm.accountVisible.collectAsStateWithLifecycle()
    val episodes by vm.episodeSheet.collectAsStateWithLifecycle()
    val collection by vm.collectionMenu.collectAsStateWithLifecycle()
    val filters by vm.filterVisible.collectAsStateWithLifecycle()
    val auth by vm.repo.auth.collectAsStateWithLifecycle()
    val localProfile by vm.repo.store.localProfile.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val hazeState = remember { HazeState() }
    val offline by vm.offline.collectAsStateWithLifecycle()
    val showBottomBar = player == null && !offline
    var gateSkipped by rememberSaveable { mutableStateOf(false) }
    val entered = auth.profile != null || gateSkipped
    var splashDone by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(1050); splashDone = true }
    val splashVisible = (!auth.ready && !offline) || !splashDone

    LaunchedEffect(Unit) { vm.repo.messages.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(Unit) { incoming.collect { id -> if (id != null) { gateSkipped = true; vm.openReleaseExtra(id); incoming.value = null } } }
    LaunchedEffect(Unit) { continueIncoming.collect { id -> if (id != null) { gateSkipped = true; vm.continueRelease(id); continueIncoming.value = null } } }
    BackHandler(enabled = player != null || (!offline && (vm.canBack || account))) { if (player != null) vm.closePlayer() else if (account) vm.dismissAccount() else vm.back() }

    Box(Modifier.fillMaxSize().background(Bg)) {
        // Вкладки — источник размытия для нижней панели: прямой дочерний Box, без обёрток.
        Box(
            Modifier.fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .haze(state = hazeState, style = HazeDefaults.style(backgroundColor = Bg, tint = Color.Transparent, blurRadius = 26.dp, noiseFactor = .05f))
        ) {
            // Переключение вкладок — мягкий кроссфейд.
            AnimatedContent(
                targetState = screen,
                transitionSpec = {
                    (fadeIn(mtween(320, easing = IosEasing)) + scaleIn(initialScale = .955f, animationSpec = mtween(430, easing = IosEasing))) togetherWith (fadeOut(mtween(220)) + scaleOut(targetScale = 1.035f, animationSpec = mtween(360, easing = IosEasing)))
                },
                modifier = Modifier.fillMaxSize(),
                label = "tab"
            ) { current ->
                when (current) {
                    Screen.CATALOG -> CatalogScreen(vm)
                    Screen.LIBRARY -> LibraryScreen(vm)
                    Screen.SCHEDULE -> ScheduleScreen(vm)
                    Screen.SETTINGS -> SettingsScreen(vm)
                    Screen.SEARCH -> SearchScreen(vm)
                    Screen.HISTORY -> HistoryScreen(vm)
                    Screen.DOWNLOADS -> DownloadsScreen(vm)
                    Screen.CREDITS -> CreditsScreen(vm)
                }
            }
        }

        // Релиз поверх вкладок: непрозрачная страница выезжает сбоку — стек iOS.
        AnimatedVisibility(
            visible = detail != null && !offline,
            enter = slideInHorizontally(mtween(430, easing = IosEasing)) { it },
            exit = slideOutHorizontally(mtween(410, easing = IosEasing)) { it },
            modifier = Modifier.fillMaxSize()
        ) { detail?.let { Box(Modifier.fillMaxSize().background(Bg).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) { DetailScreen(vm, it) } } }

        // Офлайн-режим: без сети только скачанные тайтлы, поверх вкладок и нижней панели.
        AnimatedVisibility(
            visible = offline,
            enter = fadeIn(mtween(320)) + slideInVertically(mtween(380, easing = IosEasing)) { it / 10 },
            exit = fadeOut(mtween(260)),
            modifier = Modifier.fillMaxSize()
        ) { Box(Modifier.fillMaxSize().background(Bg).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) { OfflineShell(vm) } }

        // Нижняя плавно уезжает при открытии релиза/плеера.
        AnimatedVisibility(
            visible = showBottomBar,
            enter = fadeIn(mtween(280)) + slideInVertically(mtween(340, easing = IosEasing)) { it / 2 },
            exit = fadeOut(mtween(200)) + slideOutVertically(mtween(260, easing = IosEasing)) { it / 2 },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) { NativeBottomBar(screen, hazeState, searching = screen == Screen.SEARCH || detail != null) { vm.switchTab(it) } }

        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = if (showBottomBar) 120.dp else 24.dp)) { data -> Snackbar(snackbarData = data, containerColor = SurfaceHigh, contentColor = TextPrimary, actionColor = MaterialTheme.colorScheme.primary) }

        if (login && !offline) LoginSheet(vm)
        episodes?.takeIf { !offline }?.let { EpisodesSheet(vm, it) }
        collection?.let { CollectionSheet(vm, it) }
        if (filters) FilterSheet(vm)
        if (loading) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .55f)), contentAlignment = Alignment.Center) {
            GlassPanel(shape = RoundedCornerShape(22.dp)) {
                Column(Modifier.padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) { CircularProgressIndicator(); Text("Открываем плеер…", color = TextPrimary, fontSize = 12.sp, modifier = Modifier.padding(top = 14.dp)) }
            }
        }
        // Плеер выезжает снизу на всю ширину — непрозрачная полноэкранная модалка.
        AnimatedVisibility(
            visible = player != null,
            enter = slideInVertically(mtween(430, easing = IosEasing)) { it },
            exit = slideOutVertically(mtween(340, easing = IosEasing)) { it }
        ) { player?.let { Box(Modifier.fillMaxSize().background(Color.Black)) { PlayerScreen(vm, it) } } }

        // Экран входа — только если нет сохранённого входа; сплэш его скрывает.
        AnimatedVisibility(
            visible = !entered && !splashVisible && !offline,
            enter = fadeIn(mtween(420)) + slideInVertically(mtween(460, easing = IosEasing)) { it / 14 } + scaleIn(initialScale = .97f, animationSpec = mtween(460, easing = IosEasing)),
            exit = fadeOut(mtween(340)) + scaleOut(targetScale = 1.02f, animationSpec = mtween(400, easing = IosEasing)),
            modifier = Modifier.fillMaxSize()
        ) { LoginScreen(vm) { gateSkipped = true } }

        // Стартовая страница: логотип, название и полоска загрузки внизу.
        AnimatedVisibility(
            visible = splashVisible,
            enter = fadeIn(mtween(300)),
            exit = fadeOut(mtween(430, easing = IosEasing)),
            modifier = Modifier.fillMaxSize()
        ) { SplashScreen() }
    }
}

@Composable
private fun SplashScreen() {
    Box(Modifier.fillMaxSize().background(Bg), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Brand(Modifier.size(64.dp))
            Text("AniLibris", color = TextPrimary, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 16.dp))
            Text("Спасибо что выбираете нас", color = TextDim, fontSize = 9.sp, fontWeight = FontWeight.Medium, letterSpacing = 1.sp, modifier = Modifier.padding(top = 9.dp))
        }
        LinearProgressIndicator(
            Modifier.fillMaxWidth().padding(horizontal = 64.dp).align(Alignment.BottomCenter).padding(bottom = 84.dp).height(3.dp).clip(RoundedCornerShape(2.dp)),
            color = AccentText, trackColor = SurfaceHigh
        )
    }
}

@Composable
private fun NativeBottomBar(screen: Screen, hazeState: HazeState, searching: Boolean, modifier: Modifier = Modifier, navigate: (Screen) -> Unit) {
    val items = listOf(
        Triple(Screen.CATALOG, "Каталог", Icons.Rounded.VideoLibrary),
        Triple(Screen.SCHEDULE, "Расписание", Icons.Rounded.CalendarMonth),
        Triple(Screen.LIBRARY, "Избранное", Icons.Rounded.Favorite),
        Triple(Screen.SETTINGS, "Настройки", Icons.Rounded.Settings)
    )
    val haptic = LocalHapticFeedback.current
    // Все размеры считаются из трёх плавных значений (без AnimatedVisibility в ряду), поэтому панель не дёргается:
    // 1) кнопка поиска уменьшается в себя; 2) её место схлопывается; 3) панель с задержкой едет к центру.
    val circleP by animateFloatAsState(if (searching) 0f else 1f, mtween(if (searching) 200 else 380, delayMillis = if (searching) 0 else 330, easing = IosEasing), label = "searchScale")
    val reserveP by animateFloatAsState(if (searching) 0f else 1f, mtween(if (searching) 300 else 360, delayMillis = if (searching) 180 else 200, easing = IosEasing), label = "searchReserve")
    val moveP by animateFloatAsState(if (searching) 1f else 0f, mtween(460, delayMillis = if (searching) 230 else 40, easing = IosEasing), label = "barMove")
    val pillShape = RoundedCornerShape(28.dp)
    BoxWithConstraints(
        modifier.fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        val reserve = 70.dp * reserveP           // 10dp отступ + кнопка 60dp
        val free = maxWidth - reserve
        val gap = 0.02f + 0.28f * moveP           // доля отступа от единицы ширины панели
        val unit = free / (1f + 2f * gap)
        Row(Modifier.fillMaxWidth().height(60.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(unit * gap))
            Row(
                Modifier.width(unit).height(60.dp)
                    .shadow(20.dp, pillShape, clip = false, ambientColor = Color.Black.copy(alpha = .40f), spotColor = Color.Black.copy(alpha = .50f))
                    .clip(pillShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 6.5.dp),  // (60 - 47) / 2: зазор по бокам равен зазору сверху и снизу
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEachIndexed { index, (target, label, icon) ->
                    if (index > 0) Spacer(Modifier.weight(1f, fill = true))
                    val selected = screen == target || (target == Screen.CATALOG && screen == Screen.SEARCH) || (target == Screen.SETTINGS && (screen == Screen.HISTORY || screen == Screen.DOWNLOADS || screen == Screen.CREDITS))
                    NavPillItem(selected, label, icon) {
                        if (!selected) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        navigate(target)
                    }
                }
            }
            Spacer(Modifier.width(unit * gap))
            // Кнопка поиска: уменьшается к центру и уходит в себя.
            Box(Modifier.width(reserve).height(60.dp), contentAlignment = Alignment.CenterEnd) {
                Box(
                    Modifier.requiredSize(60.dp).graphicsLayer { scaleX = circleP; scaleY = circleP; alpha = circleP },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        Modifier.fillMaxSize()
                            .shadow(20.dp, CircleShape, clip = false, ambientColor = Color.Black.copy(alpha = .40f), spotColor = Color.Black.copy(alpha = .50f))
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface)
                            .pressTap { if (!searching) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); navigate(Screen.SEARCH) } },
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Rounded.Search, "Поиск", Modifier.size(23.dp), tint = TextPrimary) }
                }
            }
        }
    }
}

/** Вкладка панели: неактивна — только иконка; активна — pill, из которого плавно выезжает текст. */
@Composable
private fun NavPillItem(selected: Boolean, label: String, icon: ImageVector, onClick: () -> Unit) {
    val pillBg by animateColorAsState(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.13f) else Color.Transparent, mtween(420, easing = IosEasing), label = "pillBg")
    val fg by animateColorAsState(if (selected) MaterialTheme.colorScheme.primary else TextSecondary, mtween(380, easing = IosEasing), label = "pillFg")
    val iconScale by animateFloatAsState(if (selected) 1.1f else 1f, mspring(dampingRatio = 0.5f, stiffness = 620f), label = "iconScale")
    Surface(
        shape = RoundedCornerShape(21.dp),
        color = pillBg,
        contentColor = fg,
        modifier = Modifier.height(47.dp).pressTap(onClick = onClick)
    ) {
        Row(Modifier.padding(horizontal = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, label, Modifier.size(21.dp).graphicsLayer { scaleX = iconScale; scaleY = iconScale }, tint = fg)
            AnimatedVisibility(
                visible = selected,
                modifier = Modifier.weight(1f, fill = false),
                enter = expandHorizontally(mtween(430, easing = IosEasing), expandFrom = Alignment.Start) + fadeIn(mtween(330, easing = IosEasing)) + slideInHorizontally(mtween(430, easing = IosEasing)) { -it / 3 },
                exit = shrinkHorizontally(mtween(330, easing = IosEasing), shrinkTowards = Alignment.Start) + fadeOut(mtween(210)) + slideOutHorizontally(mtween(300, easing = IosEasing)) { -it / 3 }
            ) {
                // Подпись сжимается и обрезается многоточием, а не наезжает на соседние пункты на узких экранах.
                Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 5.dp, end = 1.dp))
            }
        }
    }
}
