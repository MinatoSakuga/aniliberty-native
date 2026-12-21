package top.anilibris.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import top.anilibris.app.MainViewModel
import top.anilibris.app.Screen

/** Меню профиля: выдвигается из-под шапки-панельки; кнопки — такие же панельки. */
@Composable
fun ProfileMenu(vm: MainViewModel) {
    val auth by vm.repo.auth.collectAsStateWithLifecycle()
    val profile = auth.profile
    var editProfile by remember { mutableStateOf(false) }
    var confirmLogout by remember { mutableStateOf(false) }
    // Колонка обязательна: AnimatedVisibility раскладывает детей друг над другом, как Box.
    Column(Modifier.fillMaxWidth()) {
    ProfileStatsPanel(vm, Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp))
    // Кнопки профиля — капсулы в стиле фильтров: белые и красные.
    Panel(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 8.dp)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            CapsuleButton("Редактировать профиль", Modifier.fillMaxWidth()) { editProfile = true }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CapsuleButton("История", Modifier.weight(1f), filled = false) { vm.navigate(Screen.HISTORY) }
                if (profile != null) CapsuleButton("Выйти", Modifier.weight(1f), filled = false) { confirmLogout = true }
                else CapsuleButton("Войти", Modifier.weight(1f)) { vm.dismissAccount(); vm.openLogin() }
            }
        }
    }
    }
    if (editProfile) ProfileEditSheet(vm) { editProfile = false }
    if (confirmLogout) AlertDialog(
        onDismissRequest = { confirmLogout = false },
        containerColor = SurfaceDark, titleContentColor = TextPrimary, textContentColor = TextSecondary,
        title = { Text("Выйти из аккаунта?") },
        text = { Text("Данные останутся в AniLiberty. Вернётся гостевой профиль.") },
        confirmButton = { TextButton(onClick = { confirmLogout = false; vm.dismissAccount(); vm.repo.logout() }) { Text("ВЫЙТИ", fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text("ОТМЕНА", fontWeight = FontWeight.Bold) } }
    )
}

@Composable
private fun ProfileTile(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Panel(modifier.height(84.dp).pressTap(onClick = onClick)) {
        Column(Modifier.fillMaxSize().padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
            Text(label, color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, lineHeight = 13.sp, maxLines = 2, modifier = Modifier.padding(top = 7.dp))
        }
    }
}
