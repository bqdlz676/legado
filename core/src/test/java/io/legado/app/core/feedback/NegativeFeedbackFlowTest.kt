package io.legado.app.core.feedback

import io.legado.app.core.feedback.NegativeFeedbackFlow.advance
import io.legado.app.core.feedback.NegativeFeedbackFlow.confirm
import io.legado.app.core.feedback.NegativeFeedbackFlow.normalizeReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * NAV-NEG-01 三件套状态机与记录组装单测（纯 JVM，JUnit4）。
 * 断言锚点：§6.6「不再推荐→选择原因→将减少类似推荐」并明确生效范围；空/未知原因回落「其他」。
 */
class NegativeFeedbackFlowTest {

    private fun buildRecord(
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
    fun start_isNoLongerRecommend_andAdvancesThroughThreeSteps() {
        var step = NegativeFeedbackFlow.start()
        assertEquals(FeedbackStep.NO_LONGER_RECOMMEND, step)
        step = advance(step)
        assertEquals(FeedbackStep.SELECT_REASON, step)
        step = advance(step)
        assertEquals(FeedbackStep.CONFIRM_EFFECT, step)
        // 终态保持：不回退、不跳步。
        step = advance(step)
        assertEquals(FeedbackStep.CONFIRM_EFFECT, step)
    }

    @Test
    fun confirm_producesRecordWithEffectCopyAndCompleteScope() {
        val record = buildRecord()
        assertEquals(NegativeFeedbackFlow.EFFECT_COPY, record.effectCopy)
        assertTrue(record.effectScope.isComplete)
        assertTrue(record.effectScope.affectedSlots.isNotEmpty())
        assertTrue(record.effectScope.affectedCategories.contains("玄幻"))
        // 生效范围必须明示不影响搜索与书架/已购。
        assertTrue(record.effectScope.unaffectedExplanation.contains("搜索"))
        assertTrue(record.effectScope.unaffectedExplanation.contains("书架"))
    }

    @Test
    fun normalizeReason_blankOrNull_fallsBackToOther() {
        assertEquals(FeedbackReason.OTHER, normalizeReason(null))
        assertEquals(FeedbackReason.OTHER, normalizeReason(""))
        assertEquals(FeedbackReason.OTHER, normalizeReason("   "))
    }

    @Test
    fun normalizeReason_unknownLabel_fallsBackToOther() {
        assertEquals(FeedbackReason.OTHER, normalizeReason("不存在的原因"))
    }

    @Test
    fun normalizeReason_knownLabelOrName_resolves() {
        assertEquals(FeedbackReason.NOT_INTERESTED, normalizeReason("不感兴趣"))
        assertEquals(FeedbackReason.ALREADY_READ, normalizeReason("已读过"))
        assertEquals(FeedbackReason.DISLIKE_TYPE, normalizeReason("NOT_INTERESTED".lowercase()))
        assertEquals(FeedbackReason.POOR_QUALITY, normalizeReason("质量差"))
    }

    @Test
    fun defaultScope_blankCategory_fallsBackToUnclassifiedWithoutCrash() {
        val scope = NegativeFeedbackFlow.defaultScope("   ")
        assertTrue(scope.isComplete)
        assertTrue(scope.affectedCategories.contains("未分类"))
        assertFalse(scope.affectedSlots.isEmpty())
    }

    @Test
    fun confirm_categoryWhitespace_isTrimmedInRecordAndScope() {
        val record = buildRecord(category = "  玄幻 ")
        // 记录字段与生效范围必须共用同一裁白口径，两边都不残留首尾空白。
        assertEquals("玄幻", record.category)
        assertTrue(record.effectScope.affectedCategories.contains("玄幻"))
        assertFalse(record.effectScope.affectedCategories.contains("  玄幻 "))
    }

    @Test
    fun confirm_blankCategory_recordBlankAndScopeFallsBackToUnclassified() {
        val record = buildRecord(category = "   ")
        assertEquals("", record.category)
        assertTrue(record.effectScope.affectedCategories.contains("未分类"))
    }
}
