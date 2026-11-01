package pl.prawko.prestige.data.remote

import kotlinx.serialization.Serializable
import okhttp3.ResponseBody
import pl.prawko.prestige.domain.model.ExamConfig
import pl.prawko.prestige.domain.model.ExamVariant
import pl.prawko.prestige.domain.model.VariantConfig
import retrofit2.http.GET
import retrofit2.http.Url

/** Pobieranie danych. Adresy zawsze pełne: manifest z BuildConfig, reszta z manifestu. */
interface DataApi {
    @GET
    suspend fun manifest(@Url url: String): ManifestDto

    @GET
    suspend fun raw(@Url url: String): ResponseBody
}

@Serializable
data class ManifestDto(
    val dataVersion: Int,
    val minAppVersion: Int = 0,
    val questionsUrl: String,
    val questionsSha256: String,
    val mediaBaseUrl: String,
    val offlinePackSizeMb: Int = 0,
    val examConfig: ExamConfigDto? = null,
)

/** Pola opcjonalne: brakujące wartości biorą się z ExamConfig.DEFAULT. */
@Serializable
data class ExamConfigDto(
    val totalTimeSeconds: Int? = null,
    val basicReadSeconds: Int? = null,
    val basicAnswerSeconds: Int? = null,
    val specialistSeconds: Int? = null,
    val variants: Map<String, VariantDto>? = null,
)

@Serializable
data class VariantDto(
    val basic: Map<String, Int> = emptyMap(),
    val specialist: Map<String, Int> = emptyMap(),
    val passPoints: Int,
)

@Serializable
data class QuestionDto(
    val id: Int,
    val type: String,
    val text: String,
    val answers: Map<String, String>? = null,
    val correct: String,
    val points: Int,
    val categories: List<String>,
    val media: String? = null,
    val mediaType: String? = null,
    val explanation: String? = null,
)

fun ExamConfigDto?.toDomain(): ExamConfig {
    val d = ExamConfig.DEFAULT
    if (this == null) return d
    fun weights(m: Map<String, Int>) = m.mapNotNull { (k, v) -> k.toIntOrNull()?.let { it to v } }.toMap()
    val parsed = variants.orEmpty().mapNotNull { (key, v) ->
        val variant = ExamVariant.entries.firstOrNull { it.name == key } ?: return@mapNotNull null
        variant to VariantConfig(weights(v.basic), weights(v.specialist), v.passPoints)
    }.toMap()
    return ExamConfig(
        totalTimeSeconds = totalTimeSeconds ?: d.totalTimeSeconds,
        basicReadSeconds = basicReadSeconds ?: d.basicReadSeconds,
        basicAnswerSeconds = basicAnswerSeconds ?: d.basicAnswerSeconds,
        specialistSeconds = specialistSeconds ?: d.specialistSeconds,
        variants = d.variants + parsed,
    )
}
