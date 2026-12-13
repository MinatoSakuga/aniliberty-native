package top.aniliberty.app

import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.font.FontWeight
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
import kotlinx.coroutines.flow.MutableStateFlow
import top.aniliberty.app.player.PlayerScreen
import top.aniliberty.app.ui.*

class MainActivity : ComponentActivity() {
    private val incoming = MutableStateFlow<Int?>(null)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        top.aniliberty.app.notifications.EpisodeNotifications.clearTray(this); enableEdgeToEdge(); incoming.value = intent?.getIntExtra("release_id", -1)?.takeIf { it > 0 }
        setContent {
            val vm: MainViewModel = viewModel(); val settings by vm.repo.settings.collectAsStateWithLifecycle(); val player by vm.player.collectAsStateWithLifecycle()
            DisposableEffect(player != null) {
                val controller = WindowInsetsControllerCompat(window, window.decorView)
                if (player != null) { requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE; controller.hide(WindowInsetsCompat.Type.systemBars()); controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE }
                else { requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED; controller.show(WindowInsetsCompat.Type.systemBars()) }
                onDispose { requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED; controller.show(WindowInsetsCompat.Type.systemBars()) }
            }
            AniTheme(settings.accent, settings.themeMode) { AppRoot(vm, incoming) }
        }
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); incoming.value = intent.getIntExtra("release_id", -1).takeIf { it > 0 } }
}

@Composable
private fun AppRoot(vm: MainViewModel, incoming: MutableStateFlow<Int?>) {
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
    val showBottomBar = detail == null && player == null
    var gateSkipped by rememberSaveable { mutableStateOf(false) }
    val entered = auth.profile != null || gateSkipped

    LaunchedEffect(Unit) { vm.repo.messages.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(Unit) { incoming.collect { id -> if (id != null) { vm.openReleaseExtra(id); incoming.value = null } } }
    BackHandler(enabled = player != null || vm.canBack) { if (player != null) vm.closePlayer() else vm.back() }

    Box(Modifier.fillMaxSize().background(Bg)) {
        // Экран входа ↔ приложение: мягкий кроссфейд с лёгким масштабом, как переходы iOS.
        AnimatedContent(
            targetState = entered,
            transitionSpec = {
                if (targetState) (fadeIn(tween(420, easing = IosEasing)) + scaleIn(initialScale = .985f, animationSpec = tween(460, easing = IosEasing))) togetherWith (fadeOut(tween(320)) + scaleOut(targetScale = 1.015f, animationSpec = tween(360, easing = IosEasing)))
                else (fadeIn(tween(360)) + scaleIn(initialScale = .97f, animationSpec = tween(440, easing = IosEasing))) togetherWith fadeOut(tween(280))
            },
            modifier = Modifier.fillMaxSize(),
            label = "gate"
        ) { enteredState ->
            if (!enteredState) {
                LoginScreen(vm) { gateSkipped = true }
            } else {
                Box(
                    Modifier.fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                        .haze(state = hazeState, style = HazeDefaults.style(backgroundColor = Bg, tint = Color.Transparent, blurRadius = 26.dp, noiseFactor = .05f))
                ) {
                    // Переход «вглубь» (релиз, история): выезд справа с затемнением — как стек iOS.
                    AnimatedContent(
                        targetState = detail,
                        transitionSpec = {
                            if (targetState != null) (slideInHorizontally(tween(430, easing = IosEasing)) { it } + fadeIn(tween(300, delayMillis = 90))) togetherWith (slideOutHorizontally(tween(400, easing = IosEasing)) { -it / 4 } + fadeOut(tween(240)))
                            else (slideInHorizontally(tween(410, easing = IosEasing)) { -it / 4 } + fadeIn(tween(300))) togetherWith (slideOutHorizontally(tween(410, easing = IosEasing)) { it } + fadeOut(tween(260)))
                        },
                        modifier = Modifier.fillMaxSize(),
                        label = "push"
                    ) { target ->
                        if (target != null) DetailScreen(vm, target)
                        else {
                            // Переключение вкладок — мягкий кроссфейд.
                            AnimatedContent(
                                targetState = screen,
                                transitionSpec = {
                                    (fadeIn(tween(260, easing = IosEasing)) + scaleIn(initialScale = .992f, animationSpec = tween(320, easing = IosEasing))) togetherWith fadeOut(tween(190))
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
                                }
                            }
                        }
                    }
                }

                // Нижняя плавно уезжает при открытии релиза/плеера.
                AnimatedVisibility(
                    visible = showBottomBar,
                    enter = fadeIn(tween(280)) + slideInVertically(tween(340, easing = IosEasing)) { it / 2 },
                    exit = fadeOut(tween(200)) + slideOutVertically(tween(260, easing = IosEasing)) { it / 2 },
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) { NativeBottomBar(screen, hazeState) { vm.navigate(it) } }
            }
        }

        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = if (showBottomBar) 120.dp else 24.dp)) { data -> Snackbar(snackbarData = data, containerColor = SurfaceHigh, contentColor = TextPrimary, actionColor = MaterialTheme.colorScheme.primary) }

        if (login) LoginSheet(vm)
        if (account) AccountSheet(vm)
        episodes?.let { EpisodesSheet(vm, it) }
        collection?.let { CollectionSheet(vm, it) }
        if (filters) FilterSheet(vm)
        if (loading) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .55f)), contentAlignment = Alignment.Center) {
            GlassPanel(shape = RoundedCornerShape(22.dp)) {
                Column(Modifier.padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) { CircularProgressIndicator(); Text("Открываем плеер…", color = TextPrimary, fontSize = 12.sp, modifier = Modifier.padding(top = 14.dp)) }
            }
        }
        // Плеер выезжает снизу на всю ширину — полноэкранная модалка.
        AnimatedVisibility(
            visible = player != null,
            enter = slideInVertically(tween(440, easing = IosEasing)) { it } + fadeIn(tween(320)),
            exit = slideOutVertically(tween(330, easing = IosEasing)) { it } + fadeOut(tween(230))
        ) { player?.let { PlayerScreen(vm, it) } }
    }
}

@Composable
private fun NativeBottomBar(screen: Screen, hazeState: HazeState, modifier: Modifier = Modifier, navigate: (Screen) -> Unit) {
    val items = listOf(
        Triple(Screen.CATALOG, "Каталог", Icons.Rounded.VideoLibrary),
        Triple(Screen.SCHEDULE, "Расписание", Icons.Rounded.CalendarMonth),
        Triple(Screen.LIBRARY, "Избранное", Icons.Rounded.Bookmark),
        Triple(Screen.SETTINGS, "Настройки", Icons.Rounded.Settings)
    )
    // Панель на всю ширину экрана, плоская и прозрачная: размытие сохранено, светящейся кромки-выпуклости нет.
    Column(
        modifier.fillMaxWidth()
            .hazeChild(state = hazeState, shape = RectangleShape, style = HazeStyle(tint = LocalAppPalette.current.navTint, blurRadius = 30.dp, noiseFactor = .06f))
    ) {
        Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            items.forEach { (target, label, icon) ->
                val selected = screen == target || (target == Screen.CATALOG && screen == Screen.SEARCH) || (target == Screen.SETTINGS && screen == Screen.HISTORY)
                val pill by androidx.compose.animation.core.animateFloatAsState(if (selected) 1f else 0f, tween(260, easing = IosEasing), label = "pill")
                val iconScale by androidx.compose.animation.core.animateFloatAsState(if (selected) 1.08f else 1f, tween(280, easing = IosEasing), label = "tabIcon")
                Column(
                    Modifier.weight(1f).fillMaxHeight().clickable { navigate(target) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        Modifier.width(46.dp).height(28.dp).clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = .22f * pill)),
                        contentAlignment = Alignment.Center
                    ) { Icon(icon, label, Modifier.size(20.dp).graphicsLayer { scaleX = iconScale; scaleY = iconScale }, tint = if (selected) MaterialTheme.colorScheme.primary else TextSecondary) }
                    Text(label, fontSize = 9.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, color = if (selected) MaterialTheme.colorScheme.primary else TextSecondary, maxLines = 1, modifier = Modifier.padding(top = 3.dp))
                }
            }
        }
        // Место под системную навигацию — фон панели продолжается до самого низа экрана.
        Spacer(Modifier.fillMaxWidth().windowInsetsBottomHeight(WindowInsets.navigationBars))
    }
}
