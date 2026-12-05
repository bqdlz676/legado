package io.legado.app.ui.welcome

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 首次启动引导步骤归约器单测：按序推进、末步收尾、跳过置完成、跳过后再推进、
 * 重复完成幂等吸收、已收尾拒绝，以及总数为 0 / 索引为负 / 索引越界 / 隔步操作 /
 * 拒绝态保持等边界。纯 JVM，不引平台类型；断言既断状态类型，也断索引、集合与原因码。
 */
class WelcomeStepResolverTest {

    private fun fixtureTrace(index: Int): WelcomeStepTrace =
        WelcomeStepTrace(WelcomeStepAction.INITIAL, index, index, "fixture")

    private fun active(
        index: Int,
        total: Int,
        completed: List<Int> = emptyList(),
        skipped: List<Int> = emptyList(),
    ): WelcomeStepState.Active =
        WelcomeStepState.Active(index, total, completed, skipped, fixtureTrace(index))

    private fun activeOf(state: WelcomeStepState): WelcomeStepState.Active =
        state as WelcomeStepState.Active

    private fun finishedOf(state: WelcomeStepState): WelcomeStepState.Finished =
        state as WelcomeStepState.Finished

    private fun rejectedOf(state: WelcomeStepState): WelcomeStepState.Rejected =
        state as WelcomeStepState.Rejected

    // ── 主路径：按序推进 ──

    @Test
    fun `起始态落在第0步且已完成集合为空`() {
        val state = WelcomeStepResolver.start(4)

        val active = activeOf(state)
        assertEquals(0, active.currentIndex)
        assertEquals(4, active.totalSteps)
        assertEquals(emptyList<Int>(), active.completed)
        assertEquals(emptyList<Int>(), active.skipped)
        assertEquals(WelcomeStepAction.INITIAL, active.trace.action)
    }

    @Test
    fun `完成首步推进到下一步并记入已完成`() {
        val state = WelcomeStepResolver.resolve(
            active(0, 3),
            WelcomeStepEvent.Complete(0),
        )

        val next = activeOf(state)
        assertEquals(1, next.currentIndex)
        assertEquals(listOf(0), next.completed)
        assertEquals(WelcomeStepAction.ADVANCED, next.trace.action)
    }

    @Test
    fun `完成末步收尾进入结课态`() {
        val state = WelcomeStepResolver.resolve(
            active(2, 3, completed = listOf(0, 1)),
            WelcomeStepEvent.Complete(2),
        )

        val finished = finishedOf(state)
        assertEquals(3, finished.currentIndex)
        assertEquals(listOf(0, 1, 2), finished.completed)
        assertEquals(WelcomeStepAction.FINISHED, finished.trace.action)
    }

    // ── 主路径：跳过置完成 ──

    @Test
    fun `跳过当前步置为已完成并推进`() {
        val state = WelcomeStepResolver.resolve(
            active(0, 3),
            WelcomeStepEvent.Skip(0),
        )

        val next = activeOf(state)
        assertEquals(1, next.currentIndex)
        assertEquals(listOf(0), next.completed)
        assertEquals(listOf(0), next.skipped)
        assertEquals(WelcomeStepAction.SKIPPED, next.trace.action)
    }

    @Test
    fun `跳过末步直接收尾`() {
        val state = WelcomeStepResolver.resolve(
            active(1, 2, completed = listOf(0), skipped = listOf(0)),
            WelcomeStepEvent.Skip(1),
        )

        val finished = finishedOf(state)
        assertEquals(2, finished.currentIndex)
        assertEquals(listOf(0, 1), finished.completed)
        assertEquals(listOf(0, 1), finished.skipped)
        assertEquals(WelcomeStepAction.FINISHED, finished.trace.action)
    }

    @Test
    fun `跳过后再推进下一步按序完成`() {
        val skipped = WelcomeStepResolver.resolve(
            active(0, 3),
            WelcomeStepEvent.Skip(0),
        )
        val state = WelcomeStepResolver.resolve(
            skipped,
            WelcomeStepEvent.Complete(1),
        )

        val next = activeOf(state)
        assertEquals(2, next.currentIndex)
        assertEquals(listOf(0, 1), next.completed)
        assertEquals(listOf(0), next.skipped)
    }

    // ── 边界：总数 / 索引闸门 ──

    @Test
    fun `步骤总数为0拒绝`() {
        val state = WelcomeStepResolver.start(0)

        val rejected = rejectedOf(state)
        assertEquals(WelcomeStepRejectReason.STEP_COUNT_ZERO, rejected.reason)
    }

    @Test
    fun `步骤总数为负拒绝`() {
        val state = WelcomeStepResolver.start(-2)

        val rejected = rejectedOf(state)
        assertEquals(WelcomeStepRejectReason.STEP_COUNT_ZERO, rejected.reason)
    }

    @Test
    fun `当前步骤索引为负拒绝`() {
        val state = WelcomeStepResolver.resolve(
            active(-1, 3),
            WelcomeStepEvent.Complete(-1),
        )

        val rejected = rejectedOf(state)
        assertEquals(WelcomeStepRejectReason.STEP_INDEX_NEGATIVE, rejected.reason)
    }

    @Test
    fun `当前索引越过末步拒绝`() {
        val state = WelcomeStepResolver.resolve(
            active(3, 3),
            WelcomeStepEvent.Complete(3),
        )

        val rejected = rejectedOf(state)
        assertEquals(WelcomeStepRejectReason.STEP_INDEX_OUT_OF_RANGE, rejected.reason)
    }

    @Test
    fun `事件步骤索引为负拒绝`() {
        val state = WelcomeStepResolver.resolve(
            active(0, 3),
            WelcomeStepEvent.Complete(-1),
        )

        val rejected = rejectedOf(state)
        assertEquals(WelcomeStepRejectReason.STEP_INDEX_NEGATIVE, rejected.reason)
    }

    @Test
    fun `事件索引越过末步拒绝`() {
        val state = WelcomeStepResolver.resolve(
            active(0, 3),
            WelcomeStepEvent.Skip(3),
        )

        val rejected = rejectedOf(state)
        assertEquals(WelcomeStepRejectReason.STEP_INDEX_OUT_OF_RANGE, rejected.reason)
    }

    @Test
    fun `事件指向非当前步拒绝隔步操作`() {
        // 隔步目标须取未完成步（步 0 已完成，重提按幂等吸收，不属隔步）；步 2 非当前步 1 且未完成。
        val state = WelcomeStepResolver.resolve(
            active(1, 3, completed = listOf(0)),
            WelcomeStepEvent.Complete(2),
        )

        val rejected = rejectedOf(state)
        assertEquals(WelcomeStepRejectReason.EVENT_INDEX_MISMATCH, rejected.reason)
    }

    // ── 边界：幂等与收尾保护 ──

    @Test
    fun `重复完成同一批幂等不重复计数`() {
        val first = WelcomeStepResolver.resolve(
            active(0, 3),
            WelcomeStepEvent.Complete(0),
        )
        val second = WelcomeStepResolver.resolve(
            active(1, 3, completed = listOf(0)),
            WelcomeStepEvent.Complete(0),
        )

        val duplicated = activeOf(second)
        assertEquals(1, duplicated.completed.size)
        assertEquals(listOf(0), duplicated.completed)
        assertEquals(WelcomeStepAction.DUPLICATE, duplicated.trace.action)
        assertEquals(WelcomeStepAction.ADVANCED, activeOf(first).trace.action)
    }

    @Test
    fun `重复跳过幂等不重复入跳过集合`() {
        val state = WelcomeStepResolver.resolve(
            active(0, 3, skipped = listOf(0)),
            WelcomeStepEvent.Skip(0),
        )

        val duplicated = activeOf(state)
        assertEquals(1, duplicated.skipped.size)
        assertEquals(listOf(0), duplicated.skipped)
        assertEquals(WelcomeStepAction.DUPLICATE, duplicated.trace.action)
    }

    @Test
    fun `结课标记已存在后续事件拒绝`() {
        val finished = WelcomeStepState.Finished(
            currentIndex = 3,
            totalSteps = 3,
            completed = listOf(0, 1, 2),
            skipped = emptyList(),
            trace = fixtureTrace(3),
        )
        val state = WelcomeStepResolver.resolve(
            finished,
            WelcomeStepEvent.Complete(2),
        )

        val rejected = rejectedOf(state)
        assertEquals(WelcomeStepRejectReason.ALREADY_FINISHED, rejected.reason)
    }

    @Test
    fun `拒绝态再收事件保持原拒绝不再二次归约`() {
        val first = WelcomeStepResolver.resolve(
            active(0, 0),
            WelcomeStepEvent.Complete(0),
        )
        val second = WelcomeStepResolver.resolve(
            first,
            WelcomeStepEvent.Skip(0),
        )

        val rejected = rejectedOf(second)
        assertEquals(WelcomeStepRejectReason.STEP_COUNT_ZERO, rejected.reason)
        assertEquals(first, second)
    }

    // ── 确定序 / 守恒 ──

    @Test
    fun `两次归约同一输入逐字段一致`() {
        val first = WelcomeStepResolver.resolve(
            active(1, 4, completed = listOf(0)),
            WelcomeStepEvent.Complete(1),
        )
        val second = WelcomeStepResolver.resolve(
            active(1, 4, completed = listOf(0)),
            WelcomeStepEvent.Complete(1),
        )

        assertEquals(first, second)
    }

    @Test
    fun `多步按序走完已完成集合守恒`() {
        var state: WelcomeStepState = active(0, 3)
        for (index in 0..2) {
            state = WelcomeStepResolver.resolve(state, WelcomeStepEvent.Complete(index))
        }

        val finished = finishedOf(state)
        assertEquals(3, finished.currentIndex)
        assertEquals(listOf(0, 1, 2), finished.completed)
        assertTrue(finished.skipped.isEmpty())
    }

    @Test
    fun `拒绝详情带回非法输入说明`() {
        val state = WelcomeStepResolver.resolve(
            active(0, 3),
            WelcomeStepEvent.Skip(-1),
        )

        val rejected = rejectedOf(state)
        assertTrue(rejected.detail.contains("-1"))
    }
}
