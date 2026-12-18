package io.legado.app.core.feedback

import io.legado.app.core.feedback.NegativeFeedbackFlow.confirm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * NAV-NEG-01 推荐重排纯函数单测（纯 JVM，JUnit4）。
 * 断言锚点：负反馈后同类推荐下降/被过滤；撤销后回升；无关推荐不受影响；空输入不崩。
 */
class FeedbackRerankerTest {

    private val xuanhuan = RecommendItem(
        id = "a", title = "玄幻书", category = "玄幻", author = "甲", tags = setOf("修仙"), baseScore = 1.0,
    )
    private val dushi = RecommendItem(
        id = "b", title = "都市书", category = "都市", author = "乙", tags = setOf("职场"), baseScore = 0.9,
    )

    private fun feedback(
        category: String = "玄幻",
        author: String = "",
        tags: Set<String> = emptySet(),
        status: FeedbackStatus = FeedbackStatus.ACTIVE,
    ) = confirm(
        recordId = "fb-1",
        targetId = "a",
        targetTitle = "玄幻书",
        reason = FeedbackReason.NOT_INTERESTED,
        freeText = "",
        category = category,
        author = author,
        tags = tags,
        createdAtMs = 1_700_000_000_000L,
    ).copy(status = status)

    @Test
    fun matchedCategory_dropsBelowUnrelated() {
        val result = FeedbackReranker.rerank(listOf(xuanhuan, dushi), listOf(feedback()))
        assertEquals(listOf("b", "a"), result.map { it.id })
    }

    @Test
    fun filterPolicy_matchedItemsAreRemoved() {
        val result = FeedbackReranker.rerank(
            listOf(xuanhuan, dushi),
            listOf(feedback()),
            RerankPolicy(filterMatched = true),
        )
        assertEquals(listOf("b"), result.map { it.id })
    }

    @Test
    fun revokedFeedback_recoversBaselineOrder() {
        val result = FeedbackReranker.rerank(
            listOf(xuanhuan, dushi),
            listOf(feedback(status = FeedbackStatus.REVOKED)),
        )
        // 撤销后同类回升：原始分 1.0 > 0.9，次序回到基线。
        assertEquals(listOf("a", "b"), result.map { it.id })
    }

    @Test
    fun authorAndTagMatch_alsoDownrank() {
        val byAuthor = FeedbackReranker.rerank(
            listOf(xuanhuan, dushi),
            listOf(feedback(category = "", author = "甲")),
        )
        assertEquals(listOf("b", "a"), byAuthor.map { it.id })

        val byTag = FeedbackReranker.rerank(
            listOf(xuanhuan, dushi),
            listOf(feedback(category = "", tags = setOf("修仙"))),
        )
        assertEquals(listOf("b", "a"), byTag.map { it.id })
    }

    @Test
    fun unrelatedItems_keepOriginalOrderAndScore() {
        val result = FeedbackReranker.rerank(listOf(dushi), listOf(feedback()))
        assertEquals(listOf("b"), result.map { it.id })
        assertEquals(0.9, result.first().baseScore, 1e-9)
    }

    @Test
    fun emptyInput_doesNotCrash() {
        assertTrue(FeedbackReranker.rerank(emptyList(), emptyList()).isEmpty())
        val result = FeedbackReranker.rerank(listOf(xuanhuan, dushi), emptyList())
        assertEquals(listOf("a", "b"), result.map { it.id })
    }
}
