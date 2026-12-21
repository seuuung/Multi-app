package com.multiclone.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [ClonedAppEntity::class, WebProfileEntity::class],
    version = 4,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun clonedAppDao(): ClonedAppDao
    abstract fun webProfileDao(): WebProfileDao

    companion object {
        private const val DB_NAME = "multiclone.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE web_profiles ADD COLUMN isHidden INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE virtual_spaces (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, color INTEGER NOT NULL)")
                db.execSQL("ALTER TABLE cloned_apps ADD COLUMN groupId INTEGER")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS cloned_apps_new (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        sourcePackageName TEXT NOT NULL,
                        sourceAppName TEXT NOT NULL,
                        targetPackageName TEXT NOT NULL,
                        targetAppName TEXT NOT NULL,
                        cloneIndex INTEGER NOT NULL,
                        versionName TEXT NOT NULL,
                        isSplitApk INTEGER NOT NULL,
                        createdAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO cloned_apps_new (
                        id, sourcePackageName, sourceAppName, targetPackageName,
                        targetAppName, cloneIndex, versionName, isSplitApk, createdAtMillis
                    )
                    SELECT
                        id, sourcePackageName, sourceAppName, targetPackageName,
                        targetAppName, cloneIndex, versionName, isSplitApk, createdAtMillis
                    FROM cloned_apps
                    WHERE targetPackageName NOT LIKE 'com.multiclone.space.%'
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE cloned_apps")
                db.execSQL("ALTER TABLE cloned_apps_new RENAME TO cloned_apps")
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_cloned_apps_targetPackageName ON cloned_apps (targetPackageName)"
                )
                db.execSQL("DROP TABLE IF EXISTS virtual_spaces")
            }
        }

        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DB_NAME
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
