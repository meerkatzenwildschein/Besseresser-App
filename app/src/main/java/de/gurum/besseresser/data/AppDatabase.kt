package de.gurum.besseresser.data
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.encodeToString
import de.gurum.besseresser.model.AppJson
import de.gurum.besseresser.model.DayFazit
import de.gurum.besseresser.model.GoalResult
import de.gurum.besseresser.model.HistoryEntry
import de.gurum.besseresser.model.TrafficLight

// ----------------------------------------------------------------- Room Entities

private fun sanitizeTipp(raw: String?): String? =
    raw?.trim()?.takeIf {
        it.isNotBlank() && !it.equals("null", ignoreCase = true) && !it.equals("none", ignoreCase = true)
    }

private fun sanitizeGoalResults(list: List<GoalResult>): List<GoalResult> =
    list.map { gr ->
        val clean = sanitizeTipp(gr.tipp)
        if (clean != gr.tipp) gr.copy(tipp = clean) else gr
    }

@Entity(
    tableName = "history_entries",
    indices = [
        Index(value = ["dateMillis"]),
        Index(value = ["sortOrder"])
    ]
)
data class HistoryEntryEntity(
    @PrimaryKey
    val id: Long,
    val dateMillis: Long,
    val photoFile: String,
    val goalResults: List<GoalResult>,
    val summary: String,
    val note: String,
    @ColumnInfo(name = "erkannt")
    val recognizedMeal: String,
    val backdated: Boolean,
    val sortOrder: Long = dateMillis
) {
    fun toDomain(): HistoryEntry = HistoryEntry(
        id = id,
        dateMillis = dateMillis,
        photoFile = photoFile,
        goalResults = sanitizeGoalResults(goalResults),
        summary = summary,
        note = note,
        recognizedMeal = recognizedMeal,
        backdated = backdated,
        sortOrder = if (sortOrder != 0L) sortOrder else dateMillis
    )
}

fun HistoryEntry.toEntity(): HistoryEntryEntity = HistoryEntryEntity(
    id = id,
    dateMillis = dateMillis,
    photoFile = photoFile,
    goalResults = goalResults,
    summary = summary,
    note = note,
    recognizedMeal = recognizedMeal,
    backdated = backdated,
    sortOrder = effectiveSortOrder
)

@Entity(
    tableName = "day_fazits",
    indices = [
        Index(value = ["createdAt"])
    ]
)
data class DayFazitEntity(
    @PrimaryKey
    val dayKey: String,
    @ColumnInfo(name = "ampel")
    val rating: TrafficLight,
    val text: String,
    val entryIds: List<Long>,
    val createdAt: Long,
    val fingerprint: String,
    val tipp: String? = null
) {
    fun toDomain(): DayFazit = DayFazit(
        dayKey = dayKey,
        rating = rating,
        text = text,
        entryIds = entryIds,
        createdAt = createdAt,
        fingerprint = fingerprint,
        tipp = sanitizeTipp(tipp)
    )
}

fun DayFazit.toEntity(): DayFazitEntity = DayFazitEntity(
    dayKey = dayKey,
    rating = rating,
    text = text,
    entryIds = entryIds,
    createdAt = createdAt,
    fingerprint = fingerprint,
    tipp = sanitizeTipp(tipp)
)

@Entity(
    tableName = "week_fazits",
    indices = [
        Index(value = ["createdAt"])
    ]
)
data class WeekFazitEntity(
    @PrimaryKey
    val weekKey: String,
    @ColumnInfo(name = "ampel")
    val rating: TrafficLight,
    val text: String,
    val entryIds: List<Long>,
    val createdAt: Long,
    val fingerprint: String,
    val tipp: String? = null
) {
    fun toDomain(): DayFazit = DayFazit(
        dayKey = weekKey,
        rating = rating,
        text = text,
        entryIds = entryIds,
        createdAt = createdAt,
        fingerprint = fingerprint,
        tipp = sanitizeTipp(tipp)
    )
}

fun DayFazit.toWeekEntity(): WeekFazitEntity = WeekFazitEntity(
    weekKey = dayKey,
    rating = rating,
    text = text,
    entryIds = entryIds,
    createdAt = createdAt,
    fingerprint = fingerprint,
    tipp = sanitizeTipp(tipp)
)

// ----------------------------------------------------------------- Type Converter

class RoomConverters {
    @TypeConverter
    fun fromGoalResultList(value: List<GoalResult>): String =
        AppJson.encodeToString(value)

    @TypeConverter
    fun toGoalResultList(value: String): List<GoalResult> =
        runCatching { sanitizeGoalResults(AppJson.decodeFromString<List<GoalResult>>(value)) }.getOrDefault(emptyList())

    @TypeConverter
    fun fromLongList(value: List<Long>): String =
        AppJson.encodeToString(value)

    @TypeConverter
    fun toLongList(value: String): List<Long> =
        runCatching { AppJson.decodeFromString<List<Long>>(value) }.getOrDefault(emptyList())

    @TypeConverter
    fun fromTrafficLight(value: TrafficLight): String =
        value.rawValue

    @TypeConverter
    fun toTrafficLight(value: String): TrafficLight =
        TrafficLight.fromString(value)
}

// ----------------------------------------------------------------- DAOs

@Dao
interface HistoryDao {
    @Query("SELECT * FROM history_entries ORDER BY CASE WHEN sortOrder != 0 THEN sortOrder ELSE dateMillis END DESC, dateMillis DESC")
    fun getAllFlow(): Flow<List<HistoryEntryEntity>>

    @Query("SELECT * FROM history_entries ORDER BY CASE WHEN sortOrder != 0 THEN sortOrder ELSE dateMillis END DESC, dateMillis DESC")
    suspend fun getAll(): List<HistoryEntryEntity>

    @Query("SELECT * FROM history_entries WHERE id = :id")
    fun getByIdFlow(id: Long): Flow<HistoryEntryEntity?>

    @Query("SELECT * FROM history_entries WHERE id = :id")
    suspend fun getById(id: Long): HistoryEntryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: HistoryEntryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<HistoryEntryEntity>)

    @Query("DELETE FROM history_entries WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM history_entries")
    suspend fun deleteAll()

    @Query("UPDATE history_entries SET erkannt = :recognizedMeal WHERE id = :id")
    suspend fun updateRecognizedMeal(id: Long, recognizedMeal: String)

    @Query("UPDATE history_entries SET photoFile = '' WHERE id = :id")
    suspend fun clearPhoto(id: Long)

    @Query("UPDATE history_entries SET goalResults = :goalResults, summary = :summary WHERE id = :id")
    suspend fun updateEvaluation(id: Long, goalResults: List<GoalResult>, summary: String)
}

@Dao
interface DayFazitDao {
    @Query("SELECT * FROM day_fazits")
    fun getAllFlow(): Flow<List<DayFazitEntity>>

    @Query("SELECT * FROM day_fazits")
    suspend fun getAll(): List<DayFazitEntity>

    @Query("SELECT * FROM day_fazits WHERE dayKey = :dayKey")
    suspend fun getByKey(dayKey: String): DayFazitEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: DayFazitEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<DayFazitEntity>)

    @Query("DELETE FROM day_fazits WHERE dayKey = :dayKey")
    suspend fun delete(dayKey: String)

    @Query("DELETE FROM day_fazits")
    suspend fun deleteAll()
}

@Dao
interface WeekFazitDao {
    @Query("SELECT * FROM week_fazits")
    fun getAllFlow(): Flow<List<WeekFazitEntity>>

    @Query("SELECT * FROM week_fazits")
    suspend fun getAll(): List<WeekFazitEntity>

    @Query("SELECT * FROM week_fazits WHERE weekKey = :weekKey")
    suspend fun getByKey(weekKey: String): WeekFazitEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: WeekFazitEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<WeekFazitEntity>)

    @Query("DELETE FROM week_fazits WHERE weekKey = :weekKey")
    suspend fun delete(weekKey: String)

    @Query("DELETE FROM week_fazits")
    suspend fun deleteAll()
}

// ----------------------------------------------------------------- Database

@Database(
    entities = [HistoryEntryEntity::class, DayFazitEntity::class, WeekFazitEntity::class],
    version = 4,
    exportSchema = true
)
@TypeConverters(RoomConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun historyDao(): HistoryDao
    abstract fun dayFazitDao(): DayFazitDao
    abstract fun weekFazitDao(): WeekFazitDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE history_entries ADD COLUMN sortOrder INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE history_entries SET sortOrder = dateMillis WHERE sortOrder = 0")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS index_history_entries_dateMillis ON history_entries(dateMillis)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_history_entries_sortOrder ON history_entries(sortOrder)")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE day_fazits ADD COLUMN tipp TEXT")
                db.execSQL("ALTER TABLE week_fazits ADD COLUMN tipp TEXT")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "besseresser.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
