package com.example

import android.app.Application
import com.example.data.drive.GoogleDriveBackupManager
import com.example.data.local.NytoDatabase
import com.example.data.local.NytoPreferencesStore
import com.example.data.reminder.TaskReminderScheduler
import com.example.data.repository.NytoRepository

class NytoAppContainer(application: Application) {
    val database: NytoDatabase by lazy { NytoDatabase.getInstance(application) }
    val preferencesStore: NytoPreferencesStore by lazy { NytoPreferencesStore(application) }
    val reminderScheduler: TaskReminderScheduler by lazy { TaskReminderScheduler(application) }
    val repository: NytoRepository by lazy {
        NytoRepository(
            database = database,
            preferences = preferencesStore,
            reminderScheduler = reminderScheduler
        )
    }
    val driveBackupManager: GoogleDriveBackupManager by lazy {
        GoogleDriveBackupManager(application)
    }
}

class NytoApplication : Application() {
    lateinit var container: NytoAppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = NytoAppContainer(this)
    }
}
