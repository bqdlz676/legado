package io.legado.app.ui.association

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 人物关系变更时间线归约器单测：单条 / 多条追加、时刻倒退（跨基线与批内）拒绝、深度满淘汰、
 * 淘汰数回报、回滚到中间时刻 / 最末时刻撤销 0 / 不存在时刻拒绝、三条回滚两条、空白边 id 拒绝、
 * 单批超上限拒绝、幂等、新增删除改标签混合、时间跨度回报、大样本抽样、确定序、同刻批量、
 * 拒绝态保留前快照、回滚后追加校验基线。
 *
 * 纯 JVM，不引平台 / 视图类型；断言既断状态类型，也断深度、跨度、淘汰数、撤销数、时刻序列
 * 与原因码。
 */
class RelationTimelineMachineTest {

    private fun change(
        id: String,
        moment: Long,
        action: RelationChangeAction = RelationChangeAction.Added,
    ): RelationChange = RelationChange(edgeId = id, action = action, moment = moment)

    /** 按单批上限分块喂入一串变更，返回归约后的末态；空串原样返回初始态。 */
    private fun feed(
        state: RelationTimelineState,
        changes: List<RelationChange>,
    ): RelationTimelineState {
        var current = state
        for (chunk in changes.chunked(RelationTimelineLimits.MAX_BATCH)) {
            current = RelationTimelineMachine.appendBatch(current, chunk)
        }
        return current
    }

    private fun recorded(state: RelationTimelineState): RelationTimelineState.Recorded =
        state as RelationTimelineState.Recorded

    private fun rolledBack(state: RelationTimelineState): RelationTimelineState.RolledBack =
        state as RelationTimelineState.RolledBack

    private fun rejected(state: RelationTimelineState): RelationTimelineState.Rejected =
        state as RelationTimelineState.Rejected

    // ── 追加主路径 ──

    @Test
    fun `单条追加落已记录并回带边身份与时刻`() {
        val state = RelationTimelineMachine.append(
            RelationTimelineMachine.initial(),
            change("edge-a", moment = 10L),
        )

        val rec = recorded(state)
        assertEquals(1, rec.depth)
        assertEquals(0L, rec.span)
        assertEquals(0, rec.evictedThisTurn)
        assertEquals("edge-a", rec.changes.first().edgeId)
        assertEquals(10L, rec.changes.first().moment)
    }

    @Test
    fun `多条按清单次序追加时刻非递减`() {
        val batch = listOf(
            change("e1", 10L),
            change("e2", 20L),
            change("e3", 30L),
        )

        val state = RelationTimelineMachine.appendBatch(
            RelationTimelineMachine.initial(), batch,
        )

        val rec = recorded(state)
        assertEquals(3, rec.depth)
        assertEquals(listOf("e1", "e2", "e3"), rec.changes.map { it.edgeId })
        assertEquals(listOf(10L, 20L, 30L), rec.changes.map { it.moment })
    }

    @Test
    fun `新增与删除混合动作各自留存`() {
        val batch = listOf(
            change("e1", 10L, RelationChangeAction.Added),
            change("e2", 20L, RelationChangeAction.Removed),
        )

        val state = RelationTimelineMachine.appendBatch(
            RelationTimelineMachine.initial(), batch,
        )

        val changes = recorded(state).changes
        assertTrue(changes[0].action is RelationChangeAction.Added)
        assertTrue(changes[1].action is RelationChangeAction.Removed)
    }

    @Test
    fun `改标签动作携带旧新标签原样留存`() {
        val relabel = RelationChangeAction.Relabeled(oldLabel = "兄", newLabel = "弟")
        val state = RelationTimelineMachine.append(
            RelationTimelineMachine.initial(),
            change("e1", 10L, relabel),
        )

        val action = recorded(state).changes.first().action as RelationChangeAction.Relabeled
        assertEquals("兄", action.oldLabel)
        assertEquals("弟", action.newLabel)
    }

    @Test
    fun `同一时刻批量追加允许且保持清单次序`() {
        val batch = listOf(change("e1", 7L), change("e2", 7L), change("e3", 7L))

        val state = RelationTimelineMachine.appendBatch(
            RelationTimelineMachine.initial(), batch,
        )

        assertEquals(
            listOf("e1", "e2", "e3"),
            recorded(state).changes.map { it.edgeId },
        )
    }

    // ── 拒绝分支：追加 ──

    @Test
    fun `时刻早于基线被拒绝为时刻倒退`() {
        val seeded = RelationTimelineMachine.append(
            RelationTimelineMachine.initial(), change("e1", 10L),
        )

        val state = RelationTimelineMachine.append(seeded, change("e2", 9L))

        val rej = rejected(state)
        assertEquals(RelationTimelineRejectReason.MOMENT_REGRESSION, rej.reason)
        assertEquals(1, rej.stateBefore!!.snapshot.size)
    }

    @Test
    fun `批内时刻回落被拒绝为时刻倒退`() {
        val batch = listOf(change("e1", 10L), change("e2", 3L))

        val state = RelationTimelineMachine.appendBatch(
            RelationTimelineMachine.initial(), batch,
        )

        assertEquals(
            RelationTimelineRejectReason.MOMENT_REGRESSION,
            rejected(state).reason,
        )
    }

    @Test
    fun `边 id 空白被拒绝且不生成空身份记录`() {
        val state = RelationTimelineMachine.append(
            RelationTimelineMachine.initial(), change("   ", 10L),
        )

        val rej = rejected(state)
        assertEquals(RelationTimelineRejectReason.BLANK_EDGE_ID, rej.reason)
        assertTrue(rej.detail.contains("空白"))
        assertTrue(rej.stateBefore!!.snapshot.isEmpty())
    }

    @Test
    fun `单批超上限整批拒绝不落半批`() {
        val oversized = (1..RelationTimelineLimits.MAX_BATCH + 1).map {
            change("e$it", it.toLong())
        }

        val state = RelationTimelineMachine.appendBatch(
            RelationTimelineMachine.initial(), oversized,
        )

        val rej = rejected(state)
        assertEquals(RelationTimelineRejectReason.BATCH_EXCEEDED, rej.reason)
        assertTrue(rej.stateBefore!!.snapshot.isEmpty())
    }

    @Test
    fun `拒绝态保留前快照改输入后可重试`() {
        val seeded = RelationTimelineMachine.append(
            RelationTimelineMachine.initial(), change("e1", 10L),
        )
        val bad = RelationTimelineMachine.append(seeded, change("  ", 20L))
        val recovered = RelationTimelineMachine.append(bad, change("e2", 20L))

        val rec = recorded(recovered)
        assertEquals(2, rec.depth)
        assertEquals(listOf("e1", "e2"), rec.changes.map { it.edgeId })
    }

    // ── 深度淘汰 ──

    @Test
    fun `深度满淘汰最旧条目到上限深度`() {
        val total = RelationTimelineLimits.MAX_DEPTH + 2
        val seeded = feed(
            RelationTimelineMachine.initial(),
            (1..total).map { change("e$it", it.toLong()) },
        )

        val rec = recorded(seeded)
        assertEquals(RelationTimelineLimits.MAX_DEPTH, rec.depth)
        // 最旧两条（时刻 1、2）被淘汰，首条留存时刻为 3。
        assertEquals(3L, rec.changes.first().moment)
        assertEquals(total.toLong(), rec.changes.last().moment)
    }

    @Test
    fun `淘汰数本轮显式回报不静默丢条目`() {
        // 先填满深度上限，再追加一条才会超容量淘汰 1 条；种子数取 MAX_DEPTH（非 MAX_DEPTH-1）。
        val baseCount = RelationTimelineLimits.MAX_DEPTH
        val seeded = feed(
            RelationTimelineMachine.initial(),
            (1..baseCount).map { change("e$it", it.toLong()) },
        )

        val state = RelationTimelineMachine.append(
            seeded, change("overflow", baseCount + 1L),
        )

        val rec = recorded(state)
        assertEquals(RelationTimelineLimits.MAX_DEPTH, rec.depth)
        assertEquals(1, rec.evictedThisTurn)
        assertEquals(2L, rec.changes.first().moment)
    }

    // ── 回滚 ──

    @Test
    fun `回滚到中间时刻撤销其后变更并留存之前`() {
        val seeded = feed(
            RelationTimelineMachine.initial(),
            listOf(change("e1", 10L), change("e2", 20L), change("e3", 30L)),
        )

        val state = RelationTimelineMachine.rollback(seeded, moment = 20L)

        val rolled = rolledBack(state)
        assertEquals(20L, rolled.targetMoment)
        assertEquals(1, rolled.undoneCount)
        assertEquals(listOf(10L, 20L), rolled.changes.map { it.moment })
    }

    @Test
    fun `三条变更回滚到首条撤销两条`() {
        val seeded = feed(
            RelationTimelineMachine.initial(),
            listOf(change("e1", 10L), change("e2", 20L), change("e3", 30L)),
        )

        val state = RelationTimelineMachine.rollback(seeded, moment = 10L)

        val rolled = rolledBack(state)
        assertEquals(2, rolled.undoneCount)
        assertEquals(1, rolled.changes.size)
        assertEquals("e1", rolled.changes.first().edgeId)
    }

    @Test
    fun `回滚到最末时刻撤销数为零`() {
        val seeded = feed(
            RelationTimelineMachine.initial(),
            listOf(change("e1", 10L), change("e2", 20L)),
        )

        val state = RelationTimelineMachine.rollback(seeded, moment = 20L)

        val rolled = rolledBack(state)
        assertEquals(0, rolled.undoneCount)
        assertEquals(2, rolled.changes.size)
    }

    @Test
    fun `回滚时刻不在时间线中被拒绝`() {
        val seeded = feed(
            RelationTimelineMachine.initial(),
            listOf(change("e1", 10L), change("e2", 20L)),
        )

        val state = RelationTimelineMachine.rollback(seeded, moment = 15L)

        val rej = rejected(state)
        assertEquals(RelationTimelineRejectReason.ROLLBACK_MOMENT_NOT_FOUND, rej.reason)
        assertEquals(2, rej.stateBefore!!.snapshot.size)
    }

    @Test
    fun `空时间线回滚任意时刻均拒绝`() {
        val state = RelationTimelineMachine.rollback(
            RelationTimelineMachine.initial(), moment = 10L,
        )

        assertEquals(
            RelationTimelineRejectReason.ROLLBACK_MOMENT_NOT_FOUND,
            rejected(state).reason,
        )
    }

    @Test
    fun `回滚后追加以留存快照为时刻基线`() {
        val seeded = feed(
            RelationTimelineMachine.initial(),
            listOf(change("e1", 10L), change("e2", 20L), change("e3", 30L)),
        )
        val rolled = RelationTimelineMachine.rollback(seeded, moment = 10L)

        val later = RelationTimelineMachine.append(rolled, change("e4", 25L))
        val earlier = RelationTimelineMachine.append(rolled, change("e5", 5L))

        assertEquals(2, recorded(later).depth)
        assertEquals(
            RelationTimelineRejectReason.MOMENT_REGRESSION,
            rejected(earlier).reason,
        )
    }

    // ── 跨度与样本 ──

    @Test
    fun `时刻跨度为最末减最初单条为零`() {
        val seeded = RelationTimelineMachine.appendBatch(
            RelationTimelineMachine.initial(),
            listOf(change("e1", 5L), change("e2", 9L), change("e3", 14L)),
        )

        assertEquals(9L, recorded(seeded).span)
    }

    @Test
    fun `大样本追加后留存序列非递减且末时刻对齐`() {
        val total = 300
        val seeded = feed(
            RelationTimelineMachine.initial(),
            (1..total).map { change("e$it", it.toLong()) },
        )

        val rec = recorded(seeded)
        assertEquals(RelationTimelineLimits.MAX_DEPTH, rec.depth)
        assertEquals(total.toLong(), rec.changes.last().moment)
        val moments = rec.changes.map { it.moment }
        for (i in 1 until moments.size) {
            assertTrue(moments[i] >= moments[i - 1])
        }
        // 抽样：留存窗口首条时刻 = 总数 − 深度 + 1。
        assertEquals((total - RelationTimelineLimits.MAX_DEPTH + 1).toLong(), moments.first())
    }

    // ── 幂等与确定序 ──

    @Test
    fun `同一输入两次归约结果逐字段一致幂等`() {
        val baseline = RelationTimelineMachine.initial()
        val event = RelationTimelineEvent.AppendBatch(
            listOf(change("e1", 10L), change("e2", 20L)),
        )

        val first = RelationTimelineMachine.reduce(baseline, event)
        val second = RelationTimelineMachine.reduce(baseline, event)

        assertEquals(first, second)
    }

    @Test
    fun `两条独立归约序列结论一致不依赖调用次序`() {
        val changes = listOf(change("a", 1L), change("b", 2L), change("c", 3L))

        val left = feed(RelationTimelineMachine.initial(), changes)
        val right = feed(RelationTimelineMachine.initial(), changes)

        assertEquals(left, right)
        assertEquals(left.snapshot.map { it.edgeId }, right.snapshot.map { it.edgeId })
    }

    @Test
    fun `空批次追加原样返回当前态`() {
        val seeded = RelationTimelineMachine.append(
            RelationTimelineMachine.initial(), change("e1", 10L),
        )

        val state = RelationTimelineMachine.appendBatch(seeded, emptyList())

        assertEquals(seeded, state)
        assertFalse(state is RelationTimelineState.Rejected)
    }
}
