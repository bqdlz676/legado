package io.legado.app.core.feedback

import io.legado.app.core.feedback.NegativeFeedbackFlow.confirm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * NAV-NEG-01 反馈存储单测（纯 JVM，JUnit4）。
 * 断言锚点：反馈可查看/撤销；重复提交幂等不叠加权重（防越点越推）；保存失败 kill switch 提示重试、
 * 不丢已选原因、原推荐列表不变。
 */
class FeedbackStoreTest {

    private fun record(
        recordId: String = "fb-1",
        targetId: String = "book-1",
        category: String = "玄幻",
        reason: FeedbackReason = FeedbackReason.NOT_INTERESTED,
    ) = confirm(
        recordId = recordId,
        targetId = targetId,
        targetTitle = "某书",
        reason = reason,
        freeText = "",
        category = category,
        author = "作者甲",
        tags = setOf("修仙"),
        createdAtMs = 1_700_000_000_000L,
    )

    @Test
    fun saveSuccess_thenList_returnsRecord() {
        val store = InMemoryFeedbackStore()
        val result = store.save(record())
        assertTrue(result is SaveResult.Success)
        assertEquals(1, store.list().size)
        assertEquals("book-1", store.list().first().targetId)
    }

    @Test
    fun duplicateSave_isIdempotent_noWeightStack() {
        val store = InMemoryFeedbackStore()
        store.save(record(recordId = "fb-1", targetId = "book-1"))
        val second = store.save(record(recordId = "fb-2", targetId = "book-1"))
        // 同目标+原因+类别重复提交：复用旧记录，不新增条目、不叠加。
        assertTrue(second is SaveResult.Success)
        assertEquals(1, store.list().size)
        assertEquals("fb-1", (second as SaveResult.Success).record.id)
    }

    @Test
    fun differentReason_sameTarget_isSeparateFeedback() {
        val store = InMemoryFeedbackStore()
        store.save(record(recordId = "fb-1", reason = FeedbackReason.NOT_INTERESTED))
        store.save(record(recordId = "fb-2", reason = FeedbackReason.POOR_QUALITY))
        assertEquals(2, store.list().size)
    }

    @Test
    fun undo_marksRevoked_andNotFoundForUnknown() {
        val store = InMemoryFeedbackStore()
        store.save(record(recordId = "fb-1"))
        val undo = store.undo("fb-1")
        assertTrue(undo is UndoResult.Undone)
        assertEquals(FeedbackStatus.REVOKED, (undo as UndoResult.Undone).record.status)
        assertEquals(FeedbackStatus.REVOKED, store.get("fb-1")?.status)

        val missing = store.undo("fb-999")
        assertTrue(missing is UndoResult.NotFound)
    }

    @Test
    fun saveFailure_preservesReason_andLeavesListUnchanged() {
        val failing = FeedbackPersistence { PersistOutcome.FAILED }
        val store = InMemoryFeedbackStore(failing)
        val pending = record(reason = FeedbackReason.DISLIKE_TYPE)
        val result = store.save(pending)

        assertTrue(result is SaveResult.Failure)
        val failure = result as SaveResult.Failure
        assertTrue(failure.text.retryable)
        assertTrue(failure.text.isThreeElementComplete)
        assertTrue(failure.text.nextAction.contains("重试"))
        // 已选原因不丢：待提交记录原样带回。
        assertEquals(FeedbackReason.DISLIKE_TYPE, failure.pendingRecord.reason)
        // 原推荐列表不变：失败记录不落库。
        assertTrue(store.list().isEmpty())
    }

    @Test
    fun get_returnsSavedRecord_byIdTrimmed() {
        val store = InMemoryFeedbackStore()
        store.save(record(recordId = "fb-1"))
        assertEquals("book-1", store.get(" fb-1 ")?.targetId)
        assertNull(store.get("fb-2"))
    }
}
