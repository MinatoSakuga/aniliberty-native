package top.anilibris.app

import kotlinx.coroutines.launch
import android.app.Application
import android.content.Context
import top.anilibris.app.data.AniLibrisApi
import top.anilibris.app.data.LocalStore
import top.anilibris.app.data.Network
import top.anilibris.app.data.Repository
import top.anilibris.app.download.Downloads
import top.anilibris.app.notifications.EpisodeNotifications

class AppContainer(context: Context) {
    val store = LocalStore(context.applicationContext)
    val api: AniLibrisApi = Network.create(context.cacheDir)
    val repository = Repository(context.applicationContext, api, store)
}
class AniLibrisApplication : Application() {
    val container by lazy { AppContainer(this) }
    override fun onCreate() {
        super.onCreate()
        EpisodeNotifications.ensureChannel(this)
        Downloads.init(this)
        registerReceiver(object : android.content.BroadcastReceiver() {
            override fun onReceive(context: android.content.Context?, intent: android.content.Intent?) {
                top.anilibris.app.player.PlaybackHolder.pauseOnScreenOff()
            }
        }, android.content.IntentFilter(android.content.Intent.ACTION_SCREEN_OFF))
        // Виджет «Продолжить просмотр» обновляется при каждом изменении истории, каталога или настроек.
        kotlinx.coroutines.MainScope().launch {
            kotlinx.coroutines.flow.combine(container.repository.library, container.repository.releases, container.repository.home, container.repository.settings) { _, _, _, _ -> Unit }
                .collect { top.anilibris.app.widget.ScheduleWidget.refresh(this@AniLibrisApplication) }
        }
    }
}
