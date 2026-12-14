package com.nikhil.belhar.call

import android.content.Context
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
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "call_logs",
    indices = [Index(value = ["teacherMobile", "callTime", "callType"], unique = true)]
)
data class CallLog(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val teacherName: String,
    val teacherMobile: String, // Normalized 10-digit number
    val callTime: Long,
    val schoolName: String,
    val udise: String,
    val headOfSchool: Boolean,
    val callType: String,
    val teacherClass: String = "",
    val teacherId: String = "", // Added to support deletion
    val duration: Int = 0 // Duration in seconds
)

@Dao
interface CallLogDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(callLog: CallLog): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(callLogs: List<CallLog>): List<Long>

    @Query("SELECT * FROM call_logs ORDER BY callTime DESC")
    fun getAll(): Flow<List<CallLog>>

    @Query("DELETE FROM call_logs")
    suspend fun deleteAll(): Int

    @Query("SELECT MAX(callTime) FROM call_logs")
    suspend fun getLatestCallTimestamp(): Long?

    @Query("SELECT COUNT(*) FROM call_logs WHERE (teacherMobile = :mobile OR teacherMobile = :normalized) AND callType = 'MISSED' AND callTime >= :since")
    suspend fun getMissedCallCount(mobile: String, normalized: String, since: Long): Int

    @Query("SELECT * FROM call_logs WHERE (teacherMobile = :mobile OR teacherMobile = :normalized) AND callType = 'MISSED' AND callTime >= :since ORDER BY callTime ASC")
    suspend fun getMissedCalls(mobile: String, normalized: String, since: Long): List<CallLog>

    @Query("SELECT * FROM call_logs WHERE teacherMobile = :mobile AND callType = :type AND callTime BETWEEN :start AND :end LIMIT 1")
    suspend fun findSimilar(mobile: String, type: String, start: Long, end: Long): CallLog?

    @Query("DELETE FROM call_logs WHERE callTime < :timestamp")
    suspend fun deleteOlderThan(timestamp: Long): Int
}

@Database(entities = [CallLog::class], version = 5, exportSchema = false)
abstract class CallDatabase : RoomDatabase() {
    abstract fun callLogDao(): CallLogDao

    companion object {
        @Volatile
        private var INSTANCE: CallDatabase? = null

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE call_logs ADD COLUMN teacherId TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Change udise from INTEGER to TEXT
                db.execSQL("CREATE TABLE call_logs_new (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, teacherName TEXT NOT NULL, teacherMobile TEXT NOT NULL, callTime INTEGER NOT NULL, schoolName TEXT NOT NULL, udise TEXT NOT NULL, headOfSchool INTEGER NOT NULL, callType TEXT NOT NULL, teacherClass TEXT NOT NULL, teacherId TEXT NOT NULL)")
                db.execSQL("INSERT INTO call_logs_new (id, teacherName, teacherMobile, callTime, schoolName, udise, headOfSchool, callType, teacherClass, teacherId) SELECT id, teacherName, teacherMobile, callTime, schoolName, CAST(udise AS TEXT), headOfSchool, callType, teacherClass, teacherId FROM call_logs")
                db.execSQL("DROP TABLE call_logs")
                db.execSQL("ALTER TABLE call_logs_new RENAME TO call_logs")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_call_logs_teacherMobile_callTime_callType` ON `call_logs` (`teacherMobile`, `callTime`, `callType`)")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE call_logs ADD COLUMN duration INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun getDatabase(context: Context): CallDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    CallDatabase::class.java,
                    "call_database"
                )
                .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                .fallbackToDestructiveMigration(true)
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
