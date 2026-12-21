package dev.mean.app

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.FutureTask
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Device-only tests. Each test owns its own database and never opens the user's mean.db. */
@RunWith(AndroidJUnit4::class)
class StoreTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val application = instrumentation.targetContext.applicationContext as Application
    private val name = "mean-store-${UUID.randomUUID()}.db"
    private val day = LocalDate.of(2024, 2, 29)
    private var owner = ViewModelStore()
    private val factory = object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = MeanStore(application, name) as T
    }

    private fun <T> main(block: () -> T): T {
        val task = FutureTask(Callable { block() })
        instrumentation.runOnMainSync(task)
        return task.get()
    }

    private fun open(): MeanStore = ViewModelProvider(owner, factory)[MeanStore::class.java]

    private fun recreate(): MeanStore {
        owner.clear()
        owner = ViewModelStore()
        return open()
    }

    private fun await(message: String, condition: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + 15_000
        while (!main(condition)) {
            check(SystemClock.elapsedRealtime() < deadline) { message }
            SystemClock.sleep(15)
        }
    }

    private fun settled(store: MeanStore): MeanStore {
        await("Database did not finish loading or saving") {
            check(store.error == null) { store.error.orEmpty() }
            store.ready && store.saved
        }
        return store
    }

    private fun database(block: (SQLiteDatabase) -> Unit) {
        SQLiteDatabase.openDatabase(application.getDatabasePath(name).path, null,
            SQLiteDatabase.OPEN_READWRITE).use(block)
    }

    @After
    fun cleanup() {
        main { owner.clear() }
        application.deleteDatabase(name)
    }

    @Test
    fun exampleBookmarksAreReversibleAndCopiesRemainIndependent() {
        val store = settled(main { open() })
        val sample = sampleNotes.first()
        val copy = main {
            assertTrue(store.notes.isEmpty())
            store.star(sample.id)
            assertTrue(store.notes.single().starred)
            store.create(sample.title, sample.body)
        }
        settled(store)
        val reopened = settled(main { recreate() })
        main {
            assertEquals(sample.body, reopened.notes.single { it.id == sample.id }.body)
            reopened.update(copy, "我的副本", "第一稿")
            reopened.star(sample.id)
        }
        settled(reopened)
        val result = settled(main { recreate() })
        main {
            assertEquals(copy, result.notes.single().id)
            assertEquals("第一稿", result.notes.single().body)
            assertFalse(sample.starred)
        }
    }

    @Test
    fun emptyStartImmediateEditsAndPersistentOrdering() {
        val store = settled(main { open() })
        val ids = main {
            assertTrue(store.notes.isEmpty())
            assertTrue(store.tasks.isEmpty())
            assertTrue(store.views.isEmpty())
            assertEquals(Prefs(), store.prefs)
            val a = store.create()
            val b = store.create("第二篇", "纸面")
            assertTrue(a > 0 && b > 0 && a != b)
            assertEquals(listOf(b, a), store.notes.map { it.id })
            store.star(a)
            repeat(120) { store.update(a, "初稿 '一'", "第 $it 行\n写下 🌱") }
            assertEquals(a, store.notes.first().id)
            assertTrue(store.notes[0].updated > store.notes[1].updated)
            assertTrue(store.notes.first().starred)
            assertEquals("第 119 行\n写下 🌱", store.notes.first().body)
            assertFalse(store.saved)
            store.putTask(null, day, 1439, "睡前", false)
            val late = store.tasks.single().id
            store.putTask(null, day, 0, "翻页", false)
            store.putTask(late, day.plusDays(1), 60, "新的一天", true)
            assertEquals(listOf(0, 60), store.tasks.map { it.minute })
            assertTrue(store.tasks.last().done)
            store.view(day)
            store.view(day)
            store.view(day.plusDays(1))
            store.setPrefs(Prefs(1, false, 5))
            assertEquals(14, store.prefs.fontSize)
            store.setPrefs(Prefs(2, true, 50))
            assertEquals(32, store.prefs.fontSize)
            Triple(a, b, late)
        }
        settled(store)
        val restored = settled(main { recreate() })
        main {
            assertEquals(listOf(ids.first, ids.second), restored.notes.map { it.id })
            assertEquals("初稿 '一'", restored.notes.first().title)
            assertEquals("第 119 行\n写下 🌱", restored.notes.first().body)
            assertTrue(restored.notes.first().starred)
            assertEquals(Task(ids.third, day.plusDays(1), 60, "新的一天", true), restored.tasks.last())
            assertEquals(mapOf(day to 2, day.plusDays(1) to 1), restored.views)
            assertEquals(Prefs(2, true, 32), restored.prefs)
            restored.remove(ids.second)
            restored.removeTask(ids.third)
            restored.star(ids.first)
        }
        settled(restored)
        val final = settled(main { recreate() })
        main {
            assertFalse(final.notes.single().starred)
            assertEquals("翻页", final.tasks.single().title)
        }
    }

    @Test
    fun editsBeforeLoadMergeWithDiskAndSurviveOwnerClear() {
        val seed = settled(main { open() })
        val id = main {
            seed.view(day)
            seed.setPrefs(Prefs(1, true, 20))
            seed.create("保留", "第一版")
        }
        settled(seed)
        val returning = main {
            // The load callback cannot run until this main-thread block returns.
            val fresh = recreate()
            assertFalse(fresh.ready)
            fresh.update(id, "保留", "第二版")
            fresh.star(id)
            fresh.view(day)
            val justCreated = fresh.create("随记")
            fresh.update(justCreated, "随记", "退出前最后一笔")
            assertEquals("退出前最后一笔", fresh.notes.single().body)
            recreate()
        }
        settled(returning)
        val cold = settled(main { recreate() })
        main {
            assertEquals(2, cold.notes.size)
            assertEquals("退出前最后一笔", cold.notes.first().body)
            assertEquals("第二版", cold.notes.last().body)
            assertTrue(cold.notes.last().starred)
            assertEquals(mapOf(day to 2), cold.views)
            assertEquals(Prefs(1, true, 20), cold.prefs)
            repeat(50) { cold.update(id, "保留", "关闭前 $it") }
            owner.clear()
            owner = ViewModelStore()
        }
        // No ViewModel remains attached while the in-flight write and its successor finish.
        settled(cold)
        val reopened = settled(main { open() })
        main { assertEquals("关闭前 49", reopened.notes.first().body) }
    }

    @Test
    fun failedWriteRetainsLatestSnapshotForExplicitRetry() {
        val store = settled(main { open() })
        val id = main { store.create("原稿", "纸") }
        settled(store)
        database { db ->
            db.execSQL("""CREATE TRIGGER stop_update BEFORE UPDATE ON notes
                BEGIN SELECT RAISE(ABORT, 'intentional device test failure'); END""")
        }
        main { store.update(id, "原稿", "未写入") }
        await("Write failure was not reported") { store.error != null }
        main {
            assertNotNull(store.error)
            assertTrue(store.ready)
            assertFalse(store.saved)
            store.clearError()
            assertNull(store.error)
            assertFalse(store.saved)
            store.update(id, "已修改", "保留最新内容")
            store.view(day)
            assertEquals("保留最新内容", store.notes.single().body)
        }
        database { db ->
            db.rawQuery("SELECT body FROM notes", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("纸", cursor.getString(0))
            }
            db.execSQL("DROP TRIGGER stop_update")
        }
        main { store.retry() }
        settled(store)
        val cold = settled(main { recreate() })
        main {
            assertEquals("保留最新内容", cold.notes.single().body)
            assertEquals(mapOf(day to 1), cold.views)
        }
    }

    @Test
    fun readFailureDoesNotReplaceExistingRowsWithEmptyDefaults() {
        val store = settled(main { open() })
        main { store.create("原有文稿", "正文") }
        settled(store)
        main { owner.clear(); owner = ViewModelStore() }
        database { it.version = 2 }
        val blocked = main { open() }
        await("Unsupported schema was not reported") { blocked.error != null }
        main {
            assertFalse(blocked.ready)
            assertFalse(blocked.saved)
            blocked.create("读取期间新增")
        }
        database { it.version = 1 }
        main { blocked.retry() }
        settled(blocked)
        val cold = settled(main { recreate() })
        main { assertEquals(listOf("读取期间新增", "原有文稿"), cold.notes.map { it.title }) }
    }

    @Test
    fun manuscriptLargerThanTypicalCursorWindowRoundTrips() {
        val body = "山川与纸张。\n".repeat(128_000)
        val store = settled(main { open() })
        main { store.create("长文", body) }
        settled(store)
        val cold = settled(main { recreate() })
        main { assertEquals(body, cold.notes.single().body) }
    }
}
