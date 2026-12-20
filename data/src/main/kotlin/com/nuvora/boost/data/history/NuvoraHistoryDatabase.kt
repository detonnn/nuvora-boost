package com.nuvora.boost.data.history

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.nuvora.boost.core.util.DispatcherProvider
import com.nuvora.boost.domain.model.HistoryEventType
import com.nuvora.boost.domain.model.HistoryRecord
import com.nuvora.boost.domain.repository.HistoryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

@Entity(tableName = "diagnostic_history")
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestampMillis: Long,
    val eventType: String,
    val healthScore: Int,
    val availableRamBytes: Long,
    val availableStorageBytes: Long,
    val storageDeltaBytes: Long,
    val batteryTempCelsius: Float,
    val summary: String,
    val recommendationsPipeSeparated: String
)

@Dao
interface HistoryDao {
    @Query("SELECT * FROM diagnostic_history ORDER BY timestampMillis DESC LIMIT 200")
    fun observeRecentHistory(): Flow<List<HistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: HistoryEntity): Long

    @Query("DELETE FROM diagnostic_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM diagnostic_history")
    suspend fun deleteAll()

    @Query("DELETE FROM diagnostic_history WHERE id NOT IN (SELECT id FROM diagnostic_history ORDER BY timestampMillis DESC LIMIT 200)")
    suspend fun pruneOldRecords()
}

@Database(
    entities = [HistoryEntity::class],
    version = 1,
    exportSchema = false
)
abstract class NuvoraHistoryDatabase : RoomDatabase() {
    abstract fun historyDao(): HistoryDao

    companion object {
        @Volatile
        private var INSTANCE: NuvoraHistoryDatabase? = null

        fun getInstance(context: Context): NuvoraHistoryDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NuvoraHistoryDatabase::class.java,
                    "nuvora_history.db"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

class RoomHistoryRepository(
    private val dao: HistoryDao,
    private val dispatchers: DispatcherProvider
) : HistoryRepository {

    companion object {
        fun create(context: Context, dispatchers: DispatcherProvider): RoomHistoryRepository {
            val db = NuvoraHistoryDatabase.getInstance(context)
            return RoomHistoryRepository(db.historyDao(), dispatchers)
        }
    }

    override fun observeHistory(): Flow<List<HistoryRecord>> {
        return dao.observeRecentHistory().map { list ->
            list.map { entity -> entity.toDomain() }
        }
    }

    override suspend fun addRecord(record: HistoryRecord) = withContext(dispatchers.io) {
        dao.insert(record.toEntity())
        // Keep DB bounded to 200 records to prevent storage/SQLite bloat over months of use
        dao.pruneOldRecords()
    }

    override suspend fun deleteRecord(id: Long) = withContext(dispatchers.io) {
        dao.deleteById(id)
    }

    override suspend fun clearAllHistory() = withContext(dispatchers.io) {
        dao.deleteAll()
    }

    private fun HistoryEntity.toDomain(): HistoryRecord {
        val type = HistoryEventType.entries.firstOrNull { it.name == eventType }
            ?: HistoryEventType.DEVICE_SCAN
        val recs = if (recommendationsPipeSeparated.isBlank()) {
            emptyList()
        } else {
            recommendationsPipeSeparated.split("||").filter { it.isNotBlank() }
        }
        return HistoryRecord(
            id = id,
            timestampMillis = timestampMillis,
            eventType = type,
            healthScore = healthScore,
            availableRamBytes = availableRamBytes,
            availableStorageBytes = availableStorageBytes,
            storageDeltaBytes = storageDeltaBytes,
            batteryTempCelsius = batteryTempCelsius,
            summary = summary,
            recommendationsSnapshot = recs
        )
    }

    private fun HistoryRecord.toEntity(): HistoryEntity {
        return HistoryEntity(
            id = id,
            timestampMillis = timestampMillis,
            eventType = eventType.name,
            healthScore = healthScore,
            availableRamBytes = availableRamBytes,
            availableStorageBytes = availableStorageBytes,
            storageDeltaBytes = storageDeltaBytes,
            batteryTempCelsius = batteryTempCelsius,
            summary = summary,
            recommendationsPipeSeparated = recommendationsSnapshot.joinToString("||")
        )
    }
}
