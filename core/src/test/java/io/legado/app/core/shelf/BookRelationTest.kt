package io.legado.app.core.shelf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * READ-SHELF-01 书架三分关系内核测试。
 * 断言：同一本书三态互转不重复、不丢进度；写失败回滚上一态；同态重复操作不重复入库。
 * 纯 JVM，不依赖 Android 类。
 */
class BookRelationTest {

    private val now = 1_700_000_000_000L

    @Test
    fun `new book enters reading once`() {
        val store = MemoryBookRelationStore()
        val result = BookRelationPolicy.transition(
            store, "红楼|曹雪芹", BookRelation.READING, 0.25f, now,
        )
        assertTrue(result is RelationTransition.Changed)
        assertEquals(1, store.size())
        assertEquals(BookRelation.READING, (result as RelationTransition.Changed).new)
    }

    @Test
    fun `transition between states keeps one record and preserves progress`() {
        val store = MemoryBookRelationStore()
        BookRelationPolicy.transition(store, "书A", BookRelation.READING, 0.4f, now)

        val previous = store.get("书A")
        val backlog = BookRelationPolicy.transition(store, "书A", BookRelation.BACKLOG, null, now + 1)
        assertTrue(backlog is RelationTransition.Changed)
        assertEquals(1, store.size())
        // 进度保留：互转后进度快照等于既有进度，未被重置。
        assertTrue(BookRelationPolicy.preservesProgress(previous, store.get("书A")!!))
        assertEquals(0.4f, store.get("书A")!!.progressRatio)

        val follow = BookRelationPolicy.transition(store, "书A", BookRelation.FOLLOW_UP, 0.6f, now + 2)
        assertTrue(follow is RelationTransition.Changed)
        assertEquals(1, store.size())
        assertEquals(0.6f, store.get("书A")!!.progressRatio)
    }

    @Test
    fun `same state repeat is unchanged and does not duplicate`() {
        val store = MemoryBookRelationStore()
        BookRelationPolicy.transition(store, "书B", BookRelation.READING, 0.1f, now)
        val repeat = BookRelationPolicy.transition(store, "书B", BookRelation.READING, null, now + 1)
        assertTrue(repeat is RelationTransition.Unchanged)
        assertEquals(1, store.size())
    }

    @Test
    fun `write failure rolls back to previous state`() {
        // 桩内预置既有 READING 记录：模拟“库里已有上一态、本次写库失败”的真实回滚场景。
        val seeded = RelationAssignment("书C", BookRelation.READING, 0.3f, now)
        val failing = object : BookRelationStore {
            private var current: RelationAssignment? = seeded
            override fun get(bookKey: String): RelationAssignment? = current
            override fun put(
                bookKey: String,
                relation: BookRelation,
                progressRatio: Float?,
                now: Long,
            ): RelationAssignment {
                throw IllegalStateException("storage unavailable")
            }
            override fun remove(bookKey: String) { current = null }
        }
        BookRelationPolicy.transition(failing, "书C", BookRelation.READING, 0.3f, now)
        val result = BookRelationPolicy.transition(failing, "书C", BookRelation.FOLLOW_UP, null, now + 1)
        assertTrue(result is RelationTransition.RolledBack)
        val rolled = result as RelationTransition.RolledBack
        // 回滚口径：previous 保留既有 READING；attempted 为未落库的失败目标态；旧记录未被改动。
        assertEquals(BookRelation.READING, rolled.previous?.relation)
        assertEquals(BookRelation.FOLLOW_UP, rolled.attempted)
        assertEquals(BookRelation.READING, failing.get("书C")?.relation)
    }

    @Test
    fun `relation feedback labels are distinct`() {
        val labels = BookRelation.entries.map { it.feedbackLabel }.toSet()
        assertEquals(3, labels.size)
        assertTrue(labels.contains("已加入稍后再读"))
        assertTrue(labels.contains("已加入追更"))
        assertFalse(BookRelation.READING.feedbackLabel.isBlank())
    }
}
