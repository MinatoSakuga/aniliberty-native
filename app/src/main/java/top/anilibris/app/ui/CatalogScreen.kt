package top.anilibris.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import top.anilibris.app.MainViewModel
import top.anilibris.app.data.*

@Composable fun CatalogScreen(vm: MainViewModel) {
    val state by vm.repo.catalog.collectAsStateWithLifecycle(); val releases by vm.repo.releases.collectAsStateWithLifecycle(); val details by vm.repo.details.collectAsStateWithLifecycle(); val library by vm.repo.library.collectAsStateWithLifecycle(); val settings by vm.repo.settings.collectAsStateWithLifecycle(); val home by vm.repo.home.collectAsStateWithLifecycle()
    val auth by vm.repo.auth.collectAsStateWithLifecycle(); val localProfile by vm.repo.store.localProfile.collectAsStateWithLifecycle()
    val gridState = rememberLazyGridState()
    LaunchedEffect(Unit) { vm.repo.refreshHome(); if (vm.repo.catalog.value.ids.isEmpty()) vm.repo.loadCatalog() }
    LaunchedEffect(gridState, state.ids.size) { snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collect { last -> if (last >= state.ids.size - 6 && !state.loading && state.page < state.pages) vm.repo.loadCatalog(false) } }
    Column(Modifier.fillMaxSize()) {
        // Главная теперь — каталог: логотип и название AniLibris вместо заголовка, аватар аккаунта справа.
        AppHeader(auth.profile, localProfile.avatarPath, vm::toggleAccount)
        // Меню профиля выдвигается вниз из-под шапки; остальное содержимое плавно сдвигается.
        val accountOpen by vm.accountVisible.collectAsStateWithLifecycle()
        AnimatedVisibility(
            visible = accountOpen,
            enter = expandVertically(mtween(440, easing = IosEasing), expandFrom = Alignment.Top) + slideInVertically(mtween(440, easing = IosEasing)) { -it },
            exit = shrinkVertically(mtween(320, easing = IosEasing), shrinkTowards = Alignment.Top) + slideOutVertically(mtween(320, easing = IosEasing)) { -it } + fadeOut(mtween(220))
        ) { ProfileMenu(vm) }
        Panel(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 8.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (state.offline) "${state.total} в сохранённом каталоге" else "${state.total} историй", color = TextSecondary, fontSize = 10.sp, maxLines = 1, modifier = Modifier.weight(1f))
                var sortMenu by remember { mutableStateOf(false) }
                Row(Modifier.pressTap { sortMenu = true }.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(when (state.filter.sort) { "YEAR_DESC" -> "Сначала новые"; "RATING_DESC" -> "Популярные"; else -> "Обновления" }, color = MaterialTheme.colorScheme.primary, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Icon(Icons.Rounded.ArrowDropDown, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                }
                DropdownMenu(sortMenu, { sortMenu = false }) { listOf("FRESH_AT_DESC" to "Обновления", "RATING_DESC" to "Популярные", "YEAR_DESC" to "Сначала новые").forEach { (key, title) -> DropdownMenuItem(text = { Text(title) }, onClick = { sortMenu = false; vm.repo.loadCatalog(true, state.filter.copy(sort = key)) }) } }
                Spacer(Modifier.width(4.dp))
                ViewToggle(settings.catalogGrid) { value -> vm.repo.store.updateSettings { it.copy(catalogGrid = value) } }
                Spacer(Modifier.width(2.dp))
                Box(Modifier.size(38.dp).pressTap(onClick = vm::showFilters), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Tune, "Фильтры", Modifier.size(20.dp), tint = TextPrimary) }
            }
        }
        // Продолжить просмотр: карточка-панелька под управлением каталога.
        val continueEntry = library.history.values.filter { (it.opened || it.time > 0) && !it.watched }.maxByOrNull { it.updatedAt }
        val continueRelease = continueEntry?.let { releases[it.releaseId] }
        var continueDismissed by rememberSaveable { mutableStateOf(false) }
        if (!continueDismissed && continueEntry != null && continueRelease != null) {
            Panel(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) {
                Row(Modifier.fillMaxWidth().pressTap { vm.openEpisodes(continueRelease.id) }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    PosterArt(continueRelease, Modifier.size(54.dp, 74.dp).clip(RoundedCornerShape(14.dp)))
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text("Продолжить просмотр", color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(continueRelease.name.main, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
                        Text("${continueEntry.ordinal.toInt()} серия", color = TextSecondary, fontSize = 10.sp, modifier = Modifier.padding(top = 4.dp))
                    }
                    Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.PlayArrow, "Смотреть", Modifier.size(24.dp), tint = Color.White)
                    }
                    Box(Modifier.padding(start = 6.dp).size(32.dp).pressTap(onClick = { continueDismissed = true }), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Close, "Скрыть", Modifier.size(19.dp), tint = TextSecondary)
                    }
                }
            }
        }
        if (state.loading && state.ids.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() } else LazyVerticalGrid(columns = GridCells.Fixed(if (settings.catalogGrid) 2 else 1), state = gridState, modifier = Modifier.weight(1f).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(if (settings.catalogGrid) 12.dp else 3.dp), contentPadding = PaddingValues(bottom = 120.dp)) {
            items(state.ids, key = { it }) { id -> releases[id]?.let { ReleaseCard(it, settings.catalogGrid, Rules.releasedEpisodes(details[id]).size, library.collections["favorite"]?.contains(id) == true, { vm.openDetail(id) }, { vm.openEpisodes(id) }, { vm.repo.toggleFavorite(id) }) } }
            if (state.loading) item(span = { GridItemSpan(maxLineSpan) }) { Box(Modifier.fillMaxWidth().padding(18.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(25.dp), strokeWidth = 2.dp) } }
        }
    }
}
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable fun FilterSheet(vm: MainViewModel) {
    val state by vm.repo.catalog.collectAsStateWithLifecycle(); val genres by vm.repo.home.collectAsStateWithLifecycle()
    var filter by remember { mutableStateOf(state.filter) }
    ModalBottomSheet(onDismissRequest = vm::dismissFilters, containerColor = SurfaceDark, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp).padding(bottom = 30.dp)) {
            Text("Твой идеальный вечер", style = MaterialTheme.typography.titleLarge); Text("Настроим каталог под тебя", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 5.dp, bottom = 12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) { genres.genres.forEach { genre -> AppChip(genre.name, selected = genre.id in filter.genres, onClick = { filter = filter.copy(genres = if (genre.id in filter.genres) filter.genres - genre.id else filter.genres + genre.id) }) } }
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) { OutlinedTextField(filter.from, { filter = filter.copy(from = it.filter(Char::isDigit).take(4)) }, label = { Text("Год от") }, modifier = Modifier.weight(1f), singleLine = true); OutlinedTextField(filter.to, { filter = filter.copy(to = it.filter(Char::isDigit).take(4)) }, label = { Text("Год до") }, modifier = Modifier.weight(1f), singleLine = true) }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) { Text("Только онгоинги", modifier = Modifier.weight(1f)); Switch(filter.ongoing, { filter = filter.copy(ongoing = it) }) }
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { AppGhostButton("Сбросить", Modifier.weight(1f)) { filter = CatalogFilter() }; AppButton("Показать", Modifier.weight(1.4f)) { vm.applyFilter(filter) } }
        }
    }
}
