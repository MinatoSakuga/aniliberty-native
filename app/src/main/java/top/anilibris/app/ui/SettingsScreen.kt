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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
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
                SettingsLabel("ТЕМА")
                PanelSegments(listOf("dark" to "Тёмная", "light" to "Светлая"), settings.themeMode) { key -> vm.repo.store.updateSettings { it.copy(themeMode = key) } }
                SettingsLabel("АКЦЕНТ")
                Panel(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                    LazyRow(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(accents, key = { it.key }) { accent ->
                            AccentPreview(accent, selected = settings.accent == accent.key, dark = IsDarkTheme) { vm.repo.store.updateSettings { it.copy(accent = accent.key) } }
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
                SettingsRow("Загружать только по Wi-Fi", "Выключено: загрузки идут и по мобильному интернету. При смене сети загрузка продолжается сама.", settings.downloadWifiOnly) { value -> vm.repo.store.updateSettings { it.copy(downloadWifiOnly = value) } }
                SettingsValueRow("Качество по умолчанию", "Нажмите, чтобы выбрать. Если у серии нет этого качества, откроется ближайшее доступное", settings.defaultQuality) {
                    val options = listOf("1080+", "1080", "720+", "720", "480")
                    val next = options[(options.indexOf(settings.defaultQuality).takeIf { it >= 0 } ?: -1).plus(1) % options.size]
                    vm.repo.store.updateSettings { it.copy(defaultQuality = next) }
                }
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
                }
            }
            item {
                SettingsLabel("ДАННЫЕ")
                if (auth.profile == null) SettingsAction("Очистить коллекции и историю", Icons.Rounded.DeleteOutline) { clear = true }
                else Panel(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                    Text("Коллекции и история хранятся в аккаунте AniLiberty. Синхронизация выполняется автоматически.", color = TextSecondary, fontSize = 11.sp, lineHeight = 15.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp))
                }
                SettingsAction("О приложении", Icons.Rounded.Info) { about = true }
                CapsuleButton("Права и ссылки", Modifier.fillMaxWidth().padding(top = 14.dp), filled = false, icon = Icons.Rounded.Link) { vm.navigate(top.anilibris.app.Screen.CREDITS) }
                AppFooter()
            }
        }
    }
    if (about) AlertDialog(onDismissRequest = { about = false }, containerColor = SurfaceDark, titleContentColor = TextPrimary, textContentColor = TextSecondary, title = { Text("AniLibris", color = TextPrimary) }, text = { Text("Нативное приложение на Kotlin и Jetpack Compose. Видео — Media3 ExoPlayer.\n\nПароль не сохраняется; токен защищён Android Keystore.") }, confirmButton = { TextButton(onClick = { about = false }) { Text("Понятно") } })
    if (clear) AlertDialog(onDismissRequest = { clear = false }, containerColor = SurfaceDark, titleContentColor = TextPrimary, textContentColor = TextSecondary, title = { Text("Начать с чистого листа?", color = TextPrimary) }, text = { Text("Гостевые коллекции и история будут удалены с этого устройства. Настройки останутся.") }, confirmButton = { TextButton(onClick = { vm.repo.clearGuestData(false); clear = false }) { Text("Очистить") } }, dismissButton = { TextButton(onClick = { clear = false }) { Text("Отмена") } })
}

@Composable private fun SettingsLabel(text: String) {
    Text(text, color = AccentText, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp, start = 4.dp))
}

/** Пункт настроек в панельке: вся строка переключает значение, справа — ползунок. */
@Composable private fun SettingsRow(title: String, subtitle: String, checked: Boolean, change: (Boolean) -> Unit) {
    Panel(Modifier.fillMaxWidth().padding(bottom = 6.dp).pressTap { change(!checked) }) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 14.dp)) {
                Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(subtitle, color = TextSecondary, fontSize = 10.sp, lineHeight = 14.sp, modifier = Modifier.padding(top = 4.dp))
            }
            PanelSwitch(checked)
        }
    }
}

@Composable private fun SettingsValueRow(title: String, subtitle: String, value: String, onClick: () -> Unit) {
    Panel(Modifier.fillMaxWidth().padding(bottom = 6.dp).pressTap(onClick = onClick)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 14.dp)) {
                Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(subtitle, color = TextSecondary, fontSize = 10.sp, lineHeight = 14.sp, modifier = Modifier.padding(top = 4.dp))
            }
            Text(value, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable private fun SettingsAction(title: String, icon: ImageVector, action: () -> Unit) {
    Panel(Modifier.fillMaxWidth().padding(bottom = 6.dp).pressTap(onClick = action)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(19.dp), tint = TextSecondary)
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 12.dp))
        }
    }
}

/** Палитра мини-макета: светлая и тёмная тема, как в нейронном макете. */
private class MockPalette(val frame: Color, val card: Color, val ink: Color, val soft: Color, val bar: Color)
private val MockLight = MockPalette(Color(0xFFF3F3F5), Color(0xFFFFFFFF), Color(0xFF75757D), Color(0xFFCBCBD2), Color(0xFFE4E4E9))
private val MockDark = MockPalette(Color(0xFF0E0E12), Color(0xFF1F1F24), Color(0xFF9A9AA3), Color(0xFF4B4B54), Color(0xFF33333B))

/** Карточка акцента: мини-макет приложения в цвете акцента. Выбранная — с обводкой и галочкой, остальные — точкой. */
@Composable private fun AccentPreview(accent: Accent, selected: Boolean, dark: Boolean, onClick: () -> Unit) {
    val palette = if (dark) MockDark else MockLight
    val shape = RoundedCornerShape(14.dp)
    Column(Modifier.width(84.dp).pressTap(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().aspectRatio(754f / 1568f).clip(shape).border(if (selected) 2.dp else 0.dp, if (selected) accent.color else Color.Transparent, shape)) {
            Canvas(Modifier.fillMaxSize()) { drawAccentMockup(accent.color, palette) }
        }
        Box(Modifier.padding(top = 8.dp).size(24.dp).clip(CircleShape).background(accent.color), contentAlignment = Alignment.Center) {
            if (selected) Icon(Icons.Rounded.Check, accent.title, Modifier.size(14.dp), tint = if (contrastRatio(Color.White, accent.color) >= 3.0) Color.White else Color(0xFF171719))
        }
    }
}

/** Рисует макет по координатам 754×1568: шапка, большая карточка с кольцом, красная кнопка, плитки, карточка постера и нижняя панель. */
private fun DrawScope.drawAccentMockup(accent: Color, p: MockPalette) {
    val k = size.width / 754f
    fun rr(x: Float, y: Float, w: Float, h: Float, r: Float, c: Color) = drawRoundRect(c, Offset(x * k, y * k), Size(w * k, h * k), CornerRadius(r * k))
    fun dot(cx: Float, cy: Float, r: Float, c: Color) = drawCircle(c, r * k, Offset(cx * k, cy * k))
    rr(0f, 0f, 754f, 1568f, 90f, p.frame)
    // шапка: логотип в акценте, две полоски, аватар
    val logo = Path().apply {
        moveTo(111 * k, 50 * k); lineTo(172 * k, 155 * k); lineTo(126 * k, 155 * k); lineTo(111 * k, 125 * k); lineTo(96 * k, 155 * k); lineTo(50 * k, 155 * k); close()
    }
    drawPath(logo, accent)
    rr(200f, 58f, 252f, 38f, 19f, p.ink)
    rr(200f, 114f, 312f, 26f, 13f, p.soft)
    dot(651f, 103f, 60f, p.soft)
    // большая карточка: заголовок, кольцо, список, акцентный маркер
    rr(36f, 198f, 682f, 556f, 60f, p.card)
    rr(88f, 250f, 342f, 36f, 18f, p.ink)
    drawArc(p.soft, 0f, 360f, false, Offset(112f * k, 363f * k), Size(236f * k, 236f * k), style = Stroke(45f * k))
    for (y in listOf(374f, 437f, 500f, 562f, 625f)) {
        dot(421f, y, 15f, p.soft)
        rr(458f, y - 12f, 193f, 24f, 12f, p.bar)
    }
    rr(88f, 665f, 260f, 30f, 15f, p.soft)
    rr(620f, 650f, 39f, 61f, 14f, accent)
    // красная кнопка и две плитки
    rr(59f, 790f, 636f, 112f, 56f, accent)
    rr(59f, 932f, 308f, 104f, 52f, p.card)
    rr(388f, 932f, 307f, 104f, 52f, p.card)
    // карточка постера
    rr(36f, 1079f, 682f, 253f, 52f, p.card)
    rr(66f, 1108f, 141f, 194f, 22f, p.soft)
    rr(243f, 1134f, 231f, 32f, 16f, accent)
    rr(243f, 1193f, 253f, 35f, 16f, p.ink)
    rr(243f, 1256f, 120f, 24f, 12f, p.bar)
    dot(613f, 1205f, 64f, accent)
    // нижняя панель: активная капсула в акценте и три точки
    rr(36f, 1383f, 526f, 141f, 70f, p.card)
    rr(55f, 1400f, 196f, 105f, 52f, accent.copy(alpha = .18f))
    dot(103f, 1452f, 23f, accent)
    rr(144f, 1441f, 78f, 22f, 11f, accent)
    dot(332f, 1452f, 23f, p.ink); dot(417f, 1452f, 23f, p.ink); dot(502f, 1452f, 23f, p.ink)
    dot(647f, 1453f, 70f, p.card)
    dot(647f, 1453f, 23f, p.ink)
}
