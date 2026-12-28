package top.anilibris.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.*
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.delay
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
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
        val accountOpen by vm.accountVisible.collectAsStateWithLifecycle()
        AppHeader(auth.profile, localProfile.avatarPath, accountOpen, vm::toggleAccount) { ProfileMenu(vm) }
        Panel(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 8.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (state.offline) "${state.total} в сохранённом каталоге" else "${state.total} историй", color = TextSecondary, fontSize = 10.sp, maxLines = 1, modifier = Modifier.weight(1f))
                SortPicker(state.filter.sort) { key -> vm.repo.loadCatalog(true, state.filter.copy(sort = key)) }
                Spacer(Modifier.width(4.dp))
                ViewToggle(settings.catalogGrid) { value -> vm.repo.store.updateSettings { it.copy(catalogGrid = value) } }
                Spacer(Modifier.width(2.dp))
                Box(Modifier.size(38.dp).pressTap(onClick = vm::showFilters), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Tune, "Фильтры", Modifier.size(20.dp), tint = TextPrimary) }
            }
        }
        // Продолжить просмотр: карточка-панелька под управлением каталога.
        val continueEntry = remember(library.history) { library.history.values.filter { (it.opened || it.time > 0) && !it.watched }.maxByOrNull { it.updatedAt } }
        val continueRelease = continueEntry?.let { releases[it.releaseId] }
        var continueDismissed by rememberSaveable { mutableStateOf(false) }
        // Панелька уезжает вверх под шапку-панельку, когда список листают вниз, и возвращается у самого начала.
        val scrolledDown by remember { derivedStateOf { gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 24 } }
        AnimatedVisibility(
            visible = !continueDismissed && !scrolledDown && continueEntry != null && continueRelease != null,
            enter = expandVertically(mtween(380, easing = IosEasing), expandFrom = Alignment.Top) + slideInVertically(mtween(380, easing = IosEasing)) { -it } + fadeIn(mtween(260)),
            exit = shrinkVertically(mtween(360, easing = IosEasing), shrinkTowards = Alignment.Top) + slideOutVertically(mtween(360, easing = IosEasing)) { -it } + fadeOut(mtween(240))
        ) {
            val entry = continueEntry; val release = continueRelease
            if (entry != null && release != null) Panel(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) {
                // Тап по любой части, кроме «play» и крестика, — список серий. «play» — последняя просмотренная серия.
                Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    // Постер открывает тайтл, название и текст — список серий, «play» — продолжить, крестик — скрыть.
                    PosterArt(release, Modifier.size(54.dp, 74.dp).clip(RoundedCornerShape(14.dp)).pressTap { vm.openDetail(release.id) })
                    Column(Modifier.weight(1f).padding(start = 12.dp).pressTap { vm.openEpisodes(release.id) }) {
                        Text("Продолжить просмотр", color = AccentText, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(release.name.main, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
                        Text("${entry.ordinal.toInt()} серия", color = TextSecondary, fontSize = 10.sp, modifier = Modifier.padding(top = 4.dp))
                    }
                    Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary).pressTap { vm.continueRelease(release.id) }, contentAlignment = Alignment.Center) {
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
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 30.dp)) {
            Text("Твой идеальный вечер", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 6.dp))
            Text("Настроим каталог под тебя", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(start = 6.dp, top = 5.dp))

            FilterLabel("ЖАНРЫ")
            Panel(Modifier.fillMaxWidth()) {
                FlowRow(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    genres.genres.forEach { genre ->
                        AppChip(genre.name, selected = genre.id in filter.genres, onClick = { filter = filter.copy(genres = if (genre.id in filter.genres) filter.genres - genre.id else filter.genres + genre.id) })
                    }
                }
            }

            FilterLabel("ГОД ВЫХОДА")
            Panel(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterYearField(filter.from, "Год от", Modifier.weight(1f)) { filter = filter.copy(from = it) }
                    FilterYearField(filter.to, "Год до", Modifier.weight(1f)) { filter = filter.copy(to = it) }
                }
            }

            FilterLabel("СТАТУС")
            Panel(Modifier.fillMaxWidth().pressTap { filter = filter.copy(ongoing = !filter.ongoing) }) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 14.dp)) {
                        Text("Только онгоинги", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text("Истории, где серии ещё выходят", color = TextSecondary, fontSize = 10.sp, modifier = Modifier.padding(top = 4.dp))
                    }
                    PanelSwitch(filter.ongoing)
                }
            }

            Row(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CapsuleButton("Сбросить", Modifier.weight(1f), filled = false) { filter = CatalogFilter() }
                CapsuleButton("Показать", Modifier.weight(1.4f)) { vm.applyFilter(filter) }
            }
        }
    }
}

@Composable private fun FilterLabel(text: String) {
    Text(text, color = AccentText, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 18.dp, bottom = 8.dp, start = 4.dp))
}

@Composable private fun FilterYearField(value: String, label: String, modifier: Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(
        value, { onChange(it.filter(Char::isDigit).take(4)) },
        label = { Text(label) }, modifier = modifier, singleLine = true,
        shape = RoundedCornerShape(16.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
    )
}

private val sortOptions = listOf("FRESH_AT_DESC" to "Обновления", "RATING_DESC" to "Популярные", "YEAR_DESC" to "Сначала новые")

/** Выбор сортировки: панелька в стиле приложения вместо системного меню Android. */
@Composable private fun SortPicker(current: String, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    var show by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val offset = remember(density) { with(density) { IntOffset(18.dp.roundToPx(), 22.dp.roundToPx()) } }
    LaunchedEffect(open) { if (open) show = true }
    LaunchedEffect(show) { if (!show && open) { delay(200); open = false } }
    val label = sortOptions.firstOrNull { it.first == current }?.second ?: "Обновления"
    Box {
        Row(Modifier.pressTap { open = true }.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = AccentText, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Icon(Icons.Rounded.ArrowDropDown, null, Modifier.size(16.dp), tint = AccentText)
        }
        if (open) Popup(
            alignment = Alignment.TopEnd,
            offset = offset,
            onDismissRequest = { show = false },
            properties = PopupProperties(focusable = true)
        ) {
            // Отступ 18dp нужен, чтобы тень панельки не обрезалась границами окна.
            AnimatedVisibility(
                visible = show,
                enter = fadeIn(mtween(180)) + scaleIn(initialScale = .92f, transformOrigin = TransformOrigin(1f, 0f), animationSpec = mtween(260, easing = IosEasing)),
                exit = fadeOut(mtween(160)) + scaleOut(targetScale = .92f, transformOrigin = TransformOrigin(1f, 0f), animationSpec = mtween(180))
            ) {
                Box(Modifier.padding(18.dp)) {
                    Panel(Modifier.width(214.dp)) {
                        Column(Modifier.padding(8.dp)) {
                            sortOptions.forEach { (key, title) ->
                                val selected = key == current
                                Row(
                                    Modifier.fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = .12f) else Color.Transparent)
                                        .pressTap {
                                            if (!selected) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            show = false
                                            onPick(key)
                                        }
                                        .padding(horizontal = 14.dp, vertical = 13.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(title, fontSize = 13.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold, color = if (selected) MaterialTheme.colorScheme.primary else TextPrimary, modifier = Modifier.weight(1f))
                                    if (selected) Icon(Icons.Rounded.Check, null, Modifier.size(18.dp), tint = AccentText)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
