package io.legado.app.core.draft

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * READ-DRAFT-01 批注/书评草稿持久化内核测试。
 * 断言：保存后可恢复；丢弃后为空；匿名开关可切；保存失败保留内存副本；空草稿不进恢复提示。
 * 纯 JVM，不依赖 Android 类。
 */
class BookDraftStoreTest {

    private val now = 1_700_000_000_000L

    @Test
    fun `saved draft can be restored`() {
        val store = MemoryDraftStore()
        val result = BookDraftPolicy.save(
            store, "书A", DraftKind.NOTE, "这段写得好", anonymous = false, now,
        )
        assertTrue(result is DraftSaveResult.Saved)
        val restored = BookDraftPolicy.restoreCandidate(store.load("书A", DraftKind.NOTE))
        assertEquals("这段写得好", restored?.content)
        assertTrue(restored?.persisted == true)
    }

    @Test
    fun `discard removes draft`() {
        val store = MemoryDraftStore()
        BookDraftPolicy.save(store, "书B", DraftKind.REVIEW, "书评草稿", false, now)
        store.discard("书B", DraftKind.REVIEW)
        assertNull(store.load("书B", DraftKind.REVIEW))
    }

    @Test
    fun `anonymous flag toggles on review draft`() {
        val store = MemoryDraftStore()
        BookDraftPolicy.save(store, "书C", DraftKind.REVIEW, "公开书评", false, now)
        val draft = store.load("书C", DraftKind.REVIEW)!!
        val anonymous = BookDraftPolicy.toggleAnonymous(draft, true)
        assertTrue(anonymous.anonymous)
        assertFalse(draft.anonymous)
    }

    @Test
    fun `persist failure keeps in-memory copy`() {
        val failing = object : DraftStore {
            override fun load(bookKey: String, kind: DraftKind): BookDraft? = null
            override fun save(draft: BookDraft): BookDraft = throw IllegalStateException("io down")
            override fun discard(bookKey: String, kind: DraftKind) {}
            override fun allForBook(bookKey: String): List<BookDraft> = emptyList()
            override fun clearAll() {}
        }
        val result = BookDraftPolicy.save(failing, "书D", DraftKind.NOTE, "未保存的字", false, now)
        assertTrue(result is DraftSaveResult.RetainedInMemory)
        val copy = (result as DraftSaveResult.RetainedInMemory).draft
        assertEquals("未保存的字", copy.content)
        assertFalse(copy.persisted)
    }

    @Test
    fun `blank draft is not a restore candidate`() {
        val draft = BookDraft("书E", DraftKind.NOTE, "   ", false, now, persisted = true)
        assertNull(BookDraftPolicy.restoreCandidate(draft))
    }
}
