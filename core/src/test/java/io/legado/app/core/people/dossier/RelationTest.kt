package io.legado.app.core.people.dossier

import io.legado.app.core.people.dossier.relation.ReducedRelation
import io.legado.app.core.people.dossier.relation.RelationEdge
import io.legado.app.core.people.dossier.relation.RelationReducer
import io.legado.app.core.people.dossier.relation.RelationRule
import io.legado.app.core.people.dossier.relation.RelationVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [RelationReducer] 关系归约纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖：空入参空态；空白类型／负权重／空白标识拒绝；有向重复去重权重累加；
 * 互指合并双向并回填反向类型；跨书同关系按来源聚合；单向不合并；确定性排序；
 * 篇目并集；三方互不互指保留；同输入两次归约一致。
 */
class RelationTest {

    /** 夹具快捷构造边；缺省字段合法，各用例只覆盖本条关心的维度。 */
    private fun edge(
        id: String,
        from: String,
        to: String,
        type: String = "友人",
        book: String = "book-a",
        title: String = "ch-1",
        weight: Int = 1,
    ) = RelationEdge(id, from, to, type, book, title, weight)

    /** 从 Reduced 取归约结论；其余结论直接断类型。 */
    private fun reducedOf(verdict: RelationVerdict): RelationVerdict.Reduced = when (verdict) {
        is RelationVerdict.Reduced -> verdict
        else -> throw AssertionError("期望归约成功，实际：${verdict::class.simpleName}")
    }

    @Test
    fun `空入参落空态并带原因码`() {
        val verdict = RelationReducer.reduce(emptyList())
        assertTrue(verdict is RelationVerdict.Empty)
        assertTrue((verdict as RelationVerdict.Empty).reason.contains(RelationRule.EMPTY_NO_EDGE))
    }

    @Test
    fun `空白关系类型落 Unacceptable 并列坏边`() {
        val verdict = RelationReducer.reduce(listOf(edge("e-1", "a", "b", type = "  ")))
        assertTrue(verdict is RelationVerdict.Unacceptable)
        assertEquals(listOf("e-1"), (verdict as RelationVerdict.Unacceptable).badEdgeIds)
    }

    @Test
    fun `负权重落 Unacceptable`() {
        val verdict = RelationReducer.reduce(listOf(edge("e-1", "a", "b", weight = -1)))
        assertTrue(verdict is RelationVerdict.Unacceptable)
        assertTrue((verdict as RelationVerdict.Unacceptable).badEdgeIds.contains("e-1"))
    }

    @Test
    fun `有向重复边去重权重累加篇目并集`() {
        val verdict = reducedOf(
            RelationReducer.reduce(
                listOf(
                    edge("e-1", "a", "b", title = "ch-1"),
                    edge("e-2", "a", "b", title = "ch-2"),
                ),
            ),
        )
        assertEquals(1, verdict.relations.size)
        assertEquals(1, verdict.dedupedCount)
        val relation = verdict.relations.first()
        assertEquals(2, relation.aggregatedWeight)
        assertEquals(listOf("ch-1", "ch-2"), relation.sourceTitles)
    }

    @Test
    fun `互指边合并为双向并回填反向类型`() {
        val verdict = reducedOf(
            RelationReducer.reduce(
                listOf(
                    edge("e-1", "a", "b", type = "友人"),
                    edge("e-2", "b", "a", type = "知己"),
                ),
            ),
        )
        assertEquals(1, verdict.mergedPairs)
        assertEquals(1, verdict.relations.size)
        val relation = verdict.relations.first()
        assertTrue(relation.bidirectional)
        assertEquals("知己", relation.reverseType)
        assertEquals("友人", relation.relationType)
    }

    @Test
    fun `跨书同关系按来源聚合书目并集`() {
        val verdict = reducedOf(
            RelationReducer.reduce(
                listOf(
                    edge("e-1", "a", "b", book = "book-a"),
                    edge("e-2", "a", "b", book = "book-b"),
                ),
            ),
        )
        val relation = verdict.relations.first()
        assertEquals(listOf("book-a", "book-b"), relation.sourceBooks)
        assertEquals(2, relation.aggregatedWeight)
        assertEquals(0, verdict.mergedPairs)
    }

    @Test
    fun `单向边不合并反向类型为空`() {
        val verdict = reducedOf(RelationReducer.reduce(listOf(edge("e-1", "a", "b"))))
        val relation = verdict.relations.first()
        assertFalse(relation.bidirectional)
        assertNull(relation.reverseType)
    }

    @Test
    fun `归约结果按起点终点类型确定性排序`() {
        val verdict = reducedOf(
            RelationReducer.reduce(
                listOf(
                    edge("e-1", "b", "a", type = "同门"),
                    edge("e-2", "a", "c", type = "友人"),
                    edge("e-3", "a", "b", type = "师事"),
                ),
            ),
        )
        val ordered = verdict.relations.map { "${it.fromId}->${it.toId}:${it.relationType}" }
        // b->a 同门 与 a->b 师事 是一对互指边，主件第二遍合并为一条双向关系：先出现者 b->a 作正向，
        // 师事回填 reverseType，不再单列 a->b；故归约后只剩 a->c 友人 与 b->a 同门两条。
        assertEquals(listOf("a->c:友人", "b->a:同门"), ordered)
        val ba = verdict.relations.first { it.fromId == "b" && it.toId == "a" }
        assertTrue(ba.bidirectional)
        assertEquals("师事", ba.reverseType)
    }

    @Test
    fun `空白 edgeId 坏边标识用占位符`() {
        val verdict = RelationReducer.reduce(listOf(edge("", "a", "b")))
        assertTrue(verdict is RelationVerdict.Unacceptable)
        assertTrue((verdict as RelationVerdict.Unacceptable).badEdgeIds.contains("<空白edgeId>"))
    }

    @Test
    fun `跨书篇目清单并集保序去重`() {
        val verdict = reducedOf(
            RelationReducer.reduce(
                listOf(
                    edge("e-1", "a", "b", book = "book-a", title = "ch-1"),
                    edge("e-2", "a", "b", book = "book-b", title = "ch-1"),
                    edge("e-3", "a", "b", book = "book-b", title = "ch-3"),
                ),
            ),
        )
        assertEquals(listOf("ch-1", "ch-3"), verdict.relations.first().sourceTitles)
    }

    @Test
    fun `三条两条同键去重计数为一`() {
        val verdict = reducedOf(
            RelationReducer.reduce(
                listOf(
                    edge("e-1", "a", "b"),
                    edge("e-2", "a", "b"),
                    edge("e-3", "a", "c"),
                ),
            ),
        )
        assertEquals(1, verdict.dedupedCount)
        assertEquals(2, verdict.relations.size)
    }

    @Test
    fun `三方互不互指三条关系全部保留`() {
        val verdict = reducedOf(
            RelationReducer.reduce(
                listOf(
                    edge("e-1", "a", "b"),
                    edge("e-2", "b", "c"),
                    edge("e-3", "c", "a"),
                ),
            ),
        )
        assertEquals(3, verdict.relations.size)
        assertEquals(0, verdict.mergedPairs)
        assertTrue(verdict.relations.none { it.bidirectional })
    }

    @Test
    fun `同输入两次归约结论逐字段一致`() {
        val edges = listOf(
            edge("e-1", "a", "b", book = "book-a", title = "ch-1"),
            edge("e-2", "b", "a", type = "知己", book = "book-b", title = "ch-2"),
            edge("e-3", "a", "b", book = "book-b", title = "ch-3"),
        )
        val first = reducedOf(RelationReducer.reduce(edges))
        val second = reducedOf(RelationReducer.reduce(edges))
        assertEquals(first.relations.map(ReducedRelation::fromId), second.relations.map(ReducedRelation::fromId))
        assertEquals(first.relations.map(ReducedRelation::sourceBooks), second.relations.map(ReducedRelation::sourceBooks))
        assertEquals(first.dedupedCount, second.dedupedCount)
        assertEquals(first.mergedPairs, second.mergedPairs)
    }
}
