package top.anilibris.app.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import top.anilibris.app.MainViewModel
import top.anilibris.app.data.Rules
import top.anilibris.app.data.imageUrl
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileEditSheet(vm: MainViewModel, onDismiss: () -> Unit) {
    val local by vm.repo.store.localProfile.collectAsStateWithLifecycle()
    val library by vm.repo.library.collectAsStateWithLifecycle()
    val auth by vm.repo.auth.collectAsStateWithLifecycle()
    val pickAvatar = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? -> uri?.let { vm.saveProfileImage(it, cover = false) } }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = SurfaceDark, contentColor = TextPrimary, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 34.dp)) {
            Text("Редактирование профиля", style = MaterialTheme.typography.titleLarge)


            // ---- avatar with pencil badge ----
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                AvatarStack(
                    avatarUrl = local.avatarPath?.let { Uri.fromFile(File(it)).toString() } ?: imageUrl(auth.profile?.avatar),
                    xpProgress = 0f,
                    levelLabel = null,
                    size = 96.dp,
                    pen = true,
                    ring = false,
                    onPen = { pickAvatar.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                )
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text("Аватар", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text("Нажмите карандаш, чтобы выбрать аватар. Всё хранится только на этом устройстве.", color = TextSecondary, fontSize = 10.5.sp, lineHeight = 14.sp, modifier = Modifier.padding(top = 4.dp))
                }
            }

            // ---- name & about ----
            OutlinedTextField(
                value = local.name.orEmpty(),
                onValueChange = { vm.repo.store.updateLocalProfile { p -> p.copy(name = it.take(40).ifBlank { null }) } },
                label = { Text("Имя") },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
            )
            OutlinedTextField(
                value = local.about,
                onValueChange = { vm.repo.store.updateLocalProfile { p -> p.copy(about = it.take(120)) } },
                label = { Text("О себе") },
                minLines = 2,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
            )


            // ---- privacy ----
            Surface(shape = RoundedCornerShape(10.dp), color = Color(0xFF5FD4A8).copy(alpha = .08f), contentColor = TextSecondary, border = BorderStroke(1.dp, Color(0xFF5FD4A8).copy(alpha = .2f)), modifier = Modifier.fillMaxWidth().padding(top = 18.dp)) {
                Row(Modifier.padding(13.dp)) {
                    Icon(Icons.Rounded.Lock, null, Modifier.size(16.dp), tint = Color(0xFF5FD4A8))
                    Column(Modifier.padding(start = 10.dp)) {
                        Text("Приватно и локально", color = Color(0xFFBFF4DF), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text("Свои изображения хранятся в закрытом каталоге приложения: не отправляются в сеть и удаляются вместе с приложением.", fontSize = 10.sp, lineHeight = 14.sp, modifier = Modifier.padding(top = 3.dp))
                    }
                }
            }

            CapsuleButton("Сохранить профиль", Modifier.fillMaxWidth().padding(top = 14.dp), onClick = onDismiss)
            CapsuleButton("Вернуться", Modifier.fillMaxWidth().padding(top = 10.dp), filled = false, onClick = onDismiss)
        }
    }
}

@Composable
private fun CoverButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(8.dp), color = Color.Black.copy(alpha = .42f), contentColor = Color.White, border = BorderStroke(1.dp, Color.White.copy(alpha = .16f))) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(13.dp))
            Text("  $label", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
        }
    }
}
