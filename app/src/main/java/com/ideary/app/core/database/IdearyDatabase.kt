package com.ideary.app.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.ideary.app.core.database.dao.NoteDao
import com.ideary.app.core.database.entity.NoteEntity

/**
 * Primary Room Database for Ideary offline local storage.
 */
@Database(
    entities = [NoteEntity::class],
    version = 1,
    exportSchema = true
)
abstract class IdearyDatabase : RoomDatabase() {

    abstract fun noteDao(): NoteDao

    companion object {
        const val DATABASE_NAME = "ideary.db"

        @Volatile
        private var INSTANCE: IdearyDatabase? = null

        fun getInstance(context: Context): IdearyDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    IdearyDatabase::class.java,
                    DATABASE_NAME
                )
                .fallbackToDestructiveMigration()
                .build()
                .also { INSTANCE = it }
            }
        }
    }
}
