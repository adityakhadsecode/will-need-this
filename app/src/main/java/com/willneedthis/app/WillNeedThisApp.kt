package com.willneedthis.app

import android.app.Application
import android.util.Log
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import com.willneedthis.app.core.ai.AiGateway
import com.willneedthis.app.core.notifications.Notifications
import com.willneedthis.app.core.settings.SettingsRepository
import com.willneedthis.app.di.ApplicationScope
import com.willneedthis.app.work.WorkScheduler
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.inject.Inject

@HiltAndroidApp
class WillNeedThisApp : Application(), Configuration.Provider, SingletonImageLoader.Factory {

    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var okHttp: OkHttpClient
    @Inject lateinit var scheduler: WorkScheduler
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var ai: AiGateway
    @Inject @ApplicationScope lateinit var appScope: CoroutineScope

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .setMinimumLoggingLevel(if (BuildConfig.DEBUG) Log.INFO else Log.ERROR)
            .build()

    override fun onCreate() {
        super.onCreate()
        Notifications.createChannels(this)

        // Catch up after updates, crashes or offline periods.
        scheduler.sweep()

        appScope.launch {
            // A new chat or embedding provider means filing and indexing may now be possible.
            ai.chatTargetFlow.map { it?.provider to it?.model }.distinctUntilChanged().drop(1)
                .collect { scheduler.sweep(replace = true) }
        }
        appScope.launch {
            ai.embeddingTargetFlow.map { it?.modelKey }.distinctUntilChanged().drop(1)
                .collect { scheduler.sweep(replace = true) }
        }
        appScope.launch {
            settings.settings
                .map { Triple(it.autoBackup, it.driveEmail != null, it.backupWifiOnly) }
                .distinctUntilChanged()
                .collect { (auto, connected, wifiOnly) -> scheduler.configureAutoBackup(auto && connected, wifiOnly) }
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { okHttp })) }
            .crossfade(true)
            .build()
}
