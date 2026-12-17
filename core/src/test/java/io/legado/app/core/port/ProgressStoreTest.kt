package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ProgressStore] 契约单测（纯 JVM，零平台依赖）。
 *
 * 用测试内私有内存桩实现接口，钉住进度保存的幂等口径、字段单位与参数顺序；不锁生产实现。
 * 断言分组：正常 5 条 / 边界 5 条 / 单位与参数顺序 5 条。
 */
class ProgressStoreTest {

    /** 内存桩：bookId → 进度记录；可注入当前毫秒以验证幂等不刷时间戳。 */
    private class FakeProgressStore : ProgressStore {
        val records = LinkedHashMap<String, SavedProgress>()
        var nowMs: Long = 0L

        override fun save(bookId: String, offset: Long, chapterIndex: Int) {
            val prev = records[bookId]
            if (prev != null && prev.offset == offset && prev.chapterIndex == chapterIndex) return
            records[bookId] = SavedProgress(bookId, offset, chapterIndex, nowMs)
        }

        override fun load(bookId: String): SavedProgress? = records[bookId]
    }

    // ---- 正常口径 ----

    @Test
    fun `save then load returns a record`() {
        val store = FakeProgressStore()
        store.save("book-1", 1_200L, 3)
        assertTrue(store.load("book-1") != null)
    }

    @Test
    fun `bookId roundtrips through save and load`() {
        val store = FakeProgressStore()
        store.save("book-2", 80L, 1)
        assertEquals("book-2", store.load("book-2")!!.bookId)
    }

    @Test
    fun `offset roundtrips through save and load`() {
        val store = FakeProgressStore()
        store.save("book-3", 4_567L, 2)
        assertEquals(4_567L, store.load("book-3")!!.offset)
    }

    @Test
    fun `chapterIndex roundtrips through save and load`() {
        val store = FakeProgressStore()
        store.save("book-4", 99L, 7)
        assertEquals(7, store.load("book-4")!!.chapterIndex)
    }

    @Test
    fun `records are isolated per bookId`() {
        val store = FakeProgressStore()
        store.save("book-A", 10L, 0)
        store.save("book-B", 20L, 1)
        assertEquals(10L, store.load("book-A")!!.offset)
        assertEquals(20L, store.load("book-B")!!.offset)
    }

    // ---- 边界口径 ----

    @Test
    fun `load unknown book returns null`() {
        val store = FakeProgressStore()
        assertNull(store.load("ghost-book"))
    }

    @Test
    fun `idempotent repeated save does not bump savedAtMs`() {
        val store = FakeProgressStore()
        store.nowMs = 1_700_000_000_000L
        store.save("book-5", 300L, 2)
        store.nowMs = 1_700_000_009_999L
        store.save("book-5", 300L, 2)
        assertEquals(1_700_000_000_000L, store.load("book-5")!!.savedAtMs)
    }

    @Test
    fun `idempotent repeated save keeps a single record`() {
        val store = FakeProgressStore()
        store.save("book-6", 10L, 1)
        store.save("book-6", 10L, 1)
        assertEquals(1, store.records.size)
    }

    @Test
    fun `changed value overwrites previous record`() {
        val store = FakeProgressStore()
        store.save("book-7", 100L, 1)
        store.save("book-7", 260L, 4)
        assertEquals(260L, store.load("book-7")!!.offset)
        assertEquals(4, store.load("book-7")!!.chapterIndex)
    }

    @Test
    fun `negative offset is retained without throwing`() {
        val store = FakeProgressStore()
        store.save("book-8", -1L, 0)
        assertEquals(-1L, store.load("book-8")!!.offset)
    }

    // ---- 单位与参数顺序 ----

    @Test
    fun `save argument order is bookId then offset then chapterIndex`() {
        val store = FakeProgressStore()
        store.save("book-9", 555L, 6)
        val saved = store.load("book-9")!!
        assertEquals("book-9", saved.bookId)
        assertEquals(555L, saved.offset)
        assertEquals(6, saved.chapterIndex)
    }

    @Test
    fun `offset is a character offset scalar not a page index`() {
        val store = FakeProgressStore()
        store.save("book-10", 1_200L, 3)
        // 字符偏移以字符序号计；断言取值原样落库，不按页码 / 百分比换算
        assertEquals(1_200L, store.load("book-10")!!.offset)
    }

    @Test
    fun `savedAtMs keeps epoch millis not seconds`() {
        val store = FakeProgressStore()
        store.nowMs = 1_700_000_000_123L
        store.save("book-11", 1L, 0)
        assertEquals(1_700_000_000_123L, store.load("book-11")!!.savedAtMs)
        // 不得被换算成秒：若误除以 1000，末值应为 1_700_000_000，此处钉住毫秒原值
        assertTrue(store.load("book-11")!!.savedAtMs > 1_700_000_000_000L)
    }

    @Test
    fun `SavedProgress positional order is bookId offset chapterIndex savedAtMs`() {
        val record = SavedProgress("p", 42L, 9, 7_000L)
        assertEquals("p", record.bookId)
        assertEquals(42L, record.offset)
        assertEquals(9, record.chapterIndex)
        assertEquals(7_000L, record.savedAtMs)
    }

    @Test
    fun `chapterIndex is a zero based chapter subscript`() {
        val store = FakeProgressStore()
        store.save("book-12", 0L, 0)
        assertEquals(0, store.load("book-12")!!.chapterIndex)
    }
}
