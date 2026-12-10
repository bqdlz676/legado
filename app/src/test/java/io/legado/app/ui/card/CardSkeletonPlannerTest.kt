package io.legado.app.ui.card

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 卡片骨架屏占位状态机单测（纯 JVM，不拉起 Compose 运行时）。
 *
 * 覆盖：条数按可视区 ÷ 卡高折算、上下限钳制、零可视高度降级 1 条、卡高非法拒绝；
 * 相位上升步进、触顶翻转回落、越界钳回并标 clamped、负步长拒绝；骨架中转已填充并留条目数、
 * 空态带文案键、多次到达幂等、负条目数拒绝、空文案键拒绝、零条目须走空态事件；
 * 缓入缓出上升 / 回落两段单调性抽样；行数按绑定表逐块累加。
 * 样例全部为合成数值，无语料种子依赖、无网络、无真实条目。
 */
class CardSkeletonPlannerTest {

    private fun skeletonOf(
        kind: CardKind = CardKind.BOOK,
        viewportHeightDp: Float = 480f,
        cardHeightDp: Float = 96f,
    ): CardSkeletonState.Skeleton {
        val state = CardSkeletonPlanner.reduce(
            CardSkeletonState.Idle,
            CardSkeletonEvent.RequestSkeleton(kind, viewportHeightDp, cardHeightDp),
        )
        return state as CardSkeletonState.Skeleton
    }

    // ─────────────────────────── 骨架条数：折算 / 上限 / 下限 / 零可视高 ───────────────────────────

    @Test
    fun `block count derives from viewport divided by card height`() {
        val skeleton = skeletonOf(kind = CardKind.BATTLE, viewportHeightDp = 480f, cardHeightDp = 96f)
        assertEquals(5, skeleton.layout.blockCount)
        // 战役横卡单块行数 = 标题 2 + 描述 1 + 出处 1 = 4，5 块共 20 行。
        assertEquals(20, skeleton.layout.rowCount)
    }

    @Test
    fun `block count capped at twelve when viewport is huge`() {
        val blocks = CardSkeletonPlanner.planBlockCount(viewportHeightDp = 100_000f, cardHeightDp = 48f)
        assertEquals(SkeletonTokens.MAX_BLOCKS, blocks)
        assertEquals(12, blocks)
    }

    @Test
    fun `block count floored at one for tiny viewport`() {
        val blocks = CardSkeletonPlanner.planBlockCount(viewportHeightDp = 10f, cardHeightDp = 96f)
        assertEquals(SkeletonTokens.MIN_BLOCKS, blocks)
        assertEquals(1, blocks)
    }

    @Test
    fun `zero viewport height degrades to one block without collapse`() {
        val zero = CardSkeletonPlanner.planBlockCount(viewportHeightDp = 0f, cardHeightDp = 96f)
        val negative = CardSkeletonPlanner.planBlockCount(viewportHeightDp = -24f, cardHeightDp = 96f)
        assertEquals(1, zero)
        assertEquals(1, negative)
    }

    @Test
    fun `non positive card height is rejected as invalid geometry`() {
        val zero = CardSkeletonPlanner.reduce(
            CardSkeletonState.Idle,
            CardSkeletonEvent.RequestSkeleton(CardKind.BOOK, 480f, 0f),
        )
        val negative = CardSkeletonPlanner.reduce(
            CardSkeletonState.Idle,
            CardSkeletonEvent.RequestSkeleton(CardKind.BOOK, 480f, -12f),
        )
        assertEquals(SkeletonRejectCode.InvalidCardHeight, (zero as CardSkeletonState.Rejected).code)
        assertEquals(SkeletonRejectCode.InvalidCardHeight, (negative as CardSkeletonState.Rejected).code)
        assertTrue(zero.reason.isNotBlank())
    }

    // ─────────────────────────── 呼吸相位：步进 / 翻转 / 钳回 / 负步长 ───────────────────────────

    @Test
    fun `breath advances rising phase without jump`() {
        val step = CardSkeletonPlanner.advanceBreath(
            phase = 0f,
            direction = BreathDirection.RISING,
            elapsedMs = 150f,
        )
        assertEquals(0.2f, step.phase, 1e-6f)
        assertEquals(BreathDirection.RISING, step.direction)
        assertFalse(step.clamped)
    }

    @Test
    fun `phase reaches one then turns back toward zero`() {
        val falling = CardSkeletonPlanner.advanceBreath(
            phase = 1f,
            direction = BreathDirection.FALLING,
            elapsedMs = 150f,
        )
        assertEquals(0.8f, falling.phase, 1e-6f)
        assertEquals(BreathDirection.FALLING, falling.direction)
        assertFalse(falling.clamped)
    }

    @Test
    fun `rising phase at top flips to falling without staying stuck`() {
        val step = CardSkeletonPlanner.advanceBreath(
            phase = 1f,
            direction = BreathDirection.RISING,
            elapsedMs = 150f,
        )
        assertEquals(1f, step.phase, 1e-6f)
        assertEquals(BreathDirection.FALLING, step.direction)
    }

    @Test
    fun `out of range phase is clamped back and flagged clamped`() {
        val up = CardSkeletonPlanner.advanceBreath(0.9f, BreathDirection.RISING, 750f)
        val down = CardSkeletonPlanner.advanceBreath(0.1f, BreathDirection.FALLING, 750f)
        assertEquals(1f, up.phase, 1e-6f)
        assertTrue(up.clamped)
        assertEquals(BreathDirection.FALLING, up.direction)
        assertEquals(0f, down.phase, 1e-6f)
        assertTrue(down.clamped)
        assertEquals(BreathDirection.RISING, down.direction)
    }

    @Test
    fun `negative breath step is rejected`() {
        val skeleton = skeletonOf()
        val rejected = CardSkeletonPlanner.reduce(
            skeleton,
            CardSkeletonEvent.AdvanceBreath(-16f),
        )
        assertEquals(SkeletonRejectCode.NegativeStep, (rejected as CardSkeletonState.Rejected).code)
        assertTrue(rejected.reason.contains("-16"))
    }

    // ─────────────────────────── 状态迁移：已填充 / 空态 / 幂等 / 边界拒绝 ───────────────────────────

    @Test
    fun `data arrived transitions skeleton to filled and keeps item count`() {
        val skeleton = skeletonOf()
        val filled = CardSkeletonPlanner.reduce(skeleton, CardSkeletonEvent.DataArrived(24))
        assertTrue(filled is CardSkeletonState.Filled)
        assertEquals(24, (filled as CardSkeletonState.Filled).itemCount)
    }

    @Test
    fun `empty data transitions to empty state carrying text key without blank`() {
        val skeleton = skeletonOf()
        val empty = CardSkeletonPlanner.reduce(skeleton, CardSkeletonEvent.DataEmpty("empty.bookshelf"))
        assertTrue(empty is CardSkeletonState.Empty)
        assertEquals("empty.bookshelf", (empty as CardSkeletonState.Empty).emptyTextKey)
    }

    @Test
    fun `second arrival is idempotent and keeps first filled count`() {
        val filled = CardSkeletonState.Filled(24)
        val again = CardSkeletonPlanner.reduce(filled, CardSkeletonEvent.DataArrived(9))
        assertTrue(again is CardSkeletonState.Filled)
        assertEquals(24, (again as CardSkeletonState.Filled).itemCount)
    }

    @Test
    fun `multiple arrivals stay filled after repeated data pushes`() {
        var state: CardSkeletonState = CardSkeletonState.Idle
        state = CardSkeletonPlanner.reduce(state, CardSkeletonEvent.RequestSkeleton(CardKind.BOOK, 480f, 96f))
        state = CardSkeletonPlanner.reduce(state, CardSkeletonEvent.DataArrived(7))
        state = CardSkeletonPlanner.reduce(state, CardSkeletonEvent.DataArrived(11))
        assertTrue(state is CardSkeletonState.Filled)
        assertEquals(7, (state as CardSkeletonState.Filled).itemCount)
    }

    @Test
    fun `blank empty text key is rejected without blank placeholder`() {
        val rejected = CardSkeletonPlanner.reduce(
            skeletonOf(),
            CardSkeletonEvent.DataEmpty("   "),
        )
        assertEquals(SkeletonRejectCode.BlankEmptyTextKey, (rejected as CardSkeletonState.Rejected).code)
    }

    @Test
    fun `negative item count is rejected without zero fallback`() {
        val rejected = CardSkeletonPlanner.reduce(
            skeletonOf(),
            CardSkeletonEvent.DataArrived(-3),
        )
        assertEquals(SkeletonRejectCode.NegativeItemCount, (rejected as CardSkeletonState.Rejected).code)
    }

    @Test
    fun `zero item count without empty key is rejected and asks for empty event`() {
        val rejected = CardSkeletonPlanner.reduce(
            skeletonOf(),
            CardSkeletonEvent.DataArrived(0),
        )
        assertEquals(SkeletonRejectCode.BlankEmptyTextKey, (rejected as CardSkeletonState.Rejected).code)
    }

    @Test
    fun `rejected state absorbs later events and keeps its branch`() {
        val rejected = CardSkeletonPlanner.reduce(
            CardSkeletonState.Idle,
            CardSkeletonEvent.RequestSkeleton(CardKind.BOOK, 480f, 0f),
        )
        val afterArrival = CardSkeletonPlanner.reduce(rejected, CardSkeletonEvent.DataArrived(5))
        val afterEmpty = CardSkeletonPlanner.reduce(afterArrival, CardSkeletonEvent.DataEmpty("empty.bookshelf"))
        assertTrue(afterEmpty is CardSkeletonState.Rejected)
        assertEquals(SkeletonRejectCode.InvalidCardHeight, (afterEmpty as CardSkeletonState.Rejected).code)
    }

    // ─────────────────────────── 缓入缓出单调性抽样 ───────────────────────────

    @Test
    fun `ease in out is monotonic non decreasing on rising sample`() {
        var previous = -1f
        for (i in 0..20) {
            val t = i / 20f
            val eased = CardSkeletonPlanner.easeInOut(t)
            assertTrue(eased >= previous - 1e-6f)
            previous = eased
        }
        assertEquals(0f, CardSkeletonPlanner.easeInOut(0f), 1e-6f)
        assertEquals(1f, CardSkeletonPlanner.easeInOut(1f), 1e-6f)
    }

    @Test
    fun `ease in out is monotonic non increasing on falling sample`() {
        var previous = 2f
        for (i in 20 downTo 0) {
            val t = i / 20f
            val eased = CardSkeletonPlanner.easeInOut(t)
            assertTrue(eased <= previous + 1e-6f)
            previous = eased
        }
    }

    // ─────────────────────────── 行数口径 ───────────────────────────

    @Test
    fun `row count accumulates per block by binding line caps`() {
        // 书籍卡单块行数 = 标题 2 + 描述 3 + 出处 1 = 6，2 块共 12 行。
        val rows = CardSkeletonPlanner.planRowCount(CardKind.BOOK, blockCount = 2)
        assertEquals(12, rows)
    }
}
