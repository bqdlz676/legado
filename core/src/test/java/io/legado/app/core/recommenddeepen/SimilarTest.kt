package io.legado.app.core.recommenddeepen

import io.legado.app.core.recommenddeepen.similar.SimilarItem
import io.legado.app.core.recommenddeepen.similar.SimilarMark
import io.legado.app.core.recommenddeepen.similar.SimilarMatcher
import io.legado.app.core.recommenddeepen.similar.SimilarVector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * recommenddeepen/similar 单测（纯 JVM，只用 org.junit）。
 * 覆盖：标签加权余弦正例 / 无交集 / 全 0 不除零、权重归一与非正丢弃、
 * 缺标签降级作者 + 分类三档重合、双空字段不误判、区间钳制。
 */
class SimilarTest {

    private fun item(
        id: String,
        author: String = "",
        category: String = "",
        tags: Map<String, Double> = emptyMap(),
    ) = SimilarItem(id = id, author = author, category = category, tagWeights = tags)

    // ---- 标签加权余弦 ----

    @Test
    fun `同标签同权重余弦为一`() {
        val a = item("a", tags = mapOf("武侠" to 2.0, "长篇" to 1.0))
        val b = item("b", tags = mapOf("武侠" to 2.0, "长篇" to 1.0))
        val outcome = SimilarMatcher.compare(a, b)
        assertEquals(SimilarMark.TAG_COSINE, outcome.mark)
        assertEquals(1.0, outcome.score, 1e-9)
        assertEquals(2, outcome.sharedTags)
    }

    @Test
    fun `部分共享标签余弦介于零一之间`() {
        val a = item("a", tags = mapOf("武侠" to 1.0, "短篇" to 1.0))
        val b = item("b", tags = mapOf("武侠" to 1.0, "科幻" to 1.0))
        val outcome = SimilarMatcher.compare(a, b)
        assertEquals(SimilarMark.TAG_COSINE, outcome.mark)
        assertTrue(outcome.score > 0.0)
        assertTrue(outcome.score < 1.0)
        assertEquals(1, outcome.sharedTags)
    }

    @Test
    fun `标签无交集余弦为零`() {
        val a = item("a", tags = mapOf("武侠" to 1.0))
        val b = item("b", tags = mapOf("科幻" to 1.0))
        val outcome = SimilarMatcher.compare(a, b)
        assertEquals(0.0, outcome.score, 1e-9)
        assertEquals(0, outcome.sharedTags)
        assertTrue(outcome.note.contains("无交集"))
    }

    @Test
    fun `全零权重向量余弦不除零`() {
        val empty = SimilarVector.normalize(emptyMap())
        val zero = SimilarVector.normalize(mapOf("武侠" to 0.0, "短篇" to -3.0))
        assertEquals(0.0, SimilarVector.cosine(empty, zero), 1e-9)
        assertTrue(zero.isEmpty())
    }

    // ---- 权重归一 ----

    @Test
    fun `归一后权重占比和为一`() {
        val norm = SimilarVector.normalize(mapOf("武侠" to 2.0, "长篇" to 2.0))
        assertEquals(0.5, norm.getValue("武侠"), 1e-9)
        assertEquals(0.5, norm.getValue("长篇"), 1e-9)
        assertEquals(1.0, norm.values.sum(), 1e-9)
    }

    @Test
    fun `归一丢弃非正权重`() {
        val norm = SimilarVector.normalize(mapOf("武侠" to 3.0, "短篇" to 0.0, "科幻" to -1.0))
        assertEquals(1, norm.size)
        assertTrue(norm.containsKey("武侠"))
        assertTrue(!norm.containsKey("短篇"))
        assertTrue(!norm.containsKey("科幻"))
    }

    @Test
    fun `空原始表归一返空表`() {
        assertTrue(SimilarVector.normalize(emptyMap()).isEmpty())
    }

    // ---- 缺标签降级档案匹配 ----

    @Test
    fun `双侧缺标签作者分类双重合`() {
        val a = item("a", author = "金庸", category = "武侠")
        val b = item("b", author = "金庸", category = "武侠")
        val outcome = SimilarMatcher.compare(a, b)
        assertEquals(SimilarMark.FALLBACK_PROFILE, outcome.mark)
        assertEquals(0.9, outcome.score, 1e-9)
        assertEquals(0, outcome.sharedTags)
    }

    @Test
    fun `降级仅作者重合得六分`() {
        val a = item("a", author = "金庸", category = "武侠")
        val b = item("b", author = "金庸", category = "科幻")
        val outcome = SimilarMatcher.compare(a, b)
        assertEquals(SimilarMark.FALLBACK_PROFILE, outcome.mark)
        assertEquals(0.6, outcome.score, 1e-9)
    }

    @Test
    fun `降级仅分类重合得三分`() {
        val a = item("a", author = "金庸", category = "武侠")
        val b = item("b", author = "古龙", category = "武侠")
        val outcome = SimilarMatcher.compare(a, b)
        assertEquals(SimilarMark.FALLBACK_PROFILE, outcome.mark)
        assertEquals(0.3, outcome.score, 1e-9)
    }

    @Test
    fun `降级双侧档案无重合判无信号`() {
        val a = item("a", author = "金庸", category = "武侠")
        val b = item("b", author = "古龙", category = "科幻")
        val outcome = SimilarMatcher.compare(a, b)
        assertEquals(SimilarMark.NO_SIGNAL, outcome.mark)
        assertEquals(0.0, outcome.score, 1e-9)
    }

    @Test
    fun `一侧有标签一侧缺标签走降级`() {
        val a = item("a", author = "金庸", category = "武侠", tags = mapOf("长篇" to 1.0))
        val b = item("b", author = "金庸", category = "武侠")
        val outcome = SimilarMatcher.compare(a, b)
        assertEquals(SimilarMark.FALLBACK_PROFILE, outcome.mark)
        assertEquals(0.9, outcome.score, 1e-9)
        assertTrue(outcome.note.contains("缺标签"))
    }

    @Test
    fun `双空档案字段不误判相等`() {
        val a = item("a", author = "", category = "")
        val b = item("b", author = "", category = "")
        val outcome = SimilarMatcher.compare(a, b)
        assertEquals(SimilarMark.NO_SIGNAL, outcome.mark)
        assertEquals(0.0, outcome.score, 1e-9)
    }

    @Test
    fun `相似度分数恒落零一区间`() {
        val a = item("a", tags = mapOf("武侠" to 1.0))
        val b = item("b", tags = mapOf("武侠" to 1.0))
        val outcome = SimilarMatcher.compare(a, b)
        assertTrue(outcome.score >= 0.0)
        assertTrue(outcome.score <= 1.0)
    }
}
