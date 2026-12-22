package top.anilibris.app

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import top.anilibris.app.data.*
import top.anilibris.app.notifications.EpisodeNotifications
import java.io.File

enum class Screen { CATALOG, LIBRARY, SCHEDULE, SEARCH, SETTINGS, HISTORY, DOWNLOADS, CREDITS }
class MainViewModel(application: Application) : AndroidViewModel(application) {
    val repository = (application as AniLibrisApplication).container.repository
    val repo get() = repository
    private val _screen = MutableStateFlow(Screen.CATALOG); val screen = _screen.asStateFlow()
    private val _detailId = MutableStateFlow<Int?>(null); val detailId = _detailId.asStateFlow()
    private val _episodeSheet = MutableStateFlow<Int?>(null); val episodeSheet = _episodeSheet.asStateFlow()
    private val _collectionMenu = MutableStateFlow<Int?>(null); val collectionMenu = _collectionMenu.asStateFlow()
    private val _loginVisible = MutableStateFlow(false); val loginVisible = _loginVisible.asStateFlow()
    private val _accountVisible = MutableStateFlow(false); val accountVisible = _accountVisible.asStateFlow()
    private var lastTab = Screen.CATALOG
    private val _filterVisible = MutableStateFlow(false); val filterVisible = _filterVisible.asStateFlow()
    private val _player = MutableStateFlow<PlayerRequest?>(null); val player = _player.asStateFlow()
    private val _playerLoading = MutableStateFlow(false); val playerLoading = _playerLoading.asStateFlow()
    private val _libraryTab = MutableStateFlow("favorite"); val libraryTab = _libraryTab.asStateFlow()
    private val _scheduleDay = MutableStateFlow(java.time.LocalDate.now().dayOfWeek.value - 1); val scheduleDay = _scheduleDay.asStateFlow()
    private var playerJob: Job? = null
    private var lastCollectionTab = "watching"
    // Открытая страница тайтла запоминается для каждой вкладки: вернулись — там же, где были.
    private val tabDetails = mutableMapOf<Screen, Int>()
    val canBack get() = _detailId.value != null || _screen.value !in listOf(Screen.CATALOG, Screen.LIBRARY, Screen.SCHEDULE, Screen.SETTINGS)
    private val _offline = MutableStateFlow(!hasInternet())
    /** Нет интернета: приложение показывает только скачанные тайтлы. */
    val offline = _offline.asStateFlow()
    private fun hasInternet(): Boolean {
        val cm = getApplication<Application>().getSystemService(android.net.ConnectivityManager::class.java) ?: return true
        return cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }
    init {
        repository.start()
        val cm = getApplication<Application>().getSystemService(android.net.ConnectivityManager::class.java)
        cm?.registerDefaultNetworkCallback(object : android.net.ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: android.net.Network, caps: android.net.NetworkCapabilities) {
                _offline.value = !caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
            }
            override fun onLost(network: android.net.Network) { _offline.value = !hasInternet() }
        })
    }
    private fun tabOf(s: Screen): Screen = when (s) { Screen.SEARCH -> lastTab; Screen.HISTORY, Screen.DOWNLOADS, Screen.CREDITS -> Screen.SETTINGS; else -> s }
    /** Переключение вкладки нижней панели. Тап по активной вкладке — возврат к её корню. */
    fun switchTab(target: Screen) {
        val current = tabOf(_screen.value)
        if (target == current) { tabDetails.remove(current); navigate(target); return }
        val open = _detailId.value
        if (open != null) tabDetails[current] = open else tabDetails.remove(current)
        navigate(target)
        _detailId.value = tabDetails.remove(target)
    }
    fun navigate(screen: Screen) {
        _detailId.value = null
        _accountVisible.value = false
        if (screen in listOf(Screen.CATALOG, Screen.LIBRARY, Screen.SCHEDULE, Screen.SETTINGS)) lastTab = screen
        if (screen == Screen.LIBRARY) {
            // Bottom-bar «Избранное»: a second tap while already on the favorites tab flips the order.
            if (_screen.value == Screen.LIBRARY && _libraryTab.value == "favorite") toggleFavoriteDirection()
            else _libraryTab.value = "favorite"
        }
        _screen.value = screen
        if (screen == Screen.CATALOG && repo.catalog.value.ids.isEmpty()) repo.loadCatalog()
    }
    fun openDetail(id: Int) { _episodeSheet.value = null; _detailId.value = id; viewModelScope.launch { runCatching { repo.ensureDetail(id) }.onFailure { repo.message("Показаны сохранённые серии. Проверьте интернет для обновления.") } } }
    fun closeDetail() { _detailId.value = null }
    fun back() { when { _detailId.value != null -> _detailId.value = null; else -> _screen.value = lastTab } }
    fun openEpisodes(id: Int) { _episodeSheet.value = id; repo.clearEpisodeUpdate(id); viewModelScope.launch { runCatching { repo.ensureDetail(id) } } }
    fun dismissEpisodes() { _episodeSheet.value = null }
    fun openCollection(id: Int) { _collectionMenu.value = id }
    fun dismissCollection() { _collectionMenu.value = null }
    fun chooseCollection(id: Int, kind: CollectionKind?) { repo.setCollection(id, kind); _collectionMenu.value = null }
    fun showFilters() { _filterVisible.value = true }
    fun dismissFilters() { _filterVisible.value = false }
    fun applyFilter(filter: CatalogFilter) { _filterVisible.value = false; repo.loadCatalog(true, filter) }
    fun selectLibraryTab(key: String) {
        if (key == "favorite" && _libraryTab.value == "favorite") { toggleFavoriteDirection(); return }
        _libraryTab.value = key
        if (key != "favorite") lastCollectionTab = key
    }
    fun toggleFavoriteDirection() {
        val next = !repo.settings.value.favoritesNewestFirst
        repo.store.updateSettings { it.copy(favoritesNewestFirst = next) }
        repo.message(if (next) "Избранное: сначала последние добавленные" else "Избранное: сначала первые добавленные")
    }
    fun toggleScheduleView() {
        repo.store.updateSettings { it.copy(scheduleGrid = !it.scheduleGrid) }
    }
    fun saveProfileImage(uri: Uri, cover: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val app = getApplication<Application>()
                val file = File(app.filesDir, if (cover) "profile_cover.local" else "profile_avatar.local")
                app.contentResolver.openInputStream(uri)?.use { input -> file.outputStream().use { input.copyTo(it) } } ?: error("stream")
                repo.store.updateLocalProfile { if (cover) it.copy(coverPath = file.absolutePath) else it.copy(avatarPath = file.absolutePath) }
                repo.message(if (cover) "Обложка сохранена на этом устройстве" else "Аватар сохранён на этом устройстве")
            }.onFailure { repo.message("Не удалось загрузить изображение") }
        }
    }
    fun resetProfileImages() {
        val app = getApplication<Application>()
        File(app.filesDir, "profile_cover.local").delete(); File(app.filesDir, "profile_avatar.local").delete()
        repo.store.updateLocalProfile { LocalProfile() }
        repo.message("Локальные изображения профиля сброшены")
    }
    fun selectDay(day: Int) { _scheduleDay.value = day }
    fun openLogin() { _loginVisible.value = true }
    /** Меню профиля выдвигается под шапкой каталога. */
    fun openAccount() { if (_screen.value != Screen.CATALOG) navigate(Screen.CATALOG); _accountVisible.value = true }
    fun toggleAccount() { if (_accountVisible.value) _accountVisible.value = false else openAccount() }
    fun dismissAccount() { _accountVisible.value = false }
    fun dismissLogin() { repo.cancelAuth(); _loginVisible.value = false }
    fun onLoggedIn() { _loginVisible.value = false; repo.message("Вы вошли в AniLibris") }
    fun login(login: String, password: String) = viewModelScope.launch { runCatching { repo.login(login, password) }.onSuccess { onLoggedIn() } }
    /** Серия скачана и готова к просмотру без сети. Живое состояние загрузчика главнее записи на диске. */
    fun isDownloaded(releaseId: Int, ordinal: Double): Boolean {
        val live = top.anilibris.app.download.Downloads.state.value[top.anilibris.app.download.Downloads.key(releaseId, ordinal)]
        if (live != null) return live.done
        return top.anilibris.app.download.OfflineStore.load(getApplication(), releaseId)?.episodes
            ?.any { it.episode.ordinal == ordinal && it.completed } == true
    }
    fun openPlayer(id: Int, ordinal: Double) {
        // Без сети или если серия скачана — играем локальную копию: в сеть не ходим и трафик не тратим.
        if (offline.value || isDownloaded(id, ordinal)) { _episodeSheet.value = null; openOfflinePlayer(id, ordinal); return }
        playerJob?.cancel(); _playerLoading.value = true
        playerJob = viewModelScope.launch {
            try { _player.value = repo.playable(id, ordinal); _episodeSheet.value = null }
            catch (e: Exception) { repo.message(repo.errorMessage(e)) }
            finally { _playerLoading.value = false }
        }
    }
    fun continueRelease(id: Int) {
        repo.clearEpisodeUpdate(id)
        val history = repo.library.value.history.values.filter { it.releaseId == id }.maxByOrNull { it.updatedAt }
        val episodes = repo.episodes(id)
        val ordinal = history?.ordinal ?: episodes.firstOrNull()?.ordinal
        if (ordinal != null) openPlayer(id, ordinal)
        else viewModelScope.launch { runCatching { repo.ensureDetail(id, true) }.onSuccess { detail -> Rules.releasedEpisodes(detail).firstOrNull()?.let { openPlayer(id, it.ordinal) } }.onFailure { repo.message("Не удалось загрузить серии") } }
    }
    fun startDownloads(releaseId: Int, ordinals: List<Double>, quality: Int) {
        viewModelScope.launch {
            var failed = 0
            top.anilibris.app.download.Downloads.beginBatch()
            ordinals.forEach { ordinal ->
                runCatching { repo.playable(releaseId, ordinal) }
                    .onSuccess { request ->
                        val url = request.episode.url(quality)
                        if (url == null) failed++ else {
                            // Качество берём реально выбранное (url() может откатиться на другое).
                            val actual = listOf(720 to request.episode.hls720, 1080 to request.episode.hls1080, 480 to request.episode.hls480)
                                .firstOrNull { it.second == url }?.first ?: quality
                            top.anilibris.app.download.OfflineStore.record(getApplication(), releaseId, repo.release(releaseId), top.anilibris.app.download.OfflineEpisode(request.episode, actual, url))
                            top.anilibris.app.download.Downloads.enqueue(releaseId, ordinal, url)
                        }
                    }
                    .onFailure { failed++ }
            }
            top.anilibris.app.download.Downloads.endBatch()
            if (failed > 0) repo.message("Не удалось поставить в очередь серий: $failed")
        }
    }
    /** Открыть скачанную серию без сети: играем локальную копию из кэша загрузок. */
    /** Серии для списка и переключения в плеере: без сети — только скачанные. */
    fun playerEpisodes(releaseId: Int): List<Episode> =
        if (offline.value) top.anilibris.app.download.OfflineStore.load(getApplication(), releaseId)?.episodes.orEmpty()
            .filter { it.completed }.map { it.episode }.sortedBy { it.ordinal }
        else repo.episodes(releaseId)

    fun openOfflinePlayer(releaseId: Int, ordinal: Double) {
        val saved = top.anilibris.app.download.OfflineStore.load(getApplication(), releaseId)?.episodes?.firstOrNull { it.episode.ordinal == ordinal }
        if (saved == null || !isDownloaded(releaseId, ordinal)) { repo.message("Эта серия не скачана"); return }
        // Оставляем только скачанное качество, чтобы плеер взял именно его.
        val base = saved.episode.copy(hls480 = null, hls720 = null, hls1080 = null)
        val episode = when (saved.quality) { 1080 -> base.copy(hls1080 = saved.url); 480 -> base.copy(hls480 = saved.url); else -> base.copy(hls720 = saved.url) }
        val progress = repo.entry(releaseId, ordinal)
        val resume = if (progress != null && !Rules.watched(progress)) (progress.time * 1000).toLong() else 0L
        _player.value = PlayerRequest(releaseId, episode, resume)
    }
    fun removeDownload(releaseId: Int, ordinal: Double) = top.anilibris.app.download.Downloads.remove(releaseId, ordinal)
    /** Удаляет все скачанные серии тайтла с телефона. Онлайн-просмотр не меняется. */
    fun removeDownloadedTitle(releaseId: Int) { top.anilibris.app.download.Downloads.removeTitle(releaseId); repo.message("Сохранённое удалено") }
    fun closePlayer() { playerJob?.cancel(); _player.value = null; viewModelScope.launch { repo.flushProgress() } }
    fun stepEpisode(direction: Int) {
        val current = _player.value ?: return; val episodes = playerEpisodes(current.releaseId); val index = episodes.indexOfFirst { it.ordinal == current.episode.ordinal }; val next = episodes.getOrNull(index + direction) ?: return
        openPlayer(current.releaseId, next.ordinal)
    }
    fun notificationsEnabled(enabled: Boolean) {
        repo.store.updateSettings { it.copy(notifications = enabled) }
        if (enabled) {
            EpisodeNotifications.schedule(getApplication())
            EpisodeNotifications.checkNow(getApplication())
        } else EpisodeNotifications.cancel(getApplication())
    }
    fun checkEpisodesNow() { EpisodeNotifications.checkNow(getApplication()); repo.message("Проверяем новые серии…") }
    fun testNotification() {
        val ok = EpisodeNotifications.test(getApplication())
        repo.message(if (ok) "Тестовое уведомление отправлено" else "Уведомления запрещены. Откройте настройки Android.")
        if (!ok) EpisodeNotifications.openSystemSettings(getApplication())
    }
    fun openReleaseExtra(id: Int?) { if (id != null && id > 0) openDetail(id) }
    override fun onCleared() { viewModelScope.launch { repo.flushProgress() }; super.onCleared() }
}
