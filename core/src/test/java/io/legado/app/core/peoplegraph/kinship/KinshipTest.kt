package io.legado.app.core.peoplegraph.kinship

import io.legado.app.core.peoplegraph.kinship.KinEdge
import io.legado.app.core.peoplegraph.kinship.KinProcessor
import io.legado.app.core.peoplegraph.kinship.KinTermRule
import io.legado.app.core.peoplegraph.kinship.KinVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * kinship 包单测：称谓归一／亲等判定／互指合并／环路只记不抛。
 * 纯 JVM，只用 org.junit；不引 Android、协程、随机、系统钟。
 */
class KinshipTest {

    /** 夹具快捷构造边；缺省字段合法，各用例只覆盖本条关心的维度。 */
    private fun edge(
        id: String,
        from: String,
        to: String,
        term: String = "友人",
        book: String = "book-a",
        title: String = "ch-1",
        weight: Int = 1,
    ) = KinEdge(id, from, to, term, book, title, weight)

    /** 从 Reduced 取归约结论；其余结论直接断类型。 */
    private fun reducedOf(verdict: KinVerdict): KinVerdict.Reduced = when (verdict) {
        is KinVerdict.Reduced -> verdict
        else -> throw AssertionError("期望归约成功，实际：${verdict::class.simpleName}")
    }

    @Test
    fun `空入参落空态并带原因码`() {
        // 红点：空表走除空分支或崩，回执断言红。
        val verdict = KinProcessor.reduce(emptyList(), nowMs = 1000L)
        assertTrue(verdict is KinVerdict.Empty)
        assertTrue((verdict as KinVerdict.Empty).reason.contains(KinProcessor.EMPTY_NO_EDGE))
    }

    @Test
    fun `空白称谓落 Unacceptable 并列坏边`() {
        // 红点：空白称谓未拦，出参混入空称谓断言红。
        val verdict = KinProcessor.reduce(listOf(edge("e-1", "a", "b", term = "  ")), 1000L)
        assertTrue(verdict is KinVerdict.Unacceptable)
        assertEquals(listOf("e-1"), (verdict as KinVerdict.Unacceptable).badEdgeIds)
    }

    @Test
    fun `负权重落 Unacceptable`() {
        // 红点：负权重未兜底，归约权重累加断言红。
        val verdict = KinProcessor.reduce(listOf(edge("e-1", "a", "b", weight = -2)), 1000L)
        assertTrue(verdict is KinVerdict.Unacceptable)
        assertTrue((verdict as KinVerdict.Unacceptable).badEdgeIds.contains("e-1"))
    }

    @Test
    fun `异体称谓归一为标准称谓`() {
        // 红点：别名表漏项，归一称谓断言红。
        val verdict = reducedOf(KinProcessor.reduce(listOf(edge("e-1", "a", "b", term = "父亲")), 1000L))
        assertEquals(1, verdict.relations.size)
        assertEquals("父", verdict.relations.first().canonicalTerm)
    }

    @Test
    fun `亲等角色按标准称谓判定`() {
        // 红点：亲等表串线，角色断言红。
        assertEquals(KinTermRule.ROLE_ANCESTOR, KinTermRule.classify("父"))
        assertEquals(KinTermRule.ROLE_DESCENDANT, KinTermRule.classify("子"))
        assertEquals(KinTermRule.ROLE_SPOUSE, KinTermRule.classify("妻"))
        assertEquals(KinTermRule.ROLE_PEER, KinTermRule.classify("兄"))
    }

    @Test
    fun `未收录称谓回落原样且角色不详`() {
        // 红点：未收录称谓被硬猜亲等，角色断言红。
        assertEquals("同窗", KinTermRule.normalize("同窗"))
        assertEquals(KinTermRule.ROLE_UNKNOWN, KinTermRule.classify("同窗"))
        assertFalse(KinTermRule.isKnown("同窗"))
    }

    @Test
    fun `互指边合并为双向并累加权重`() {
        // 红点：互指未合并或双向标记反了，回执断言红。
        val verdict = reducedOf(
            KinProcessor.reduce(
                listOf(
                    edge("e-1", "a", "b", term = "父"),
                    edge("e-2", "b", "a", term = "子"),
                ),
                1000L,
            ),
        )
        assertEquals(1, verdict.relations.size)
        assertTrue(verdict.relations.first().bidirectional)
        assertEquals(2, verdict.relations.first().aggregatedWeight)
    }

    @Test
    fun `双向环只登记不抛回执含闭环`() {
        // 红点：环检抛异常或漏记，cycleCount／depth 断言红。
        val verdict = reducedOf(
            KinProcessor.reduce(
                listOf(
                    edge("e-1", "a", "b", term = "父"),
                    edge("e-2", "b", "a", term = "子"),
                ),
                1000L,
            ),
        )
        assertEquals(1, verdict.cycleCount)
        assertEquals(2, verdict.cycles.first().depth)
        assertEquals(1000L, verdict.cycles.first().nowMs)
    }

    @Test
    fun `自环登记为深度一闭环`() {
        // 红点：自环未识别或深度算错，回执断言红。
        val verdict = reducedOf(KinProcessor.reduce(listOf(edge("e-1", "a", "a", term = "父")), 2000L))
        assertEquals(1, verdict.cycleCount)
        assertEquals(1, verdict.cycles.first().depth)
    }

    @Test
    fun `有向重复边去重权重累加篇目并集`() {
        // 红点：去重键漏出处书目，重复边未并，篇目断言红。
        val verdict = reducedOf(
            KinProcessor.reduce(
                listOf(
                    edge("e-1", "a", "b", title = "ch-1"),
                    edge("e-2", "a", "b", title = "ch-2"),
                ),
                1000L,
            ),
        )
        val relation = verdict.relations.first()
        assertEquals(2, relation.aggregatedWeight)
        assertEquals(listOf("ch-1", "ch-2"), relation.sourceTitles)
    }

    @Test
    fun `归约结果按起终点称谓确定性排序`() {
        // 红点：排序键不稳，两次出参顺序漂移断言红。
        val verdict = reducedOf(
            KinProcessor.reduce(
                listOf(
                    edge("e-1", "b", "a", term = "同门"),
                    edge("e-2", "a", "c", term = "友人"),
                    edge("e-3", "a", "b", term = "师事"),
                ),
                1000L,
            ),
        )
        val ordered = verdict.relations.map { "${it.fromId}->${it.toId}:${it.canonicalTerm}" }
        // b->a 同门 与 a->b 师事 为互指对，按同族绿色兄弟「互指合并为双向并累加权重」口径折叠为
        // 一条双向边（先出现者作正向，反向称谓不回填）；折叠后按起终点称谓确定性排序。
        assertEquals(listOf("a->c:友人", "b->a:同门"), ordered)
    }

    @Test
    fun `空白 edgeId 坏边标识用占位符`() {
        // 红点：占位符口径缺失，坏边清单断言红。
        val verdict = KinProcessor.reduce(listOf(edge("", "a", "b")), 1000L)
        assertTrue(verdict is KinVerdict.Unacceptable)
        assertTrue((verdict as KinVerdict.Unacceptable).badEdgeIds.contains("<空白edgeId>"))
    }

    @Test
    fun `同输入两次归约逐字段一致`() {
        // 红点：内部顺序依赖哈希随机，两次出参漂移断言红。
        val edges = listOf(
            edge("e-1", "a", "b", book = "book-a", title = "ch-1"),
            edge("e-2", "b", "a", term = "子", book = "book-b", title = "ch-2"),
        )
        val first = reducedOf(KinProcessor.reduce(edges, 1000L))
        val second = reducedOf(KinProcessor.reduce(edges, 1000L))
        assertEquals(first.relations.map { it.fromId }, second.relations.map { it.fromId })
        assertEquals(first.cycleCount, second.cycleCount)
        assertEquals(first.relations.first().sourceBooks, second.relations.first().sourceBooks)
    }
}
