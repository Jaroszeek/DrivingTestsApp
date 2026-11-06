package pl.prawko.prestige.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "questions")
data class QuestionEntity(
    @PrimaryKey val id: Int,
    val type: String,
    val text: String,
    val answerA: String?,
    val answerB: String?,
    val answerC: String?,
    val correct: String,
    val points: Int,
    val media: String?,
    val mediaType: String?,
    val explanation: String? = null,
)

/** Wersja 2 dodała kolumnę z wyjaśnieniem; wyniki egzaminów zostają nietknięte. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) = db.execSQL("ALTER TABLE questions ADD COLUMN explanation TEXT")
}

/**
 * Wersja 4 nic nie zmienia w tabelach. Telefony, które pobrały dane v2 jeszcze bez kolumny
 * wyjaśnień, mają je puste, a ta sama wersja danych nie jest pobierana drugi raz. Obniżamy
 * zapisaną wersję danych, żeby najbliższa synchronizacja pobrała pytania jeszcze raz.
 * Pytania zostają na miejscu, więc bez sieci aplikacja działa dalej.
 */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) = db.execSQL("UPDATE meta SET dataVersion = 1 WHERE dataVersion > 1")
}

/** Czy ostatnia odpowiedź na pytanie była dobra (licznik zaliczonych w statystykach). */
@Entity(tableName = "question_progress")
data class QuestionProgressEntity(@PrimaryKey val questionId: Int, val correct: Boolean)

/** Wersja 3 dodała postęp pytań; reszta danych zostaje nietknięta. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) = db.execSQL(
        "CREATE TABLE IF NOT EXISTS question_progress (questionId INTEGER NOT NULL, correct INTEGER NOT NULL, PRIMARY KEY(questionId))",
    )
}

/** Kategorie w osobnej tabeli z indeksem, żeby filtrowanie było szybkie. */
@Entity(
    tableName = "question_categories",
    primaryKeys = ["questionId", "category"],
    indices = [Index("category")],
)
data class QuestionCategoryEntity(val questionId: Int, val category: String)

data class QuestionWithCategories(
    @Embedded val question: QuestionEntity,
    @Relation(parentColumn = "id", entityColumn = "questionId")
    val categories: List<QuestionCategoryEntity>,
)

/** Jeden wiersz (id = 0) z informacjami o lokalnej bazie. */
@Entity(tableName = "meta")
data class MetaEntity(
    @PrimaryKey val id: Int = 0,
    val dataVersion: Int,
    val minAppVersion: Int,
    val mediaBaseUrl: String,
    val offlinePackSizeMb: Int,
    val examConfigJson: String?,
    val lastSyncAt: Long,
)

@Entity(tableName = "exam_results")
data class ExamResultEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val variant: String,
    val category: String,
    val points: Int,
    val maxPoints: Int,
    val passed: Boolean,
    val durationSeconds: Int,
    val wrongCount: Int,
    val finishedAt: Long,
)

@Entity(
    tableName = "exam_answers",
    foreignKeys = [ForeignKey(ExamResultEntity::class, ["id"], ["resultId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("resultId")],
)
data class ExamAnswerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val resultId: Long,
    val position: Int,
    val questionId: Int,
    val given: String?,
)

@Dao
interface QuestionDao {
    @Transaction
    @Query("SELECT q.* FROM questions q JOIN question_categories c ON c.questionId = q.id WHERE c.category = :category")
    suspend fun byCategory(category: String): List<QuestionWithCategories>

    @Query("SELECT q.id FROM questions q JOIN question_categories c ON c.questionId = q.id WHERE c.category = :category AND q.type = :type")
    suspend fun ids(category: String, type: String): List<Int>

    @Query("SELECT COUNT(*) FROM questions q JOIN question_categories c ON c.questionId = q.id WHERE c.category = :category AND q.type = :type")
    fun count(category: String, type: String): Flow<Int>

    @Transaction
    @Query("SELECT * FROM questions WHERE id IN (:ids)")
    suspend fun byIds(ids: List<Int>): List<QuestionWithCategories>

    @Query("SELECT DISTINCT category FROM question_categories ORDER BY category")
    fun categories(): Flow<List<String>>

    @Query(
        "SELECT DISTINCT q.media, q.mediaType FROM questions q JOIN question_categories c ON c.questionId = q.id " +
            "WHERE c.category = :category AND q.media IS NOT NULL",
    )
    suspend fun allMedia(category: String): List<MediaRow>

    @Query("SELECT * FROM meta WHERE id = 0")
    fun metaFlow(): Flow<MetaEntity?>

    @Query("SELECT * FROM meta WHERE id = 0")
    suspend fun meta(): MetaEntity?

    @Upsert
    suspend fun upsertMeta(meta: MetaEntity)

    @Query("DELETE FROM questions")
    suspend fun deleteQuestions()

    @Query("DELETE FROM question_categories")
    suspend fun deleteCategories()

    @Insert
    suspend fun insertQuestions(questions: List<QuestionEntity>)

    @Insert
    suspend fun insertCategories(categories: List<QuestionCategoryEntity>)

    /** Podmiana całej bazy w jednej transakcji: albo wszystko, albo nic. */
    @Transaction
    suspend fun replaceAll(questions: List<QuestionEntity>, categories: List<QuestionCategoryEntity>, meta: MetaEntity) {
        deleteCategories()
        deleteQuestions()
        insertQuestions(questions)
        insertCategories(categories)
        upsertMeta(meta)
    }
}

data class MediaRow(val media: String, val mediaType: String?)

@Dao
interface ResultDao {
    @Insert
    suspend fun insertResult(result: ExamResultEntity): Long

    @Insert
    suspend fun insertAnswers(answers: List<ExamAnswerEntity>)

    @Transaction
    suspend fun insert(result: ExamResultEntity, answers: List<ExamAnswerEntity>): Long {
        val id = insertResult(result)
        insertAnswers(answers.map { it.copy(resultId = id) })
        return id
    }

    @Query("SELECT * FROM exam_results ORDER BY finishedAt DESC")
    fun results(): Flow<List<ExamResultEntity>>

    @Query("SELECT * FROM exam_results WHERE id = :id")
    suspend fun result(id: Long): ExamResultEntity?

    @Query("SELECT * FROM exam_answers WHERE resultId = :id ORDER BY position")
    suspend fun answers(id: Long): List<ExamAnswerEntity>

    @Query("DELETE FROM exam_results")
    suspend fun deleteAll()

    @Upsert
    suspend fun upsertProgress(rows: List<QuestionProgressEntity>)

    // Złączenie z kategoriami: pytania usunięte z nowej wersji danych przestają się liczyć.
    @Query(
        "SELECT COUNT(*) FROM question_progress p JOIN question_categories c ON c.questionId = p.questionId " +
            "WHERE c.category = :category AND p.correct = 1",
    )
    fun passedCount(category: String): Flow<Int>

    @Query("DELETE FROM question_progress")
    suspend fun deleteProgress()
}

@Database(
    entities = [
        QuestionEntity::class, QuestionCategoryEntity::class, MetaEntity::class,
        ExamResultEntity::class, ExamAnswerEntity::class, QuestionProgressEntity::class,
    ],
    version = 4,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun questionDao(): QuestionDao
    abstract fun resultDao(): ResultDao
}
