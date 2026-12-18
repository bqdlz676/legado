package io.legado.app.core.feedback

import io.legado.app.core.feedback.NegativeFeedbackFlow.confirm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * NAV-NEG-01 公开书评隔离单测（纯 JVM，JUnit4）。
 * 断言锚点：反馈字段不进入公开书评 DTO/序列化；公开书评无负反馈痕迹。
 */
class PublicReviewProjectorTest {

    private fun internalFeedback() = confirm(
        recordId = "fb-1",
        targetId = "book-1",
        targetTitle = "被反馈的书",
        reason = FeedbackReason.NOT_INTERESTED,
        freeText = "不想再看到",
        category = "玄幻",
        author = "作者甲",
        tags = setOf("修仙"),
        createdAtMs = 1_700_000_000_000L,
    )

    private fun source(withFeedback: Boolean) = ReviewSource(
        rating = 4,
        body = "正文内容",
        time = 1_700_000_000_000L,
        author = "内部作者标识",
        feedback = if (withFeedback) internalFeedback() else null,
    )

    @Test
    fun project_copiesOnlyWhitelistFields() {
        val dto = PublicReviewProjector.project(source(withFeedback = true))
        assertEquals(4, dto.rating)
        assertEquals("正文内容", dto.body)
        assertEquals(1_700_000_000_000L, dto.time)
        assertEquals(listOf("rating", "body", "time"), PublicReviewDto.WHITELIST)
    }

    @Test
    fun serialize_containsWhitelistKeys_only() {
        val dto = PublicReviewProjector.project(source(withFeedback = false))
        val json = PublicReviewProjector.serialize(dto)
        assertTrue(json.contains("\"rating\""))
        assertTrue(json.contains("\"body\""))
        assertTrue(json.contains("\"time\""))
        assertFalse(json.contains("feedback"))
        assertFalse(json.contains("reason"))
        assertFalse(json.contains("author"))
    }

    @Test
    fun sourceWithFeedback_publicDtoHasNoFeedbackTrace() {
        val dto = PublicReviewProjector.project(source(withFeedback = true))
        val json = PublicReviewProjector.serialize(dto)
        // 反馈原因、自由文本、目标标题、内部作者标识一律不得出现在公开序列化里。
        assertFalse(json.contains("不感兴趣"))
        assertFalse(json.contains("不想再看到"))
        assertFalse(json.contains("被反馈的书"))
        assertFalse(json.contains("作者甲"))
        assertFalse(json.contains("内部作者标识"))
    }

    @Test
    fun serialize_writesExactlyWhitelistKeys_withWhitelistAsSource() {
        val dto = PublicReviewProjector.project(source(withFeedback = false))
        val json = PublicReviewProjector.serialize(dto)
        // 写出的键集合必须恰好等于白名单：不多写一个非白名单键，也不漏掉白名单键。
        val written = PublicReviewDto.WHITELIST.filter { json.contains("\"$it\"") }.toSet()
        assertEquals(PublicReviewDto.WHITELIST.toSet(), written)
        // 三字段次序与值保持既定公开契约。
        assertEquals(
            "{\"rating\":4,\"body\":\"正文内容\",\"time\":1700000000000}",
            json,
        )
    }
}
