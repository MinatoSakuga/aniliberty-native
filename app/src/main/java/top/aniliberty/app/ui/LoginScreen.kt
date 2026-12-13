package top.aniliberty.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import top.aniliberty.app.MainViewModel

/**
 * Полноэкранный вход при запуске приложения: пароль или одноразовый код.
 * Без входа через VK. Можно пропустить и войти позже из настроек.
 */
@Composable
fun LoginScreen(vm: MainViewModel, onSkip: () -> Unit) {
    val auth by vm.repo.auth.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var mode by remember { mutableStateOf("password") }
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
            Text("AniLiberty", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = TextPrimary, modifier = Modifier.padding(top = 14.dp))
            Text(
                "Войдите, чтобы синхронизировать избранное и прогресс",
                color = TextSecondary, fontSize = 12.sp, textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp, bottom = 22.dp)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                AppChip("Пароль", selected = mode == "password") { mode = "password"; vm.repo.cancelAuth() }
                AppChip("Код из почты", selected = mode == "otp") { mode = "otp"; vm.repo.cancelAuth() }
            }
            if (auth.error.isNotBlank()) Surface(color = MaterialTheme.colorScheme.error.copy(alpha = .12f), shape = RoundedCornerShape(11.dp), modifier = Modifier.fillMaxWidth().padding(top = 14.dp)) {
                Text(auth.error, color = MaterialTheme.colorScheme.error, fontSize = 11.sp, modifier = Modifier.padding(12.dp))
            }
            when (mode) {
                "password" -> Column(Modifier.padding(top = 12.dp).fillMaxWidth()) {
                    OutlinedTextField(login, { login = it }, label = { Text("Логин или email") }, singleLine = true, modifier = Modifier.fillMaxWidth(), enabled = !auth.busy)
                    OutlinedTextField(password, { password = it }, label = { Text("Пароль") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth().padding(top = 11.dp), enabled = !auth.busy)
                    AppButton("Войти", Modifier.fillMaxWidth().padding(top = 13.dp), enabled = !auth.busy && login.isNotBlank() && password.isNotBlank()) { vm.login(login, password) }
                    Text("Пароль отправляется только на aniliberty.top и не сохраняется в приложении.", color = TextDim, fontSize = 10.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
                }
                "otp" -> Column(Modifier.padding(top = 12.dp).fillMaxWidth()) {
                    if (auth.otp == null) {
                        Text("Получите одноразовый код и подтвердите вход на официальном сайте AniLiberty в браузере.", color = TextSecondary, fontSize = 12.sp, textAlign = TextAlign.Center)
                        AppButton(if (auth.busy) "Получаем код…" else "Получить код", Modifier.fillMaxWidth().padding(top = 15.dp), enabled = !auth.busy, onClick = vm.repo::startOtp)
                    } else {
                        val otp = auth.otp!!
                        Surface(color = SurfaceHigh, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Ваш код", color = TextSecondary, fontSize = 11.sp)
                                Text(otp.code, fontSize = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = 6.sp, modifier = Modifier.padding(top = 8.dp))
                                Text("Ожидает подтверждения", color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, modifier = Modifier.padding(top = 7.dp))
                            }
                        }
                        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            AppGhostButton("Копировать", Modifier.weight(1f)) { clipboard.setText(AnnotatedString(otp.code)); vm.repo.message("Код скопирован") }
                            AppButton("Подтвердить", Modifier.weight(1.3f)) { if (!openExternal(context, OTP_DEVICE_URL)) vm.repo.message("Не удалось открыть браузер") }
                        }
                        Text("После подтверждения вернитесь в приложение — вход выполнится автоматически.", color = TextDim, fontSize = 10.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
                    }
                }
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
