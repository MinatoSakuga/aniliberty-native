package top.anilibris.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import top.anilibris.app.MainViewModel

/**
 * Полноэкранный вход при запуске приложения: логин и пароль.
 * Можно пропустить и войти позже из настроек.
 */
@Composable
fun LoginScreen(vm: MainViewModel, onSkip: () -> Unit) {
    val auth by vm.repo.auth.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var login by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    LaunchedEffect(auth.profile) { if (auth.profile != null) vm.onLoggedIn() }

    Box(Modifier.fillMaxSize().background(Bg)) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 26.dp).padding(bottom = 150.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Brand(Modifier.size(54.dp))
            Text("AniLibris", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = TextPrimary, modifier = Modifier.padding(top = 14.dp))
            Text(
                "Войдите, чтобы синхронизировать избранное и прогресс",
                color = TextSecondary, fontSize = 12.sp, textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp, bottom = 22.dp)
            )
            if (auth.error.isNotBlank()) Surface(color = MaterialTheme.colorScheme.error.copy(alpha = .12f), shape = RoundedCornerShape(11.dp), modifier = Modifier.fillMaxWidth().padding(top = 14.dp)) {
                Text(auth.error, color = MaterialTheme.colorScheme.error, fontSize = 11.sp, modifier = Modifier.padding(12.dp))
            }
            Column(Modifier.padding(top = 12.dp).fillMaxWidth()) {
                OutlinedTextField(login, { login = it }, label = { Text("Логин или email") }, singleLine = true, modifier = Modifier.fillMaxWidth(), enabled = !auth.busy)
                OutlinedTextField(password, { password = it }, label = { Text("Пароль") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth().padding(top = 11.dp), enabled = !auth.busy)
                AppButton(if (auth.busy) "Входим…" else "Войти", Modifier.fillMaxWidth().padding(top = 13.dp), enabled = !auth.busy && login.isNotBlank() && password.isNotBlank()) { vm.login(login, password) }
                Text("Пароль не сохраняется в приложении.", color = TextDim, fontSize = 10.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 26.dp, vertical = 26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "Нет аккаунта? Регистрация на aniliberty.top",
                color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable { if (!openExternal(context, "https://aniliberty.top")) vm.repo.message("Не удалось открыть браузер") }.padding(6.dp)
            )
            AppGhostButton("Продолжить без входа", Modifier.fillMaxWidth().padding(top = 10.dp), onClick = onSkip)
        }
    }
}
