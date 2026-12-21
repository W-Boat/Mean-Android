package dev.mean.app

import android.app.Application
import android.database.DatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteDatabaseCorruptException
import android.database.sqlite.SQLiteOpenHelper
import android.os.Handler
import android.os.Looper
import androidx.annotation.MainThread
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.AndroidViewModel
import java.time.LocalDate
import java.util.concurrent.Executors
import java.util.concurrent.ThreadLocalRandom
import java.util.concurrent.atomic.AtomicLong

private data class StoreData(
    val notes: List<Note> = emptyList(),
    val tasks: List<Task> = emptyList(),
    val views: Map<LocalDate, Int> = emptyMap(),
    val prefs: Prefs = Prefs()
) {
    fun timestamp(now: Long): Long = maxOf(now, (notes.firstOrNull()?.updated ?: 0L) + 1L)
}

private val taskOrder = compareBy<Task>({ it.day }, { it.minute }, { it.id })
private fun Boolean.bit() = if (this) 1 else 0

private class MeanDatabase(application: Application, name: String) : SQLiteOpenHelper(
    application, name, null, 1,
    DatabaseErrorHandler {
        // The platform's default corruption handler can delete the database.
        throw SQLiteDatabaseCorruptException("Mean database is damaged")
    }
) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE notes (
            id INTEGER PRIMARY KEY, title TEXT NOT NULL, body TEXT NOT NULL,
            updated INTEGER NOT NULL, starred INTEGER NOT NULL DEFAULT 0)""")
        db.execSQL("""CREATE TABLE tasks (
            id INTEGER PRIMARY KEY, day INTEGER NOT NULL,
            minute INTEGER NOT NULL CHECK(minute BETWEEN 0 AND 1439),
            title TEXT NOT NULL, done INTEGER NOT NULL)""")
        db.execSQL("""CREATE TABLE daily_views (
            day INTEGER PRIMARY KEY, total INTEGER NOT NULL CHECK(total >= 0))""")
        db.execSQL("""CREATE TABLE preferences (
            id INTEGER PRIMARY KEY CHECK(id = 1), theme INTEGER NOT NULL,
            reduce INTEGER NOT NULL, font_size INTEGER NOT NULL)""")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        error("Unsupported Mean database upgrade $oldVersion to $newVersion")
    }

    fun load(): StoreData {
        val db = writableDatabase
        val notes = mutableListOf<Note>()
        // Read oversized manuscripts outside CursorWindow, whose capacity varies by device.
        db.rawQuery("""SELECT id, title, updated, starred,
            CASE WHEN length(CAST(body AS BLOB)) < 524288 THEN body END
            FROM notes ORDER BY updated DESC, id DESC""", null).use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getLong(0)
                val body = if (cursor.isNull(4)) {
                    db.compileStatement("SELECT body FROM notes WHERE id = ?").use { statement ->
                        statement.bindLong(1, id)
                        requireNotNull(statement.simpleQueryForString())
                    }
                } else cursor.getString(4)
                notes += Note(id, cursor.getString(1), body, cursor.getLong(2), cursor.getInt(3) != 0)
            }
        }
        val tasks = mutableListOf<Task>()
        db.rawQuery("SELECT id, day, minute, title, done FROM tasks ORDER BY day, minute, id", null).use { cursor ->
            while (cursor.moveToNext()) {
                tasks += Task(cursor.getLong(0), LocalDate.ofEpochDay(cursor.getLong(1)),
                    cursor.getInt(2), cursor.getString(3), cursor.getInt(4) != 0)
            }
        }
        val views = mutableMapOf<LocalDate, Int>()
        db.rawQuery("SELECT day, total FROM daily_views", null).use { cursor ->
            while (cursor.moveToNext()) views[LocalDate.ofEpochDay(cursor.getLong(0))] = cursor.getInt(1)
        }
        val prefs = db.rawQuery("SELECT theme, reduce, font_size FROM preferences WHERE id = 1", null).use { cursor ->
            if (cursor.moveToFirst()) Prefs(cursor.getInt(0), cursor.getInt(1) != 0, cursor.getInt(2).coerceIn(14, 32))
            else Prefs()
        }
        return StoreData(notes, tasks, views, prefs)
    }

    // Compare against the last committed state. A failed transaction keeps that baseline intact.
    fun save(before: StoreData, after: StoreData) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            if (before.notes !== after.notes) {
                val old = before.notes.associateByTo(mutableMapOf()) { it.id }
                for (note in after.notes) {
                    val previous = old.remove(note.id)
                    if (previous == note) continue
                    val sql = if (previous == null)
                        "INSERT INTO notes(title, body, updated, starred, id) VALUES (?, ?, ?, ?, ?)"
                    else "UPDATE notes SET title = ?, body = ?, updated = ?, starred = ? WHERE id = ?"
                    db.execSQL(sql, arrayOf(note.title, note.body, note.updated, note.starred.bit(), note.id))
                }
                for (id in old.keys) db.execSQL("DELETE FROM notes WHERE id = ?", arrayOf(id))
            }
            if (before.tasks !== after.tasks) {
                val old = before.tasks.associateByTo(mutableMapOf()) { it.id }
                for (task in after.tasks) {
                    val previous = old.remove(task.id)
                    if (previous == task) continue
                    val sql = if (previous == null)
                        "INSERT INTO tasks(day, minute, title, done, id) VALUES (?, ?, ?, ?, ?)"
                    else "UPDATE tasks SET day = ?, minute = ?, title = ?, done = ? WHERE id = ?"
                    db.execSQL(sql, arrayOf(task.day.toEpochDay(), task.minute, task.title, task.done.bit(), task.id))
                }
                for (id in old.keys) db.execSQL("DELETE FROM tasks WHERE id = ?", arrayOf(id))
            }
            if (before.views !== after.views) {
                for ((day, total) in after.views) {
                    if (before.views[day] == total) continue
                    db.execSQL("INSERT OR REPLACE INTO daily_views(day, total) VALUES (?, ?)",
                        arrayOf(day.toEpochDay(), total))
                }
            }
            if (before.prefs != after.prefs) {
                val p = after.prefs
                db.execSQL("INSERT OR REPLACE INTO preferences(id, theme, reduce, font_size) VALUES (1, ?, ?, ?)",
                    arrayOf(p.theme, p.reduce.bit(), p.fontSize))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}

private fun onMain() = check(Looper.myLooper() == Looper.getMainLooper()) {
    "MeanStore changes must run on the main thread"
}

/** One owner per database, shared across overlapping activities. Only immutable data crosses threads. */
private class StoreSession private constructor(application: Application, private val name: String) {
    companion object {
        private val sessions = mutableMapOf<String, StoreSession>()
        private val io = Executors.newSingleThreadExecutor { work -> Thread(work, "Mean SQLite") }
        private val main = Handler(Looper.getMainLooper())
        private val ids = AtomicLong(ThreadLocalRandom.current().nextLong(1L, Long.MAX_VALUE / 2))

        fun acquire(application: Application, name: String): StoreSession {
            onMain()
            return sessions.getOrPut(name) { StoreSession(application, name) }.also { it.clients++ }
        }
    }

    private val db = MeanDatabase(application, name)
    private var clients = 0
    private var busy = false
    private var failed = false
    private var committed: StoreData? = null
    private var current = StoreData()
    private val earlyChanges = mutableListOf<(StoreData) -> StoreData>()

    val notes = mutableStateOf(current.notes)
    val tasks = mutableStateOf(current.tasks)
    val views = mutableStateOf(current.views)
    val prefs = mutableStateOf(current.prefs)
    val ready = mutableStateOf(false)
    val saved = mutableStateOf(false)
    val error = mutableStateOf<String?>(null)

    init { load() }

    fun nextId(): Long {
        onMain()
        while (true) {
            val id = ids.getAndIncrement()
            if (current.notes.none { it.id == id } && current.tasks.none { it.id == id }) return id
        }
    }

    private fun publish(data: StoreData) {
        current = data
        notes.value = data.notes
        tasks.value = data.tasks
        views.value = data.views
        prefs.value = data.prefs
    }

    fun change(edit: (StoreData) -> StoreData) {
        onMain()
        val next = edit(current)
        // Even a no-op on the provisional empty state may target a row still loading.
        if (committed == null) earlyChanges += edit
        if (next === current) return
        publish(next)
        saved.value = false
        flush()
    }

    private fun load() {
        busy = true
        io.execute {
            val result = runCatching { db.load() }
            main.post {
                busy = false
                result.fold(onSuccess = { disk ->
                    committed = disk
                    publish(earlyChanges.fold(disk) { state, edit -> edit(state) })
                    earlyChanges.clear()
                    ready.value = true
                    flush()
                }, onFailure = { fail("无法读取本机数据。请检查存储空间后重试。") })
            }
        }
    }

    private fun fail(message: String) {
        failed = true
        saved.value = false
        error.value = message
    }

    private fun flush() {
        val before = committed ?: return
        if (busy || failed) return
        val target = current
        if (before == target) {
            saved.value = true
            closeIfIdle()
            return
        }
        // Start immediately, then collapse edits made during this write into the next transaction.
        busy = true
        io.execute {
            val result = runCatching { db.save(before, target) }
            main.post {
                busy = false
                if (result.isSuccess) {
                    committed = target
                    flush()
                } else {
                    fail("修改尚未保存。请检查本机空间后重试。")
                }
            }
        }
    }

    fun retry() {
        onMain()
        if (busy) return
        error.value = null
        failed = false
        if (committed == null) load() else flush()
    }

    fun release() {
        onMain()
        clients--
        closeIfIdle()
    }

    private fun closeIfIdle() {
        // Pending writes outlive a cleared ViewModel. An uncommitted session can be reattached.
        if (clients != 0 || busy || !saved.value) return
        sessions.remove(name)
        io.execute { db.close() }
    }
}

class MeanStore internal constructor(application: Application, databaseName: String) : AndroidViewModel(application) {
    constructor(application: Application) : this(application, "mean.db")

    private val session = StoreSession.acquire(application, databaseName)
    val notes: List<Note> by session.notes
    val tasks: List<Task> by session.tasks
    val views: Map<LocalDate, Int> by session.views
    val prefs: Prefs by session.prefs
    val ready: Boolean by session.ready
    val error: String? by session.error
    val saved: Boolean by session.saved

    @MainThread
    fun create(title: String = "", body: String = ""): Long {
        val id = session.nextId()
        val now = System.currentTimeMillis()
        session.change { state ->
            val note = Note(id, title, body, state.timestamp(now), false)
            state.copy(notes = listOf(note) + state.notes)
        }
        return id
    }

    @MainThread
    fun update(id: Long, title: String, body: String) {
        val now = System.currentTimeMillis()
        session.change { state ->
            val old = state.notes.find { it.id == id } ?: return@change state
            if (old.title == title && old.body == body) return@change state
            val note = old.copy(title = title, body = body, updated = state.timestamp(now))
            state.copy(notes = listOf(note) + state.notes.filterNot { it.id == id })
        }
    }

    @MainThread
    fun star(id: Long) {
        val now = System.currentTimeMillis()
        session.change { state ->
            if (id < 0) {
                val sample = sampleNotes.firstOrNull { it.id == id } ?: return@change state
                val others = state.notes.filterNot { it.id == id }
                return@change if (others.size < state.notes.size) state.copy(notes = others)
                else state.copy(notes = listOf(sample.copy(updated = state.timestamp(now), starred = true)) + others)
            }
            val old = state.notes.find { it.id == id } ?: return@change state
            val note = old.copy(starred = !old.starred, updated = state.timestamp(now))
            state.copy(notes = listOf(note) + state.notes.filterNot { it.id == id })
        }
    }

    @MainThread
    fun remove(id: Long) {
        session.change { state -> state.copy(notes = state.notes.filterNot { it.id == id }) }
    }

    @MainThread
    fun view(day: LocalDate) {
        session.change { state ->
            val hits = state.views[day] ?: 0
            if (hits == Int.MAX_VALUE) state else state.copy(views = state.views + (day to hits + 1))
        }
    }

    @MainThread
    fun setPrefs(value: Prefs) {
        val prefs = value.copy(fontSize = value.fontSize.coerceIn(14, 32))
        session.change { state -> state.copy(prefs = prefs) }
    }

    @MainThread
    fun putTask(id: Long?, day: LocalDate, minute: Int, title: String, done: Boolean) {
        val task = Task(id ?: session.nextId(), day, minute, title, done)
        session.change { state ->
            val rows = state.tasks.filterNot { it.id == task.id } + task
            state.copy(tasks = rows.sortedWith(taskOrder))
        }
    }

    @MainThread
    fun removeTask(id: Long) {
        session.change { state -> state.copy(tasks = state.tasks.filterNot { it.id == id }) }
    }

    @MainThread
    fun clearError() {
        onMain()
        session.error.value = null
    }

    @MainThread
    fun retry() = session.retry()

    override fun onCleared() {
        session.release()
        super.onCleared()
    }
}
