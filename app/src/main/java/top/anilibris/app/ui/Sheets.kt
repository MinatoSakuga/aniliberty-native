package top.anilibris.app.ui

import androidx.compose.foundation.layout.*
import java.io.File
import android.net.Uri
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import top.anilibris.app.MainViewModel
import top.anilibris.app.Screen
import top.anilibris.app.data.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun EpisodesSheet(vm: MainViewModel, id: Int) {
    val details by vm.repo.details.collectAsStateWithLifecycle(); val library by vm.repo.library.collectAsStateWithLifecycle(); val release = vm.repo.release(id); val episodes = Rules.releasedEpisodes(details[id])
    var query by remember(id) { mutableStateOf("") }; var descending by remember(id) { mutableStateOf(false) }
    val filtered = episodes.filter { query.isBlank() || it.number.contains(query) || it.name?.contains(query, true) == true }.let { if (descending) it.reversed() else it }
    val watchedCount = episodes.count { Rules.watched(library.history["$id:${it.ordinal}"]) }
    val downloads by top.anilibris.app.download.Downloads.state.collectAsStateWithLifecycle()
    ModalBottomSheet(onDismissRequest = vm::dismissEpisodes, containerColor = SurfaceDark, contentColor = TextPrimary, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(.88f).padding(horizontal = 16.dp)) {
            Panel(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text(release?.name?.main ?: "Серии", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Вышло ${episodes.size} · просмотрено $watchedCount", color = TextSecondary, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Panel(Modifier.weight(1f).height(50.dp), shape = CircleShape) {
                    Row(Modifier.fillMaxSize().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Search, null, Modifier.size(18.dp), tint = TextDim)
                        Box(Modifier.weight(1f).padding(start = 10.dp)) {
                            if (query.isEmpty()) Text("Номер или название серии", color = TextDim, fontSize = 13.sp)
                            BasicTextField(query, { query = it }, singleLine = true, textStyle = TextStyle(color = TextPrimary, fontSize = 13.sp), cursorBrush = SolidColor(MaterialTheme.colorScheme.primary), modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
                Panel(Modifier.size(50.dp).pressTap { descending = !descending }, shape = CircleShape) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.SwapVert, "Порядок серий", Modifier.size(22.dp), tint = AccentText) }
                }
            }
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
                items(filtered, key = { it.id.ifBlank { it.ordinal.toString() } }) { episode ->
                    val entry = library.history["$id:${episode.ordinal}"]
                    EpisodeRow(id, episode, Rules.watched(entry), entry, seen = Rules.seen(entry), posterUrl = imageUrl(release?.poster), downloaded = downloads[top.anilibris.app.download.Downloads.key(id, episode.ordinal)]?.done == true) { vm.openPlayer(id, episode.ordinal) }
                }
            }
        }
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun CollectionSheet(vm: MainViewModel, id: Int) {
    val library by vm.repo.library.collectAsStateWithLifecycle()
    ModalBottomSheet(onDismissRequest = vm::dismissCollection, containerColor = SurfaceDark, contentColor = TextPrimary) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp).padding(bottom = 30.dp)) { Text("Добавить в коллекцию", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 14.dp)); CollectionKind.entries.forEach { kind -> val selected = library.collections[kind.key]?.contains(id) == true; Surface(onClick = { vm.chooseCollection(id, kind) }, color = Color.Transparent, contentColor = TextPrimary, shape = RoundedCornerShape(12.dp)) { Row(Modifier.fillMaxWidth().padding(vertical = 13.dp, horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) { Icon(when (kind) { CollectionKind.WATCHING -> Icons.Rounded.PlayCircle; CollectionKind.PLANNED -> Icons.Rounded.Schedule; CollectionKind.WATCHED -> Icons.Rounded.CheckCircle; CollectionKind.FAVORITE -> Icons.Rounded.Bookmark; CollectionKind.POSTPONED -> Icons.Rounded.PauseCircle; CollectionKind.ABANDONED -> Icons.Rounded.Cancel }, null, Modifier.size(21.dp), tint = if (selected) MaterialTheme.colorScheme.primary else TextSecondary); Text(kind.title, fontSize = 14.sp, modifier = Modifier.weight(1f).padding(start = 13.dp)); if (selected) Icon(Icons.Rounded.Check, null, Modifier.size(19.dp), tint = AccentText) } } }; TextButton(onClick = { vm.chooseCollection(id, null) }, modifier = Modifier.align(Alignment.End)) { Text("УБРАТЬ ИЗ КОЛЛЕКЦИИ", fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp) } }
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun LoginSheet(vm: MainViewModel) {
    val auth by vm.repo.auth.collectAsStateWithLifecycle(); val context = LocalContext.current; val clipboard = LocalClipboardManager.current
    var mode by remember { mutableStateOf("password") }; var login by remember { mutableStateOf("") }; var password by remember { mutableStateOf("") }
    LaunchedEffect(auth.profile) { if (auth.profile != null) vm.onLoggedIn() }
    ModalBottomSheet(onDismissRequest = vm::dismissLogin, containerColor = SurfaceDark, contentColor = TextPrimary, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 34.dp)) {
            Text("С возвращением", style = MaterialTheme.typography.headlineMedium); Text("Твои коллекции и прогресс — всегда с тобой.", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp, bottom = 18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) { listOf("password" to "Пароль", "otp" to "По коду").forEach { (key, title) -> AppChip(title, selected = mode == key, onClick = { mode = key; vm.repo.cancelAuth() }) } }
            if (auth.error.isNotBlank()) Surface(color = MaterialTheme.colorScheme.error.copy(alpha = .12f), shape = RoundedCornerShape(11.dp), modifier = Modifier.fillMaxWidth().padding(top = 14.dp)) { Text(auth.error, color = MaterialTheme.colorScheme.error, fontSize = 11.sp, modifier = Modifier.padding(12.dp)) }
            when (mode) {
                "password" -> Column(Modifier.padding(top = 12.dp)) { OutlinedTextField(login, { login = it }, label = { Text("Логин или email") }, singleLine = true, modifier = Modifier.fillMaxWidth(), enabled = !auth.busy); OutlinedTextField(password, { password = it }, label = { Text("Пароль") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth().padding(top = 11.dp), enabled = !auth.busy); AppButton("Войти", Modifier.fillMaxWidth().padding(top = 13.dp), enabled = !auth.busy && login.isNotBlank() && password.isNotBlank()) { vm.login(login, password) }; Text("Пароль не сохраняется в приложении.", color = TextDim, fontSize = 10.sp, modifier = Modifier.padding(top = 12.dp)) }
                "otp" -> Column(Modifier.padding(top = 12.dp)) {
                    if (auth.otp == null) { Text("Получите одноразовый код и подтвердите вход на сайте aniliberty.top в браузере.", color = TextSecondary, fontSize = 12.sp); AppButton(if (auth.busy) "Получаем код…" else "Получить код", Modifier.fillMaxWidth().padding(top = 15.dp), enabled = !auth.busy, onClick = vm.repo::startOtp) }
                    else { val otp = auth.otp!!; Surface(color = SurfaceHigh, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) { Column(Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) { Text("Ваш код", color = TextSecondary, fontSize = 11.sp); Text(otp.code, fontSize = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = 6.sp, modifier = Modifier.padding(top = 8.dp)); Text("Ожидает подтверждения", color = AccentText, fontSize = 11.sp, modifier = Modifier.padding(top = 7.dp)) } }; Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) { AppGhostButton("Копировать", Modifier.weight(1f)) { clipboard.setText(AnnotatedString(otp.code)); vm.repo.message("Код скопирован") }; AppButton("Подтвердить", Modifier.weight(1.3f)) { if (!openExternal(context, OTP_DEVICE_URL)) vm.repo.message("Не удалось открыть браузер") } }; Text("После подтверждения вернитесь в приложение — вход выполнится автоматически.", color = TextDim, fontSize = 10.sp, modifier = Modifier.padding(top = 12.dp)) }
                }
            }
        }
    }
}
