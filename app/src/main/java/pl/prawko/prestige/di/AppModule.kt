package pl.prawko.prestige.di

import android.content.Context
import android.util.Log
import androidx.room.Room
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import okhttp3.Cache
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import pl.prawko.prestige.BuildConfig
import pl.prawko.prestige.data.local.AppDatabase
import pl.prawko.prestige.data.local.MIGRATION_1_2
import pl.prawko.prestige.data.local.MIGRATION_2_3
import pl.prawko.prestige.data.local.MIGRATION_3_4
import pl.prawko.prestige.data.local.QuestionDao
import pl.prawko.prestige.data.local.ResultDao
import pl.prawko.prestige.data.prefs.SettingsRepositoryImpl
import pl.prawko.prestige.data.remote.DataApi
import pl.prawko.prestige.data.repository.QuestionRepositoryImpl
import pl.prawko.prestige.data.repository.StatsRepositoryImpl
import pl.prawko.prestige.data.sync.SampleData
import pl.prawko.prestige.data.sync.SampleDataSource
import pl.prawko.prestige.data.sync.SyncRepository
import pl.prawko.prestige.domain.engine.ExamGenerator
import pl.prawko.prestige.domain.repository.QuestionRepository
import pl.prawko.prestige.domain.repository.SettingsRepository
import pl.prawko.prestige.domain.repository.StatsRepository
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun json() = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    @Provides
    @Singleton
    fun okHttp(@ApplicationContext context: Context): OkHttpClient = OkHttpClient.Builder()
        .cache(Cache(File(context.cacheDir, "http"), 10L * 1024 * 1024))
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    @Provides
    @Singleton
    fun api(client: OkHttpClient, json: Json): DataApi = Retrofit.Builder()
        // Retrofit wymaga adresu bazowego; wszystkie zapytania i tak używają pełnych adresów.
        .baseUrl(BuildConfig.MANIFEST_URL.substringBeforeLast('/') + "/")
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(DataApi::class.java)

    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "prestige.db").addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4).build()

    @Provides
    fun questionDao(db: AppDatabase): QuestionDao = db.questionDao()

    @Provides
    fun resultDao(db: AppDatabase): ResultDao = db.resultDao()

    @Provides
    @Singleton
    fun sync(
        api: DataApi,
        dao: QuestionDao,
        json: Json,
        settings: SettingsRepository,
        @ApplicationContext context: Context,
    ): SyncRepository {
        // Dane testowe z src/debug/assets/sample tylko w debug i tylko po włączeniu przełącznika.
        val sample = SampleDataSource {
            if (!BuildConfig.DEBUG || !settings.settings.first().debugLocalData) return@SampleDataSource null
            runCatching {
                SampleData(
                    manifest = context.assets.open("sample/manifest.json").use { it.readBytes() },
                    questions = context.assets.open("sample/questions.json").use { it.readBytes() },
                    mediaBaseUrl = SyncRepository.ASSET_PREFIX + "sample/media/",
                )
            }.getOrNull()
        }
        return SyncRepository(api, dao, json, sample, BuildConfig.MANIFEST_URL)
    }

    @Provides
    fun examGenerator() = ExamGenerator(warn = { Log.w("ExamGenerator", it) })
}

@Module
@InstallIn(SingletonComponent::class)
abstract class BindingsModule {
    @Binds
    abstract fun questions(impl: QuestionRepositoryImpl): QuestionRepository

    @Binds
    abstract fun stats(impl: StatsRepositoryImpl): StatsRepository

    @Binds
    abstract fun settings(impl: SettingsRepositoryImpl): SettingsRepository
}
