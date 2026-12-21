package top.anilibris.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import top.anilibris.app.MainViewModel
import top.anilibris.app.data.*

@Composable fun SearchScreen(vm: MainViewModel) {
    val state by vm.repo.search.collectAsStateWithLifecycle(); val releases by vm.repo.releases.collectAsStateWithLifecycle(); val details by vm.repo.details.collectAsStateWithLifecycle(); val library by vm.repo.library.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        PageTitle("Поиск", "Та самая история — в паре слов от тебя")
        Panel(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Search, null, Modifier.size(22.dp), tint = TextDim)
                BasicTextField(
                    state.query, vm.repo::search,
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                    textStyle = LocalTextStyle.current.copy(color = TextPrimary, fontSize = 14.sp),
                    singleLine = true, cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    decorationBox = { inner -> Box(Modifier.padding(vertical = 13.dp)) { if (state.query.isEmpty()) Text("Найти своё аниме…", color = TextDim, fontSize = 14.sp); inner() } }
                )
                Box(Modifier.size(32.dp).pressTap(onClick = vm.repo::clearSearch), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Close, "Очистить поиск", Modifier.size(20.dp), tint = TextSecondary) }
            }
        }
        if (state.query.isBlank()) LazyColumn(contentPadding = PaddingValues(bottom = 120.dp)) {
            if (library.searches.isNotEmpty()) item { SuggestPanel("Недавно искали", library.searches) { query -> vm.repo.search(query) } }
            item { SuggestPanel("Попробуй найти", listOf("Фрирен", "Киберпанк", "Хоримия")) { query -> vm.repo.search(query) } }
            item { SectionHeading("Сейчас выбирают") }; items(vm.repo.home.value.popular.take(6)) { id -> releases[id]?.let { SearchRow(it, Rules.releasedEpisodes(details[id]).size, { vm.repo.rememberSearch(); vm.openDetail(id) }, { vm.openEpisodes(id) }) } }
        } else LazyColumn(Modifier.padding(top = 6.dp), contentPadding = PaddingValues(bottom = 120.dp)) {
            item { Row(Modifier.padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) { Text(if (state.remote) "Найдено: ${state.ids.size}" else "В сохранённом каталоге: ${state.ids.size}", color = TextSecondary, fontSize = 11.sp); if (state.loading) { Spacer(Modifier.width(10.dp)); CircularProgressIndicator(Modifier.size(13.dp), strokeWidth = 1.5.dp) } } }
            if (state.ids.any { releases[it]?.ageRating?.adult == true }) item { Surface(color = SurfaceDark, shape = RoundedCornerShape(11.dp), modifier = Modifier.padding(bottom = 10.dp)) { Text("По запросу показаны все совпадения, включая 18+.", color = TextSecondary, fontSize = 10.sp, modifier = Modifier.padding(11.dp)) } }
            items(state.ids, key = { it }) { id -> releases[id]?.let { SearchRow(it, Rules.releasedEpisodes(details[id]).size, { vm.repo.rememberSearch(); vm.openDetail(id) }, { vm.openEpisodes(id) }) } }
            if (!state.loading && state.ids.isEmpty()) item { EmptyState(Icons.Rounded.SearchOff, "Пока не нашли", "Попробуйте другое название или проверьте написание.") }
        }
    }
}
@Composable private fun SearchRow(release: Release, count: Int, open: () -> Unit, episodes: () -> Unit) { Surface(onClick = open, color = androidx.compose.ui.graphics.Color.Transparent, contentColor = TextPrimary, modifier = Modifier.fillMaxWidth()) { Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) { PosterArt(release, Modifier.size(78.dp, 109.dp).clip(RoundedCornerShape(8.dp))); Column(Modifier.weight(1f).padding(start = 13.dp, top = 12.dp)) { Row(verticalAlignment = Alignment.CenterVertically) { Text(release.name.main, fontSize = 13.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, modifier = Modifier.weight(1f, fill = false), maxLines = 2); if (release.ageRating.adult) SmallBadge("18+", Modifier.padding(start = 7.dp), MaterialTheme.colorScheme.primary) }; Text("${release.year ?: "—"} · ${release.type?.description ?: "TV"}", color = TextSecondary, fontSize = 10.sp, modifier = Modifier.padding(top = 5.dp)); TextButton(onClick = episodes, contentPadding = PaddingValues(0.dp), modifier = Modifier.height(29.dp)) { Icon(Icons.Rounded.VideoLibrary, null, Modifier.size(13.dp)); Text((if (count > 0) "  Все $count серии" else "  Серии").uppercase(), fontSize = 10.sp, fontWeight = FontWeight.Bold) } }; Icon(Icons.Rounded.ChevronRight, null, Modifier.size(18.dp), tint = TextDim) } } }

/** Подсказки в панельке: заголовок и скруглённые чипы внутри. */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun SuggestPanel(title: String, queries: List<String>, onPick: (String) -> Unit) {
    Panel(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp)) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
                queries.forEach { q -> AppChip(q, onClick = { onPick(q) }) }
            }
        }
    }
}
