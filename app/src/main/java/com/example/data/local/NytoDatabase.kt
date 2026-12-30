package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        FolderEntity::class,
        TagEntity::class,
        NoteEntity::class,
        TaskEntity::class,
        NoteTaskLinkEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class NytoDatabase : RoomDatabase() {
    abstract fun folderDao(): FolderDao
    abstract fun tagDao(): TagDao
    abstract fun noteDao(): NoteDao
    abstract fun taskDao(): TaskDao
    abstract fun noteTaskLinkDao(): NoteTaskLinkDao

    companion object {
        private const val DATABASE_NAME = "nyto_private.db"

        @Volatile
        private var INSTANCE: NytoDatabase? = null

        /**
         * Explicit migration registry so future schema updates preserve all private user data
         * without destructive fallbacks.
         */
        private val MIGRATIONS: Array<Migration> = arrayOf(
            // Add MIGRATION_1_2 here when bumping schema version in future releases.
        )

        fun getInstance(context: Context): NytoDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NytoDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(*MIGRATIONS)
                    .addCallback(object : Callback() {
                        override fun onOpen(db: SupportSQLiteDatabase) {
                            super.onOpen(db)
                            db.execSQL("PRAGMA foreign_keys = ON;")
                        }
                    })
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
