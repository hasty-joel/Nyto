package com.example

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.example.core.backup.NytoBackupCodec
import com.example.core.model.AnimationIntensity
import com.example.core.model.BackupValidationResult
import com.example.core.model.ChecklistItem
import com.example.core.model.ImportMergeMode
import com.example.core.model.NytoBackupPayload
import com.example.core.model.NytoFolder
import com.example.core.model.NytoNote
import com.example.core.model.NytoSettings
import com.example.core.model.NytoTag
import com.example.core.model.NytoTask
import com.example.core.model.TaskPriority
import com.example.core.model.ThemeMode
import com.example.data.drive.DriveResult
import com.example.data.drive.GoogleDriveBackupManager
import com.example.data.local.NytoDatabase
import com.example.data.local.NytoPreferencesStore
import com.example.data.reminder.TaskReminderScheduler
import com.example.data.repository.NytoRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NytoAuditTest {

    private lateinit var context: Context
    private lateinit var dbFile: File
    private lateinit var database: NytoDatabase
    private lateinit var prefs: NytoPreferencesStore
    private lateinit var scheduler: TaskReminderScheduler
    private lateinit var repository: NytoRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        dbFile = context.getDatabasePath("nyto_audit_test.db")
        if (dbFile.exists()) dbFile.delete()
        database = openTestDatabase(dbFile.name)
        prefs = NytoPreferencesStore(context)
        scheduler = TaskReminderScheduler(context)
        repository = NytoRepository(database, prefs, scheduler)
    }

    @After
    fun tearDown() {
        database.close()
        if (dbFile.exists()) dbFile.delete()
    }

    private fun openTestDatabase(name: String): NytoDatabase {
        return Room.databaseBuilder(context, NytoDatabase::class.java, name)
            .allowMainThreadQueries()
            .addCallback(object : androidx.room.RoomDatabase.Callback() {
                override fun onOpen(db: SupportSQLiteDatabase) {
                    super.onOpen(db)
                    db.execSQL("PRAGMA foreign_keys = ON;")
                }
            })
            .build()
    }

    @Test
    fun `manifest and brand assets are minimal and configured`() {
        assertEquals("NYTO", context.getString(R.string.app_name))
        assertTrue(context.resources.getIdentifier("nyto_logo_dark", "drawable", context.packageName) != 0)
        assertTrue(context.resources.getIdentifier("nyto_logo_light", "drawable", context.packageName) != 0)
        assertTrue(context.resources.getIdentifier("nyto_icon_mark", "drawable", context.packageName) != 0)
        assertTrue(context.resources.getIdentifier("ic_nyto_launcher_fg", "drawable", context.packageName) != 0)

        val pkgInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS
        )
        val perms = pkgInfo.requestedPermissions?.toSet().orEmpty()
        assertFalse("Should not request camera", "android.permission.CAMERA" in perms)
        assertFalse("Should not request mic", "android.permission.RECORD_AUDIO" in perms)
        assertFalse("Should not request contacts", "android.permission.READ_CONTACTS" in perms)
        assertFalse("Should not request fine location", "android.permission.ACCESS_FINE_LOCATION" in perms)
        assertFalse("Should not request broad storage", "android.permission.READ_MEDIA_IMAGES" in perms)
        assertFalse("Should not request exact alarm", "android.permission.SCHEDULE_EXACT_ALARM" in perms)
        assertEquals(0, pkgInfo.applicationInfo?.flags?.and(android.content.pm.ApplicationInfo.FLAG_ALLOW_BACKUP))
    }

    @Test
    fun `room persistence survives database close and reopen`() = runTest {
        val folder = repository.createFolder("Projects", 0xFF22D3EE)
        val note = repository.createNote(title = "Architecture", folderId = folder.id, isPinned = true)
        repository.saveNote(
            note.copy(
                body = "Line 1\nLine 2\nLine 3",
                tags = listOf("android", "nyto"),
                checklist = listOf(
                    ChecklistItem("c1", "Design schema", true),
                    ChecklistItem("c2", "Verify backup", false)
                )
            )
        )
        val task = repository.createTask(
            title = "Ship audit",
            description = "Verify Room and JSON codec",
            priority = TaskPriority.HIGH,
            folderId = folder.id,
            dueAt = 1_900_000_000_000L,
            linkToNoteId = note.id
        )

        // Simulate process/app restart by closing and reopening SQLite file
        database.close()
        database = openTestDatabase(dbFile.name)
        repository = NytoRepository(database, prefs, scheduler)

        val folders = repository.foldersFlow.first()
        val notes = repository.notesFlow.first()
        val tasks = repository.tasksFlow.first()

        assertEquals(1, folders.size)
        assertEquals("Projects", folders.first().name)
        assertEquals(1, notes.size)
        assertEquals("Architecture", notes.first().title)
        assertTrue(notes.first().isPinned)
        assertEquals("Line 1\nLine 2\nLine 3", notes.first().body)
        assertEquals(listOf("android", "nyto"), notes.first().tags)
        assertEquals(2, notes.first().checklist.size)
        assertTrue(notes.first().checklist.first().isChecked)
        assertEquals(listOf(task.id), notes.first().linkedTaskIds)

        assertEquals(1, tasks.size)
        assertEquals(TaskPriority.HIGH, tasks.first().priority)
        assertEquals(listOf(note.id), tasks.first().linkedNoteIds)
    }

    @Test
    fun `deleting folder preserves notes and tasks via SET NULL`() = runTest {
        val folder = repository.createFolder("Temporary", 0xFF168BFF)
        val note = repository.createNote(title = "Keep me", folderId = folder.id)
        val task = repository.createTask(title = "Keep task", folderId = folder.id)

        repository.deleteFolder(folder.id)

        val folders = repository.foldersFlow.first()
        val notes = repository.notesFlow.first()
        val tasks = repository.tasksFlow.first()

        assertTrue(folders.isEmpty())
        assertEquals(1, notes.size)
        assertEquals(note.id, notes.first().id)
        assertNull(notes.first().folderId)
        assertEquals(1, tasks.size)
        assertEquals(task.id, tasks.first().id)
        assertNull(tasks.first().folderId)
    }

    @Test
    fun `deleting note cascades link table without deleting task`() = runTest {
        val note = repository.createNote(title = "Linked note")
        val task = repository.createTask(title = "Linked task", linkToNoteId = note.id)
        assertEquals(listOf(note.id), repository.tasksFlow.first().first().linkedNoteIds)

        repository.deleteNote(note.id)

        val tasks = repository.tasksFlow.first()
        assertEquals(1, tasks.size)
        assertEquals(task.id, tasks.first().id)
        assertTrue(tasks.first().linkedNoteIds.isEmpty())
    }

    @Test
    fun `backup codec roundtrip and strict validation reject bad files`() {
        val payload = NytoBackupPayload(
            schemaVersion = NytoBackupPayload.CURRENT_SCHEMA_VERSION,
            exportedAt = 1_750_000_000_000L,
            folders = listOf(NytoFolder("f1", "Work", 0xFF22D3EE, 100L, 200L)),
            tags = listOf(NytoTag("t1", "focus", 100L)),
            notes = listOf(
                NytoNote(
                    id = "n1",
                    title = "Roadmap",
                    body = "Multiline\nContent",
                    folderId = "f1",
                    isPinned = true,
                    checklist = listOf(ChecklistItem("c1", "Item 1", true)),
                    tags = listOf("focus"),
                    linkedTaskIds = listOf("tk1"),
                    createdAt = 100L,
                    updatedAt = 200L
                )
            ),
            tasks = listOf(
                NytoTask(
                    id = "tk1",
                    title = "Finish plan",
                    priority = TaskPriority.HIGH,
                    folderId = "f1",
                    linkedNoteIds = listOf("n1"),
                    createdAt = 100L,
                    updatedAt = 200L
                )
            ),
            settings = NytoSettings(
                themeMode = ThemeMode.LIGHT,
                binaryAnimationEnabled = false,
                animationIntensity = AnimationIntensity.SUBTLE
            )
        )

        val encoded = NytoBackupCodec.encode(payload)
        val decoded = NytoBackupCodec.decodeAndValidate(encoded)
        assertTrue(decoded is BackupValidationResult.Valid)
        val valid = (decoded as BackupValidationResult.Valid).payload
        assertEquals(1, valid.folders.size)
        assertEquals(1, valid.notes.size)
        assertEquals(1, valid.tasks.size)
        assertEquals(ThemeMode.LIGHT, valid.settings.themeMode)
        assertFalse(valid.settings.binaryAnimationEnabled)

        // Invalid cases
        assertTrue(NytoBackupCodec.decodeAndValidate("") is BackupValidationResult.Invalid)
        assertTrue(NytoBackupCodec.decodeAndValidate("{not-json") is BackupValidationResult.Invalid)
        assertTrue(NytoBackupCodec.decodeAndValidate("""{"app":"OTHER","schemaVersion":1}""") is BackupValidationResult.Invalid)
        assertTrue(NytoBackupCodec.decodeAndValidate("""{"app":"NYTO"}""") is BackupValidationResult.Invalid)
        assertTrue(NytoBackupCodec.decodeAndValidate("""{"app":"NYTO","schemaVersion":99}""") is BackupValidationResult.Invalid)

        // Duplicate IDs inside backup + dangling folderId should be safely handled with warnings
        val dupJson = """
            {
              "app": "NYTO",
              "schemaVersion": 1,
              "exportedAt": 1000,
              "folders": [],
              "notes": [
                {"id": "dup1", "title": "First", "body": "", "folderId": "missing_folder"},
                {"id": "dup1", "title": "Second", "body": ""}
              ],
              "tasks": []
            }
        """.trimIndent()
        val dupResult = NytoBackupCodec.decodeAndValidate(dupJson)
        assertTrue(dupResult is BackupValidationResult.Valid)
        val dupValid = dupResult as BackupValidationResult.Valid
        assertEquals(1, dupValid.payload.notes.size)
        assertNull(dupValid.payload.notes.first().folderId)
        assertTrue(dupValid.warnings.isNotEmpty())
    }

    @Test
    fun `backup restore modes skip duplicates overwrite newer and replace all`() = runTest {
        val localNote = repository.createNote(title = "Local v1")
        repository.saveNote(localNote.copy(body = "Local body"))
        val localUpdatedAt = repository.notesFlow.first().first().updatedAt

        val incomingPayload = NytoBackupPayload(
            exportedAt = localUpdatedAt + 50_000L,
            folders = listOf(NytoFolder("f_new", "Imported Folder", 0xFF22D3EE, 10L, 20L)),
            tags = emptyList(),
            notes = listOf(
                NytoNote(
                    id = localNote.id,
                    title = "Backup newer",
                    body = "Newer body",
                    createdAt = localUpdatedAt,
                    updatedAt = localUpdatedAt + 10_000L
                ),
                NytoNote(
                    id = "n_new",
                    title = "Brand new note",
                    body = "From backup",
                    folderId = "f_new",
                    createdAt = localUpdatedAt,
                    updatedAt = localUpdatedAt
                )
            ),
            tasks = listOf(
                NytoTask(
                    id = "t_new",
                    title = "Imported task",
                    linkedNoteIds = listOf("n_new"),
                    createdAt = localUpdatedAt,
                    updatedAt = localUpdatedAt
                )
            ),
            settings = NytoSettings()
        )

        // 1. MERGE_SKIP_DUPLICATES: keeps local note untouched, imports only new note/folder/task
        val skipSummary = repository.applyBackup(incomingPayload, ImportMergeMode.MERGE_SKIP_DUPLICATES, false)
        assertEquals(1, skipSummary.notesImported)
        assertEquals(1, skipSummary.tasksImported)
        assertEquals(1, skipSummary.skippedDuplicates)
        assertEquals("Local body", repository.notesFlow.first().first { it.id == localNote.id }.body)

        // 2. MERGE_OVERWRITE_NEWER: updates local note because backup updatedAt is newer
        val mergeNewerSummary = repository.applyBackup(incomingPayload, ImportMergeMode.MERGE_OVERWRITE_NEWER, false)
        assertEquals(1, mergeNewerSummary.notesImported)
        assertEquals("Backup newer", repository.notesFlow.first().first { it.id == localNote.id }.title)

        // 3. REPLACE_ALL: clears everything and restores only a single replacement note
        val replacePayload = incomingPayload.copy(
            folders = emptyList(),
            notes = listOf(NytoNote("only_one", "Sole note", "Fresh", createdAt = 1L, updatedAt = 2L)),
            tasks = emptyList()
        )
        val replaceSummary = repository.applyBackup(replacePayload, ImportMergeMode.REPLACE_ALL, false)
        assertEquals(1, replaceSummary.notesImported)
        assertEquals(1, repository.notesFlow.first().size)
        assertEquals("only_one", repository.notesFlow.first().first().id)
        assertTrue(repository.tasksFlow.first().isEmpty())
    }

    @Test
    fun `drive manager fails closed without credentials and validates redirect uri`() = runTest {
        val drive = GoogleDriveBackupManager(context)
        assertFalse(drive.isConfigured)
        assertFalse(drive.isConnected)
        assertTrue(drive.createAuthorizationIntent() is DriveResult.Error)
        assertTrue(drive.uploadBackupJson("{}", "test.json") is DriveResult.Error)

        val badRedirect = drive.handleOAuthRedirect(Uri.parse("https://evil.example/cb?code=123"))
        assertTrue(badRedirect is DriveResult.Error)

        val badStateRedirect = drive.handleOAuthRedirect(
            Uri.parse("${GoogleDriveBackupManager.REDIRECT_URI}?code=123&state=forged")
        )
        assertTrue(badStateRedirect is DriveResult.Error)
    }

    @Test
    fun `task completion toggle sets and clears completedAt`() = runTest {
        val task = repository.createTask(title = "Toggle me", priority = TaskPriority.LOW)
        assertFalse(task.isCompleted)
        assertNull(task.completedAt)

        repository.toggleTaskCompleted(task)
        val doneTask = repository.tasksFlow.first().first()
        assertTrue(doneTask.isCompleted)
        assertNotNull(doneTask.completedAt)

        repository.toggleTaskCompleted(doneTask)
        val undoneTask = repository.tasksFlow.first().first()
        assertFalse(undoneTask.isCompleted)
        assertNull(undoneTask.completedAt)
    }
}
