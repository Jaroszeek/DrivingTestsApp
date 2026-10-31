package pl.prawko.prestige.data.media

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.hilt.work.HiltWorker
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import pl.prawko.prestige.data.local.QuestionDao
import pl.prawko.prestige.domain.repository.SettingsRepository
import pl.prawko.prestige.domain.model.MediaType
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Pamięć podręczna mediów: filmy w SimpleCache (ExoPlayer), zdjęcia w cache dyskowym Coil. */
@Singleton
@OptIn(UnstableApi::class)
class MediaCache @Inject constructor(@ApplicationContext private val context: Context) {

    private val cache = SimpleCache(
        File(context.cacheDir, "media"),
        LeastRecentlyUsedCacheEvictor(MAX_VIDEO_CACHE_BYTES),
        StandaloneDatabaseProvider(context),
    )

    // DefaultDataSource obsługuje http(s) oraz pliki z assets (dane testowe w debug).
    private val dataSourceFactory = CacheDataSource.Factory()
        .setCache(cache)
        .setUpstreamDataSourceFactory(DefaultDataSource.Factory(context))
        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

    private val images get() = SingletonImageLoader.get(context)

    fun newPlayer(): ExoPlayer = ExoPlayer.Builder(context)
        .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
        .build()

    /** Pobiera medium do pamięci podręcznej. Zwraca false przy błędzie. */
    suspend fun prefetch(url: String, type: MediaType, keepInMemory: Boolean = true): Boolean = withContext(Dispatchers.IO) {
        try {
            if (type == MediaType.VIDEO) {
                CacheWriter(dataSourceFactory.createDataSource(), DataSpec(Uri.parse(url)), null, null).cache()
                true
            } else {
                if (!keepInMemory && images.diskCache?.openSnapshot(url)?.use { true } == true) return@withContext true
                val request = ImageRequest.Builder(context).data(url)
                    .memoryCachePolicy(if (keepInMemory) CachePolicy.ENABLED else CachePolicy.DISABLED)
                    .build()
                images.execute(request) is SuccessResult
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
    }

    fun sizeBytes(): Long = cache.cacheSpace + (images.diskCache?.size ?: 0)

    suspend fun clear() = withContext(Dispatchers.IO) {
        cache.keys.toList().forEach { cache.removeResource(it) }
        images.diskCache?.clear()
        images.memoryCache?.clear()
    }

    companion object {
        // Limit musi być większy niż cała paczka offline (ok. 1,8 GB), inaczej pobrane filmy
        // zaczęłyby się nawzajem wyrzucać. Bez trybu offline cache i tak rośnie tylko o obejrzane filmy.
        const val MAX_VIDEO_CACHE_BYTES = 3L * 1024 * 1024 * 1024
    }
}

/** „Pobierz wszystko do trybu offline”: przechodzi po mediach pytań z kategorii wybranej w ustawieniach. */
@HiltWorker
class OfflineWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val dao: QuestionDao,
    private val media: MediaCache,
    private val settings: SettingsRepository,
) : CoroutineWorker(context, params) {

    // ponytail: bez usługi pierwszoplanowej; po 10 min system przerywa pracę, a WorkManager ją wznawia
    // (pobrane pliki są pomijane). Dodaj setForeground, jeśli pobieranie ma iść bez przerw.
    override suspend fun doWork(): Result {
        val base = dao.meta()?.mediaBaseUrl ?: return Result.failure()
        val items = dao.allMedia(settings.settings.first().category)
        var failed = 0
        items.forEachIndexed { i, item ->
            setProgress(workDataOf(KEY_DONE to i, KEY_TOTAL to items.size))
            val type = if (item.mediaType == MediaType.VIDEO.name) MediaType.VIDEO else MediaType.IMAGE
            if (!media.prefetch(base + item.media, type, keepInMemory = false)) failed++
        }
        val out = workDataOf(KEY_DONE to items.size - failed, KEY_TOTAL to items.size)
        return if (failed == 0) Result.success(out) else Result.retry()
    }

    companion object {
        const val NAME = "offline-media"
        const val KEY_DONE = "done"
        const val KEY_TOTAL = "total"

        fun start(context: Context) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                NAME,
                ExistingWorkPolicy.KEEP,
                OneTimeWorkRequestBuilder<OfflineWorker>()
                    .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
                    .build(),
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(NAME)
        }
    }
}
