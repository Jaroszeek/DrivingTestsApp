package pl.prawko.prestige

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import dagger.hilt.android.HiltAndroidApp
import okio.Path.Companion.toOkioPath
import pl.prawko.prestige.data.sync.SyncWorker
import javax.inject.Inject

@HiltAndroidApp
class PrestigeApp : Application(), Configuration.Provider, SingletonImageLoader.Factory {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        SyncWorker.schedule(this)
    }

    override fun newImageLoader(context: PlatformContext) = ImageLoader.Builder(context)
        // Pobieranie z sieci dodane jawnie. Samo wykrywanie modułu (ServiceLoader) nie przeżywa R8
        // w wersji release i zdjęcia z GitHuba się nie wczytywały.
        .components { add(OkHttpNetworkFetcherFactory()) }
        .diskCache {
            DiskCache.Builder()
                .directory(context.cacheDir.resolve("images").toOkioPath())
                .maxSizeBytes(512L * 1024 * 1024)
                .build()
        }
        .crossfade(true)
        .build()
}
