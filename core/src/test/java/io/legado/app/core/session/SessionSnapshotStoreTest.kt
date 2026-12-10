package io.legado.app.core.session

import io.legado.app.core.port.InMemoryPersistence
import io.legado.app.core.port.PersistenceCommit
import io.legado.app.core.session.ReadingSessionSnapshot.LayoutParams
import io.legado.app.core.session.ReadingSessionSnapshot.PageDirection
import io.legado.app.core.session.ReadingSessionSnapshot.PageOrientation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SessionSnapshotStore] 持久化消费者接线单测（纯 JVM，只用 org.junit）。
 *
 * 链路夹具：内存假实现 [InMemoryPersistence] 充当被注入端口；本件只断言「状态经端口
 * 落库 → 读回 → 解码」往返与乐观锁 / 历史列举口径，不锁生产持久化实现。每条用例标注
 * 「改坏哪条接线规则会让它红」。
 */
class SessionSnapshotStoreTest {

    /** 测试夹具：版式 18pt 竖排、行距 1.8、标准分页档。 */
    private fun layout() = LayoutParams(
        fontSize = 18f,
        orientation = PageOrientation.Vertical,
        lineSpacing = 1.8f,
        paginationTier = 1,
    )

    /** 测试夹具：书 book-001，第 2 章，偏移 340，向后翻，朗读进度 1200。 */
    private fun stateOf(bookId: String = "book-001", speech: Long = 1200L) =
        ReadingSessionSnapshot.SessionState(
            bookId = bookId,
            chapterIndex = 2,
            chapterOffset = 340,
            direction = PageDirection.Forward,
            layout = layout(),
            speechProgress = speech,
        )

    /**
     * 正常：保存后按书 id 读回，会话状态逐字段相等；编码 / 解码往返不丢字段。
     * 红点：落库键方案错位、快照串未走内核编解码，读回状态会红。
     */
    @Test
    fun `save then restore round trips session state`() {
        val store = SessionSnapshotStore(InMemoryPersistence())
        val state = stateOf()

        val saved = store.save(state)
        assertTrue(saved is PersistenceCommit.Committed)

        val restored = store.restore("book-001")
        assertTrue(restored is ReadingSessionSnapshot.DecodeOutcome.Decoded)
        assertEquals(state, (restored as ReadingSessionSnapshot.DecodeOutcome.Decoded).state)
    }

    /**
     * 乐观锁：首存版本 1；带正确期望版本覆盖成功版本 2；期望版本不符落冲突且整批回滚，
     * 读回仍是旧快照。红点：冲突覆盖了旧值，或版本号未递增，断言会红。
     */
    @Test
    fun `overwrite guards expected version and conflict rolls back`() {
        val persistence = InMemoryPersistence()
        val store = SessionSnapshotStore(persistence)

        val first = store.save(stateOf(speech = 1200L))
        assertTrue(first is PersistenceCommit.Committed)
        assertEquals(1L, (first as PersistenceCommit.Committed).newVersions["session/book-001"])

        val second = store.save(stateOf(speech = 1500L), expectedVersion = 1L)
        assertTrue(second is PersistenceCommit.Committed)
        assertEquals(2L, (second as PersistenceCommit.Committed).newVersions["session/book-001"])

        val stale = store.save(stateOf(speech = 1800L), expectedVersion = 1L)
        assertTrue(stale is PersistenceCommit.Conflict)

        val restored = store.restore("book-001") as ReadingSessionSnapshot.DecodeOutcome.Decoded
        assertEquals(1500L, restored.state.speechProgress)
    }

    /**
     * 边界：无快照的书 id 读回落 [ReadingSessionSnapshot.DecodeOutcome.EmptySnapshot]，
     * 不补默认状态、不返 null。红点：缺失键被造空状态兜底，断言会红。
     */
    @Test
    fun `restore missing book returns EmptySnapshot`() {
        val store = SessionSnapshotStore(InMemoryPersistence())
        val restored = store.restore("no-such-book")
        assertTrue(restored is ReadingSessionSnapshot.DecodeOutcome.EmptySnapshot)
    }

    /**
     * 历史列举：只列会话前缀下的快照键；其他持久化域前缀不串入；无快照返空表。
     * 红点：列举跨前缀串域，或无命中返 null，断言会红。
     */
    @Test
    fun `history lists only session prefix keys`() {
        val persistence = InMemoryPersistence()
        val store = SessionSnapshotStore(persistence)
        store.save(stateOf("book-001"))
        store.save(stateOf("book-002"))
        // 兄弟域键：不经本件写入，直接种进端口，验证前缀列举不串域。
        persistence.commit(
            listOf(io.legado.app.core.port.Mutation("review/queue", "[]")),
            emptyMap(),
        )

        assertEquals(listOf("session/book-001", "session/book-002"), store.history())
        assertTrue(store.history("review/").contains("review/queue"))
    }
}
