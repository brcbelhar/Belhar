package com.nikhil.belhar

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
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "teachers",
    primaryKeys = ["id", "udise"],
    indices = [Index("mobile"), Index("udise"), Index("name")]
)
data class Teacher(
    val id: String,
    val name: String,
    val mobile: Long,
    val schoolName: String,
    val udise: String,
    val teacherClass: String,
    val headOfSchool: Boolean,
    val isFullHead: Boolean = false,
    val isPinned: Boolean = false
) {
    override fun toString(): String {
        return """
            Teacher Details:
            Name: $name
            Mobile: $mobile
            School: $schoolName
            UDISE: $udise
            Class: $teacherClass
            Head of School: ${if (headOfSchool) "YES" else "NO"}
        """.trimIndent()
    }
}

@Entity(
    tableName = "schools",
    indices = [Index("udise"), Index("schoolName"), Index("clusterCode")]
)
data class School(
    @PrimaryKey val udise: String,
    val schoolName: String,
    val schoolType: String,
    val clusterCode: String = "",
    val clusterName: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0
)

@Entity(
    tableName = "clusters",
    indices = [Index("clusterCode"), Index("clusterName"), Index("taggedUdise")]
)
data class Cluster(
    @PrimaryKey val clusterCode: String,
    val clusterName: String,
    val clusterType: String = "",
    val taggedUdise: String = ""
)

@Dao
interface TeacherDao {
    @Query("SELECT * FROM teachers ORDER BY isPinned DESC, name ASC")
    fun getAll(): Flow<List<Teacher>>

    @Query("SELECT * FROM teachers WHERE id = :id AND udise = :udise")
    suspend fun getById(id: String, udise: String): Teacher?

    @Query("SELECT * FROM teachers WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): Teacher?

    @Query("SELECT * FROM teachers WHERE mobile = :mobile LIMIT 1")
    suspend fun getByMobile(mobile: Long): Teacher?

    @Query("SELECT * FROM teachers WHERE udise = :udise")
    suspend fun getByUdise(udise: String): List<Teacher>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(teachers: List<Teacher>): List<Long>

    @Update
    suspend fun update(teacher: Teacher): Int

    @Query("DELETE FROM teachers")
    suspend fun deleteAll(): Int

    @Query("DELETE FROM teachers WHERE id = :id AND udise = :udise")
    suspend fun deleteById(id: String, udise: String): Int

    @Query("DELETE FROM teachers WHERE id = :id")
    suspend fun deleteById(id: String): Int
}

@Dao
interface SchoolDao {
    @Query("SELECT * FROM schools ORDER BY schoolName ASC")
    fun getAll(): Flow<List<School>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(schools: List<School>): List<Long>

    @Query("DELETE FROM schools")
    suspend fun deleteAll(): Int
}

@Dao
interface ClusterDao {
    @Query("SELECT * FROM clusters ORDER BY clusterName ASC")
    fun getAll(): Flow<List<Cluster>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(clusters: List<Cluster>): List<Long>

    @Query("DELETE FROM clusters")
    suspend fun deleteAll(): Int
}

@Database(entities = [Teacher::class, School::class, Cluster::class], version = 27, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun teacherDao(): TeacherDao
    abstract fun schoolDao(): SchoolDao
    abstract fun clusterDao(): ClusterDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Migrate teachers table udise from INTEGER to TEXT
                db.execSQL("CREATE TABLE teachers_new (id TEXT PRIMARY KEY NOT NULL, name TEXT NOT NULL, mobile INTEGER NOT NULL, schoolName TEXT NOT NULL, udise TEXT NOT NULL, teacherClass TEXT NOT NULL, headOfSchool INTEGER NOT NULL, isPinned INTEGER NOT NULL DEFAULT 0, frequency INTEGER NOT NULL DEFAULT 0)")
                db.execSQL("INSERT INTO teachers_new (id, name, mobile, schoolName, udise, teacherClass, headOfSchool, isPinned, frequency) SELECT id, name, mobile, schoolName, CAST(udise AS TEXT), headOfSchool, isPinned, frequency FROM teachers")
                db.execSQL("DROP TABLE teachers")
                db.execSQL("ALTER TABLE teachers_new RENAME TO teachers")
            }
        }

        private val MIGRATION_17_18 = object : Migration(17, 18) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Remove frequency column
                db.execSQL("CREATE TABLE teachers_new (id TEXT PRIMARY KEY NOT NULL, name TEXT NOT NULL, mobile INTEGER NOT NULL, schoolName TEXT NOT NULL, udise TEXT NOT NULL, teacherClass TEXT NOT NULL, headOfSchool INTEGER NOT NULL, isPinned INTEGER NOT NULL DEFAULT 0)")
                db.execSQL("INSERT INTO teachers_new (id, name, mobile, schoolName, udise, teacherClass, headOfSchool, isPinned) SELECT id, name, mobile, schoolName, udise, teacherClass, headOfSchool, isPinned FROM teachers")
                db.execSQL("DROP TABLE teachers")
                db.execSQL("ALTER TABLE teachers_new RENAME TO teachers")
            }
        }

        private val MIGRATION_18_19 = object : Migration(18, 19) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Same as 17_18 but fixed
                db.execSQL("CREATE TABLE teachers_new (id TEXT PRIMARY KEY NOT NULL, name TEXT NOT NULL, mobile INTEGER NOT NULL, schoolName TEXT NOT NULL, udise TEXT NOT NULL, teacherClass TEXT NOT NULL, headOfSchool INTEGER NOT NULL, isPinned INTEGER NOT NULL DEFAULT 0)")
                db.execSQL("INSERT INTO teachers_new (id, name, mobile, schoolName, udise, teacherClass, headOfSchool, isPinned) SELECT id, name, mobile, schoolName, udise, teacherClass, headOfSchool, isPinned FROM teachers")
                db.execSQL("DROP TABLE teachers")
                db.execSQL("ALTER TABLE teachers_new RENAME TO teachers")
            }
        }

        private val MIGRATION_26_27 = object : Migration(26, 27) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Migrate teachers table primary key to (id, udise)
                db.execSQL("CREATE TABLE teachers_new (id TEXT NOT NULL, name TEXT NOT NULL, mobile INTEGER NOT NULL, schoolName TEXT NOT NULL, udise TEXT NOT NULL, teacherClass TEXT NOT NULL, headOfSchool INTEGER NOT NULL, isFullHead INTEGER NOT NULL, isPinned INTEGER NOT NULL, PRIMARY KEY(id, udise))")
                db.execSQL("INSERT OR REPLACE INTO teachers_new (id, name, mobile, schoolName, udise, teacherClass, headOfSchool, isFullHead, isPinned) SELECT id, name, mobile, schoolName, udise, teacherClass, headOfSchool, isFullHead, isPinned FROM teachers")
                db.execSQL("DROP TABLE teachers")
                db.execSQL("ALTER TABLE teachers_new RENAME TO teachers")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_teachers_mobile ON teachers (mobile)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_teachers_udise ON teachers (udise)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_teachers_name ON teachers (name)")
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "teacher_database"
                )
                .addMigrations(MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19, MIGRATION_26_27)
                .fallbackToDestructiveMigration(true)
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
