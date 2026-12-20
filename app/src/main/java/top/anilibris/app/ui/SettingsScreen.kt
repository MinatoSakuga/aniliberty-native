package top.anilibris.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import top.anilibris.app.MainViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable fun SettingsScreen(vm: MainViewModel) {
    val settings by vm.repo.settings.collectAsStateWithLifecycle()
    val auth by vm.repo.auth.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var about by remember { mutableStateOf(false) }
    var clear by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        vm.notificationsEnabled(granted)
        if (!granted) vm.repo.message("Разрешите уведомления в настройках Android")
    }
    Column(Modifier.fillMaxSize()) {
        NativeBack("Настройки")
        // Категории — просто подписи; каждый пункт — отдельная панелька.
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 120.dp)) {
            item {
                SettingsLabel("АККАУНТ")
                Panel(Modifier.fillMaxWidth().padding(bottom = 8.dp).pressTap { if (auth.profile == null) vm.openLogin() else vm.openAccount() }) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(34.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = .14f)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Person, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        }
                        Text(auth.profile?.displayName ?: "Войти в AniLibris", modifier = Modifier.weight(1f).padding(start = 12.dp), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Icon(Icons.Rounded.ChevronRight, null, Modifier.size(18.dp), tint = TextDim)
                    }
                }
            }
            item {
                SettingsLabel("ТЕМА")
                PanelSegments(listOf("dark" to "Тёмная", "light" to "Светлая"), settings.themeMode) { key -> vm.repo.store.updateSettings { it.copy(themeMode = key) } }
                SettingsLabel("АКЦЕНТ")
                Panel(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(13.dp), verticalArrangement = Arrangement.spacedBy(13.dp), modifier = Modifier.padding(16.dp)) {
                        accents.forEach { accent ->
                            Surface(onClick = { vm.repo.store.updateSettings { it.copy(accent = accent.key) } }, shape = CircleShape, color = accent.color, border = BorderStroke(if (settings.accent == accent.key) 3.dp else 0.dp, TextPrimary), modifier = Modifier.size(40.dp)) {
                                Box(contentAlignment = Alignment.Center) { if (settings.accent == accent.key) Icon(Icons.Rounded.Check, accent.title, Modifier.size(19.dp), tint = if (contrastRatio(Color.White, accent.color) >= 3.0) Color.White else Color(0xFF171719)) }
                            }
                        }
                    }
                }
            }
            item {
                SettingsLabel("ВНЕШНИЙ ВИД")
                SettingsRow("Каталог плитками", "Единый вид для всего каталога", settings.catalogGrid) { value -> vm.repo.store.updateSettings { it.copy(catalogGrid = value) } }
                SettingsRow("Коллекции плитками", "Единый вид для всех вкладок избранного", settings.libraryGrid) { value -> vm.repo.store.updateSettings { it.copy(libraryGrid = value) } }
                SettingsRow("Меньше движения", "Отключить анимации интерфейса", settings.reduceMotion) { value -> vm.repo.store.updateSettings { it.copy(reduceMotion = value) } }
            }
            item {
                SettingsLabel("ПЛЕЕР И КОНТЕНТ")
                SettingsRow("Автопропуск опенинга", "По таймкодам серии из AniLiberty", settings.skipOpening) { value -> vm.repo.store.updateSettings { it.copy(skipOpening = value) } }
                SettingsRow("Скрывать 18+", "По умолчанию выключено. Поиск всегда показывает все совпадения.", settings.hideAdult) { value -> vm.repo.store.updateSettings { it.copy(hideAdult = value) }; vm.repo.loadCatalog() }
            }
            item {
                SettingsLabel("УВЕДОМЛЕНИЯ")
                SettingsRow("Новые серии", "Фоновая проверка примерно раз в 15 минут и мгновенная проверка при включении", settings.notifications) { enabled ->
                    if (!enabled) vm.notificationsEnabled(false)
                    else if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else vm.notificationsEnabled(true)
                }
                if (settings.notifications) {
                    PanelSegments(listOf(false to "Мои коллекции", true to "Все новинки"), settings.notifyAll) { all -> vm.repo.store.updateSettings { it.copy(notifyAll = all) } }
                    Spacer(Modifier.height(8.dp))
                }
            }
            item {
                SettingsLabel("ДАННЫЕ")
                if (auth.profile == null) SettingsAction("Очистить коллекции и историю", Icons.Rounded.DeleteOutline) { clear = true }
                else Panel(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                    Text("Коллекции и история хранятся в аккаунте AniLiberty. Синхронизация выполняется автоматически.", color = TextSecondary, fontSize = 11.sp, lineHeight = 15.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp))
                }
                SettingsAction("О приложении", Icons.Rounded.Info) { about = true }
                AppFooter()
            }
        }
    }
    if (about) AlertDialog(onDismissRequest = { about = false }, containerColor = SurfaceDark, titleContentColor = TextPrimary, textContentColor = TextSecondary, title = { Text("AniLibris", color = TextPrimary) }, text = { Text("Нативное приложение на Kotlin и Jetpack Compose. Видео — Media3 ExoPlayer.\n\nПароль не сохраняется; токен защищён Android Keystore.") }, confirmButton = { TextButton(onClick = { about = false }) { Text("Понятно") } })
    if (clear) AlertDialog(onDismissRequest = { clear = false }, containerColor = SurfaceDark, titleContentColor = TextPrimary, textContentColor = TextSecondary, title = { Text("Начать с чистого листа?", color = TextPrimary) }, text = { Text("Гостевые коллекции и история будут удалены с этого устройства. Настройки останутся.") }, confirmButton = { TextButton(onClick = { vm.repo.clearGuestData(false); clear = false }) { Text("Очистить") } }, dismissButton = { TextButton(onClick = { clear = false }) { Text("Отмена") } })
}

@Composable private fun SettingsLabel(text: String) {
    Text(text, color = MaterialTheme.colorScheme.primary, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 18.dp, bottom = 8.dp, start = 4.dp))
}

/** Пункт настроек в панельке: вся строка переключает значение, справа — ползунок. */
@Composable private fun SettingsRow(title: String, subtitle: String, checked: Boolean, change: (Boolean) -> Unit) {
    Panel(Modifier.fillMaxWidth().padding(bottom = 8.dp).pressTap { change(!checked) }) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 14.dp)) {
                Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(subtitle, color = TextSecondary, fontSize = 10.sp, lineHeight = 14.sp, modifier = Modifier.padding(top = 4.dp))
            }
            PanelSwitch(checked)
        }
    }
}

/** Ползунок в стиле панелек: капсула, белый шарик скользит с пружиной. */
@Composable private fun PanelSwitch(checked: Boolean) {
    val track by animateColorAsState(if (checked) MaterialTheme.colorScheme.primary else SurfaceHigh, mtween(260), label = "track")
    val thumbX by animateDpAsState(if (checked) 22.dp else 3.dp, mspring(dampingRatio = .72f, stiffness = 520f), label = "thumb")
    Box(
        Modifier.size(width = 50.dp, height = 28.dp).clip(CircleShape).background(track)
            .then(if (checked) Modifier else Modifier.border(1.dp, TextDim.copy(alpha = .28f), CircleShape))
    ) {
        Box(
            Modifier.offset(x = thumbX, y = 3.dp).size(22.dp)
                .shadow(4.dp, CircleShape, clip = false, ambientColor = Color.Black.copy(alpha = .34f), spotColor = Color.Black.copy(alpha = .42f))
                .clip(CircleShape).background(Color.White)
        )
    }
}

@Composable private fun SettingsAction(title: String, icon: ImageVector, action: () -> Unit) {
    Panel(Modifier.fillMaxWidth().padding(bottom = 8.dp).pressTap(onClick = action)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(19.dp), tint = TextSecondary)
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 12.dp))
        }
    }
}
