package top.anilibris.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.text.BasicTextField
import top.anilibris.app.MainViewModel
import top.anilibris.app.Screen

/**
 * Меню профиля внутри раскрывающейся шапки.
 * «Редактировать профиль» открывает блок с именем: график при этом сворачивается до заголовка,
 * а кнопка меняется на «Сохранить профиль». Имя хранится только на этом устройстве.
 */
@Composable
fun ProfileMenu(vm: MainViewModel) {
    val auth by vm.repo.auth.collectAsStateWithLifecycle()
    val profile = auth.profile
    val local by vm.repo.store.localProfile.collectAsStateWithLifecycle()
    var editing by rememberSaveable { mutableStateOf(false) }
    var statsOpen by rememberSaveable { mutableStateOf(true) }
    var confirmLogout by remember { mutableStateOf(false) }
    val statsVisible = statsOpen && !editing

    // Колонка обязательна: AnimatedVisibility раскладывает детей друг над другом, как Box.
    Column(Modifier.fillMaxWidth()) {
        ProfileStatsPanel(vm, Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp), expanded = statsVisible) { statsOpen = !statsOpen }
        Panel(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 8.dp)) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CapsuleButton(if (editing) "Сохранить профиль" else "Редактировать профиль", Modifier.fillMaxWidth()) { editing = !editing }
                AnimatedVisibility(
                    visible = editing,
                    enter = expandVertically(mtween(380, easing = IosEasing), expandFrom = Alignment.Top) + fadeIn(mtween(260)),
                    exit = shrinkVertically(mtween(340, easing = IosEasing), shrinkTowards = Alignment.Top) + fadeOut(mtween(180))
                ) {
                    Panel(Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth().padding(16.dp)) {
                            Text("Имя", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            BasicTextField(
                                value = local.name.orEmpty(),
                                onValueChange = { v -> vm.repo.store.updateLocalProfile { p -> p.copy(name = v.take(40).ifBlank { null }) } },
                                singleLine = true,
                                textStyle = TextStyle(color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                                decorationBox = { inner ->
                                    Box {
                                        if (local.name.isNullOrEmpty()) Text("Ваше имя", color = TextDim, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                        inner()
                                    }
                                }
                            )
                            Text("Имя хранится только на этом устройстве.", color = TextDim, fontSize = 10.5.sp, modifier = Modifier.padding(top = 10.dp))
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CapsuleButton("История", Modifier.weight(1f), filled = false) { vm.navigate(Screen.HISTORY) }
                    if (profile != null) CapsuleButton("Выйти", Modifier.weight(1f), filled = false) { confirmLogout = true }
                    else CapsuleButton("Войти", Modifier.weight(1f)) { vm.dismissAccount(); vm.openLogin() }
                }
            }
        }
    }
    if (confirmLogout) AlertDialog(
        onDismissRequest = { confirmLogout = false },
        containerColor = SurfaceDark, titleContentColor = TextPrimary, textContentColor = TextSecondary,
        title = { Text("Выйти из аккаунта?") },
        text = { Text("Данные останутся в AniLiberty. Вернётся гостевой профиль.") },
        confirmButton = { TextButton(onClick = { confirmLogout = false; vm.dismissAccount(); vm.repo.logout() }) { Text("ВЫЙТИ", fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text("ОТМЕНА", fontWeight = FontWeight.Bold) } }
    )
}
