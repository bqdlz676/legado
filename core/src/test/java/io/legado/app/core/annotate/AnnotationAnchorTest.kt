package io.legado.app.core.annotate

import io.legado.app.core.annotate.AnnotationAnchor.AnchorOutcome.Ambiguous
import io.legado.app.core.annotate.AnnotationAnchor.AnchorOutcome.Anchored
import io.legado.app.core.annotate.AnnotationAnchor.AnchorOutcome.InsufficientData
import io.legado.app.core.annotate.AnnotationAnchor.AnchorOutcome.Orphaned
import io.legado.app.core.annotate.AnnotationAnchor.AnchorOutcome.Reanchored
import io.legado.app.core.annotate.AnnotationAnchor.AnnotationRecord
import io.legado.app.core.annotate.AnnotationAnchor.AnchorStrategy
import io.legado.app.core.annotate.AnnotationAnchor.ChapterBody
import io.legado.app.core.annotate.AnnotationAnchor.TextRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [AnnotationAnchor] 批注锚点与文本变动重锚单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：精确区间 → 片段 / 指纹唯一 → 多命中就近消歧；歧义列候选不猜、
 * 孤儿保留原值、数据不足给原因。每条用例标注「改坏哪条生产规则会让它红」。
 */
class AnnotationAnchorTest {

    /** 夹具正文：片段「松风入耳来」位于 [10, 15)，前文「溪水绕村流」、后文「暮色满山头」。 */
    private val bodyA = "山行见远路溪水绕村流松风入耳来暮色满山头"

    /** 夹具快捷构造章节列表。 */
    private fun chapters(vararg bodies: String): List<ChapterBody> =
        bodies.mapIndexed { index, body -> ChapterBody(chapterIndex = index, body = body) }

    /** 夹具快捷构造批注记录；线索缺省给 A 的前后文，便于逐级用例拼装。 */
    private fun record(
        chapterIndex: Int = 0,
        range: TextRange = TextRange(10, 15),
        excerpt: String = "松风入耳来",
        before: String = "溪水绕村流",
        after: String = "暮色满山头",
    ): AnnotationRecord = AnnotationRecord(
        chapterIndex = chapterIndex,
        oldRange = range,
        excerpt = excerpt,
        contextBefore = before,
        contextAfter = after,
    )

    @Test
    fun `原文未变时精确区间钉回`() {
        // 红点：原位命中被判成重锚、区间取错、或口径标错，strategy / range 断言会红。
        val outcome = AnnotationAnchor.relocate(record(), chapters(bodyA))
        val anchored = outcome as Anchored
        assertEquals(TextRange(10, 15), anchored.range)
        assertEquals(AnchorStrategy.ExactRange, anchored.strategy)
    }

    @Test
    fun `原文前缀插入后片段唯一命中重锚`() {
        // 红点：平移后仍走精确区间、或唯一命中被退成歧义，strategy / 落点断言会红。
        val shifted = "开篇序" + bodyA
        val outcome = AnnotationAnchor.relocate(record(), chapters(shifted))
        val reanchored = outcome as Reanchored
        assertEquals(TextRange(13, 18), reanchored.range)
        assertEquals(TextRange(10, 15), reanchored.oldRange)
        assertEquals(AnchorStrategy.ExcerptExact, reanchored.strategy)
    }

    @Test
    fun `原片段被删除后落孤儿保留原因`() {
        // 红点：片段已删仍给落点、或落数据不足而非孤儿，类型与原因断言会红。
        val revised = "山行见远路溪水绕村流竹影扫阶前暮色满山头"
        val outcome = AnnotationAnchor.relocate(record(), chapters(revised))
        val orphaned = outcome as Orphaned
        assertTrue(orphaned.reason.contains("松风入耳来"))
        assertTrue(orphaned.reason.contains("人工找回"))
    }

    @Test
    fun `前后文指纹组合唯一命中`() {
        // 红点：指纹未过滤掉重复首现、或唯一命中口径标成片段级，strategy / 落点断言会红。
        val repeated = "松风入耳来又逢松风入耳来"
        val outcome = AnnotationAnchor.relocate(
            record(before = "又逢", after = ""),
            chapters(repeated),
        )
        val reanchored = outcome as Reanchored
        assertEquals(TextRange(7, 12), reanchored.range)
        assertEquals(AnchorStrategy.ContextUnique, reanchored.strategy)
    }

    @Test
    fun `指纹多命中取同章最邻近候选`() {
        // 红点：就近选错方向、或就近口径标成唯一命中，strategy / 落点断言会红。
        val body = "同前松风入耳来同后同前松风入耳来同后"
        val outcome = AnnotationAnchor.relocate(
            record(before = "同前", after = "同后"),
            chapters(body),
        )
        val reanchored = outcome as Reanchored
        assertEquals(TextRange(11, 16), reanchored.range)
        assertEquals(AnchorStrategy.ContextNearest, reanchored.strategy)
    }

    @Test
    fun `批注区间倒置拒绝并落数据不足`() {
        // 红点：倒置区间被当成合法记录去扫正文，类型断言会红。
        val outcome = AnnotationAnchor.relocate(
            record(range = TextRange(5, 2)),
            chapters(bodyA),
        )
        val insufficient = outcome as InsufficientData
        assertTrue(insufficient.reason.contains("倒置"))
    }

    @Test
    fun `空正文拒绝并落数据不足`() {
        // 红点：全空正文仍尝试子串匹配，类型断言会红。
        val outcome = AnnotationAnchor.relocate(record(), chapters(""))
        assertTrue(outcome is InsufficientData)
    }

    @Test
    fun `指纹长度为零且片段未命中落数据不足`() {
        // 红点：无指纹线索时被误判成孤儿，类型断言会红。
        val outcome = AnnotationAnchor.relocate(
            record(before = "", after = ""),
            chapters("另一番完全不同的文字内容"),
        )
        val insufficient = outcome as InsufficientData
        assertTrue(insufficient.reason.contains("指纹长度 0"))
    }

    @Test
    fun `片段重复三处无法消歧列全部候选`() {
        // 红点：重复子串被猜了一个落点、或候选计数漏条，类型 / 候选数断言会红。
        val outcome = AnnotationAnchor.relocate(
            record(before = "", after = ""),
            chapters("松风入耳来", "松风入耳来", "松风入耳来"),
        )
        val ambiguous = outcome as Ambiguous
        assertEquals(3, ambiguous.candidates.size)
    }

    @Test
    fun `换版本后片段保留在新正文重锚`() {
        // 红点：版本换源后旧区间被沿用、或落点取不到新位置，range / oldRange 断言会红。
        val newVersion = "云影压柴门松风入耳来炊烟起村路"
        val outcome = AnnotationAnchor.relocate(record(), chapters(newVersion))
        val reanchored = outcome as Reanchored
        assertEquals(TextRange(5, 10), reanchored.range)
        assertEquals(TextRange(10, 15), reanchored.oldRange)
    }

    @Test
    fun `批注落在章末边界不越界`() {
        // 红点：章末切片取后文时下标越界、或边界片段未命中，类型 / 落点断言会红。
        val body = "前置文句松风入耳来"
        val outcome = AnnotationAnchor.relocate(
            record(range = TextRange(4, 9), after = ""),
            chapters(body),
        )
        val anchored = outcome as Anchored
        assertEquals(TextRange(4, 9), anchored.range)
    }

    @Test
    fun `同输入两次锚定结果确定一致`() {
        // 红点：扫描顺序 / 就近排序不稳定导致两次结果不等，相等断言会红。
        val first = AnnotationAnchor.relocate(record(), chapters(bodyA))
        val second = AnnotationAnchor.relocate(record(), chapters(bodyA))
        assertEquals(first, second)
    }

    @Test
    fun `前缀插入后重锚偏移单调非减`() {
        // 红点：平移计算把新起点算到旧起点之前（回退位移），单调性断言会红。
        val shifted = "新篇序跋" + bodyA
        val outcome = AnnotationAnchor.relocate(record(), chapters(shifted))
        val reanchored = outcome as Reanchored
        assertTrue(reanchored.range.start >= reanchored.oldRange.start)
    }

    @Test
    fun `指纹两命中等距并列落歧义`() {
        // 红点：等距并列被硬选一个落点，类型 / 候选数断言会红。
        val body = "X风入耳X风入耳X"
        val outcome = AnnotationAnchor.relocate(
            record(
                range = TextRange(3, 6),
                excerpt = "风入耳",
                before = "X",
                after = "X",
            ),
            chapters(body),
        )
        val ambiguous = outcome as Ambiguous
        assertEquals(2, ambiguous.candidates.size)
    }

    @Test
    fun `抓取记录时前后文指纹按边界截断`() {
        // 红点：切片越界、或前后文取值方向取反，字段断言会红。
        val body = "abc松风入耳来def"
        val captured = AnnotationAnchor.capture(
            body = body,
            chapterIndex = 0,
            range = TextRange(3, 8),
            contextLength = 2,
        )
        assertEquals("松风入耳来", captured.excerpt)
        assertEquals("bc", captured.contextBefore)
        assertEquals("de", captured.contextAfter)
    }

    @Test
    fun `excerpt shorter than minimum length insufficient`() {
        val outcome = AnnotationAnchor.relocate(
            record(excerpt = "松"),
            chapters(bodyA),
        )
        assertTrue(outcome is InsufficientData)
    }

    @Test
    fun `empty chapter list insufficient`() {
        val outcome = AnnotationAnchor.relocate(record(), chapters())
        assertTrue(outcome is InsufficientData)
    }
}
