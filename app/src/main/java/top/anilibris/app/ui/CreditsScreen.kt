package top.anilibris.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.vector.ImageVector
import top.anilibris.app.MainViewModel

/** Ссылка-кнопка: бренд-кружок с инициалами или иконкой, название и адрес. */
private data class CreditLink(val title: String, val subtitle: String, val url: String, val badge: String?, val icon: ImageVector?, val color: Color)

private val TelegramBlue = Color(0xFF26A5E4)
private val VkBlue = Color(0xFF0077FF)
private val YouTubeRed = Color(0xFFFF0000)
private val BoostyOrange = Color(0xFFF15F2C)

private val teamLinks = listOf(
    CreditLink("Сайт проекта", "aniliberty.top", "https://aniliberty.top", null, Icons.Rounded.Language, Color(0xFFE53935)),
    CreditLink("Telegram-канал", "@aniliberty_tv", "https://t.me/aniliberty_tv", "TG", null, TelegramBlue),
    CreditLink("Новости разработчиков", "@AniLibria_Devs", "https://t.me/AniLibria_Devs", "TG", null, TelegramBlue),
    CreditLink("ВКонтакте", "vk.com/aniliberty", "https://vk.com/aniliberty", "VK", null, VkBlue),
    CreditLink("YouTube", "@anilibertytv", "https://www.youtube.com/@anilibertytv", "YT", null, YouTubeRed),
    CreditLink("Поддержать проект", "boosty.to/anilibriatv", "https://boosty.to/anilibriatv", "B", null, BoostyOrange),
)

private val apiLinks = listOf(
    CreditLink("Документация API v1", "aniliberty.top/api/docs/v1", "https://aniliberty.top/api/docs/v1", null, Icons.Rounded.Code, Color(0xFF607D8B)),
)

/** «Права и ссылки»: кто владеет контентом, как он попадает в приложение и где нас найти. */
@Composable
fun CreditsScreen(vm: MainViewModel) {
    val context = LocalContext.current
    fun open(url: String) { if (!openExternal(context, url)) vm.repo.message("Не удалось открыть ссылку") }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 120.dp)) {
        item { NativeBack("Права и ссылки", vm::back) }

        item { SectionHeading("Права на контент") }
        item {
            Panel(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                Column(Modifier.padding(horizontal = 18.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Аниме и озвучки принадлежат их правообладателям и команде AniLiberty.", color = TextPrimary, fontSize = 13.sp, lineHeight = 19.sp)
                    Text("Приложение не загружает, не хранит и не раздаёт видео. Каталог и потоки берутся из публичного API aniliberty.top. Скачанные серии лежат только на вашем устройстве для личного просмотра без сети.", color = TextSecondary, fontSize = 12.sp, lineHeight = 18.sp)
                    Text("Если вы правообладатель и считаете, что материал используется без разрешения, сообщите через сайт проекта.", color = TextSecondary, fontSize = 12.sp, lineHeight = 18.sp)
                }
            }
        }

        item { SectionHeading("Команда и каналы") }
        items(teamLinks) { link -> CreditLinkButton(link) { open(link.url) } }

        item { SectionHeading("Для разработчиков") }
        items(apiLinks) { link -> CreditLinkButton(link) { open(link.url) } }

        item {
            Text(
                "Приложение — независимый клиент каталога aniliberty.top. Оно не связано с командой AniLiberty и студией AniLibria.",
                color = TextDim, fontSize = 11.sp, lineHeight = 16.sp,
                modifier = Modifier.padding(top = 14.dp, start = 4.dp, end = 4.dp)
            )
        }
    }
}

@Composable
private fun CreditLinkButton(link: CreditLink, onClick: () -> Unit) {
    Panel(Modifier.fillMaxWidth().padding(bottom = 8.dp).pressTap(onClick = onClick)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(link.color), contentAlignment = Alignment.Center) {
                if (link.icon != null) Icon(link.icon, null, Modifier.size(22.dp), tint = Color.White)
                else Text(link.badge.orEmpty(), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.5.sp)
            }
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(link.title, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(link.subtitle, color = TextSecondary, fontSize = 11.sp, maxLines = 1)
            }
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(18.dp), tint = TextDim)
        }
    }
}
