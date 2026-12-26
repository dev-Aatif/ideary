package com.ideary.app.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.ideary.app.core.database.dao.NoteDao
import com.ideary.app.core.database.entity.NoteEntity

/**
 * Primary Room Database for Ideary offline local storage.
 */
@Database(
    entities = [NoteEntity::class],
    version = 2,
    exportSchema = true
)
abstract class IdearyDatabase : RoomDatabase() {

    abstract fun noteDao(): NoteDao

    companion object {
        const val DATABASE_NAME = "ideary.db"

        /**
         * Non-destructive migration from v1 to v2 adding To-Do mode, completion, and archive flags.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN is_task INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE notes ADD COLUMN is_completed INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE notes ADD COLUMN is_archived INTEGER NOT NULL DEFAULT 0")
            }
        }

        @Volatile
        private var INSTANCE: IdearyDatabase? = null

        fun getInstance(context: Context): IdearyDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    IdearyDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
