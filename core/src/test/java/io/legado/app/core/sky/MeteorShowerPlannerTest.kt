package io.legado.app.core.sky

import io.legado.app.core.sky.MeteorShowerPlanner.DropReason
import io.legado.app.core.sky.MeteorShowerPlanner.Meteor
import io.legado.app.core.sky.MeteorShowerPlanner.MeteorFrameInput
import io.legado.app.core.sky.MeteorShowerPlanner.MeteorShowerVerdict
import io.legado.app.core.sky.MeteorShowerPlanner.SpawnGate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 流星事件生成与帧内调度单测：主路径（生成字段、归一化坐标、亮度档色名、残留推进、
 * 确定性复现、并发封条不变量）+ 边界（低端机清零、预算超限封生成、寿命尽、帧间隔 0 / 超大、
 * 宽高为 0、缩放档越界、种子 0 / 负数 / 超大、万帧序列、关闭后再开、异种子异序列）。
 * 断言落到条数、头尾坐标、持续时间、亮度档与同种子逐字段相等；无恒真断言。
 */
class MeteorShowerPlannerTest {

    /** 首帧即命中生成概率的夹具种子（Python 参考实现预验：首轮单位值 0.00045 < 帧概率 0.00606）。 */
    private val SPAWN_SEED: Long = 19L

    private fun meteor(
        id: String,
        remaining: Long = 1_000L,
        total: Long = 1_000L,
    ) = Meteor(
        id = id,
        startX = 0.2,
        startY = 0.1,
        endX = 0.7,
        endY = 0.6,
        progress = 0.0,
        trailLength01 = 0.1,
        brightness = MeteorShowerPlanner.BrightnessTier.NORMAL,
        headColorName = MeteorShowerPlanner.HEAD_COLOR_PAPER_WHITE,
        remainingLifeMs = remaining,
        totalLifeMs = total,
    )

    private fun plan(
        seed: Long = SPAWN_SEED,
        clockMs: Long = 0L,
        previous: List<Meteor> = emptyList(),
        delta: Long = 1_000L,
        widthPx: Int = 800,
        heightPx: Int = 1_200,
        lowEnd: Boolean = false,
        budgetOver: Boolean = false,
        zoomTier: Int = 1,
    ): MeteorShowerVerdict = MeteorShowerPlanner.planFrame(
        MeteorFrameInput(
            seed = seed,
            clockMs = clockMs,
            previous = previous,
            frameDeltaMs = delta,
            widthPx = widthPx,
            heightPx = heightPx,
            lowEnd = lowEnd,
            budgetOver = budgetOver,
            zoomTier = zoomTier,
        ),
    )

    private fun asPlanned(result: MeteorShowerVerdict): MeteorShowerVerdict.Planned {
        assertTrue("应落 Planned 分支，实得 $result", result is MeteorShowerVerdict.Planned)
        return result as MeteorShowerVerdict.Planned
    }

    /** 跑 `frames` 帧确定性序列；返回（全程新增清单，末帧可见清单）。 */
    private fun simulate(
        seed: Long,
        frames: Int,
        delta: Long = 16L,
        lowEnd: Boolean = false,
        budgetOver: Boolean = false,
        zoomTier: Int = 1,
    ): Pair<List<Meteor>, List<Meteor>> {
        var previous = emptyList<Meteor>()
        val allSpawned = mutableListOf<Meteor>()
        var lastVisible = emptyList<Meteor>()
        repeat(frames) { i ->
            val planned = asPlanned(
                plan(
                    seed = seed,
                    clockMs = i * delta,
                    previous = previous,
                    delta = delta,
                    lowEnd = lowEnd,
                    budgetOver = budgetOver,
                    zoomTier = zoomTier,
                ),
            )
            allSpawned += planned.spawned
            previous = planned.visible
            lastVisible = planned.visible
        }
        return allSpawned to lastVisible
    }

    /** 同种子同帧输入：两次结果逐字段相等（数据类全字段比对），新增 1 条、可见 1 条。 */
    @Test
    fun sameSeedSameFrameReproducesFieldByField() {
        val first = asPlanned(plan())
        val second = asPlanned(plan())
        assertEquals(1, first.spawned.size)
        assertEquals(1, first.totalCount)
        assertEquals(first.spawned, second.spawned)
        assertEquals(first.visible, second.visible)
    }

    /** 新增流星头尾坐标落在归一化 [0,1]，起于上部天区，终点低于起点。 */
    @Test
    fun spawnedCoordinatesAreNormalizedAndDescend() {
        val planned = asPlanned(plan())
        val m = planned.spawned.first()
        assertTrue(m.startX in 0.0..1.0)
        assertTrue(m.startY in 0.0..1.0)
        assertTrue(m.endX in 0.0..1.0)
        assertTrue(m.endY in 0.0..1.0)
        assertTrue(m.startY <= 0.35)
        assertTrue(m.endY > m.startY)
    }

    /** 亮度档色名口径：亮 / 常亮档纸白，暗档暖白；枚举映射与规格:195 / :97 口径一致。 */
    @Test
    fun headColorNameFollowsBrightnessTier() {
        assertEquals(
            MeteorShowerPlanner.HEAD_COLOR_PAPER_WHITE,
            MeteorShowerPlanner.BrightnessTier.BRIGHT.headColorName,
        )
        assertEquals(
            MeteorShowerPlanner.HEAD_COLOR_PAPER_WHITE,
            MeteorShowerPlanner.BrightnessTier.NORMAL.headColorName,
        )
        assertEquals(
            MeteorShowerPlanner.HEAD_COLOR_WARM_WHITE,
            MeteorShowerPlanner.BrightnessTier.FAINT.headColorName,
        )
        val planned = asPlanned(plan())
        val color = planned.spawned.first().headColorName
        assertTrue(color == MeteorShowerPlanner.HEAD_COLOR_PAPER_WHITE ||
            color == MeteorShowerPlanner.HEAD_COLOR_WARM_WHITE)
    }

    /** 拖尾长度落在兜底区间 [TRAIL_MIN_01, TRAIL_MAX_01]。 */
    @Test
    fun trailLengthWithinConfiguredRange() {
        val planned = asPlanned(plan())
        val m = planned.spawned.first()
        assertTrue(m.trailLength01 >= MeteorShowerPlanner.TRAIL_MIN_01)
        assertTrue(m.trailLength01 <= MeteorShowerPlanner.TRAIL_MAX_01)
    }

    /** 新增流星总寿命落在兜底寿命区间 [LIFE_MIN_MS, LIFE_MAX_MS]，初始进度 0。 */
    @Test
    fun lifeSpanWithinConfiguredRangeAndProgressStartsZero() {
        val planned = asPlanned(plan())
        val m = planned.spawned.first()
        assertTrue(m.totalLifeMs >= MeteorShowerPlanner.LIFE_MIN_MS)
        assertTrue(m.totalLifeMs <= MeteorShowerPlanner.LIFE_MAX_MS)
        assertEquals(m.totalLifeMs, m.remainingLifeMs)
        assertEquals(0.0, m.progress, 1e-9)
    }

    /** 残留推进：剩余寿命扣减帧间隔，进度落到 (0,1)，列表顺序保持残留在前。 */
    @Test
    fun residualAgingDeductsLifeAndAdvancesProgress() {
        // 非生成种子（首轮单位值 > 帧概率）：隔离残留推进断言，避免本帧新流星混入可见清单。
        val planned = asPlanned(plan(seed = 1L, previous = listOf(meteor("r1", remaining = 600)), delta = 200))
        assertEquals(1, planned.visible.size)
        val kept = planned.visible.first()
        assertEquals(400L, kept.remainingLifeMs)
        assertTrue(kept.progress > 0.0 && kept.progress < 1.0)
    }

    /** 120 帧序列两遍回放：全程新增清单与末帧可见清单逐序逐字段一致。 */
    @Test
    fun frameSequenceReplaysExactlyAcrossTwoRuns() {
        val first = simulate(seed = 42L, frames = 120)
        val second = simulate(seed = 42L, frames = 120)
        assertEquals(first.first.map { it.id }, second.first.map { it.id })
        assertEquals(first.first, second.first)
        assertEquals(first.second, second.second)
    }

    /** 并发封条不变量：长序列每帧可见条数 ≤ 上限；总条数与可见清单一致。 */
    @Test
    fun visibleCountNeverExceedsConcurrentCap() {
        val previous = (1..MeteorShowerPlanner.MAX_CONCURRENT).map {
            meteor("cap-$it", remaining = 5_000L, total = 5_000L)
        }
        var prev = previous
        repeat(120) { i ->
            val planned = asPlanned(plan(seed = 7L, clockMs = i * 16L, previous = prev, delta = 16L))
            assertTrue(planned.visible.size <= MeteorShowerPlanner.MAX_CONCURRENT)
            assertEquals(planned.totalCount, planned.visible.size)
            prev = planned.visible
        }
    }

    /** 低端机：流星层关闭，本帧 0 新增，上一帧残留全部以 LOW_END 清出留痕。 */
    @Test
    fun lowEndSealsLayerAndClearsResiduals() {
        val planned = asPlanned(
            plan(previous = listOf(meteor("r1")), lowEnd = true),
        )
        assertEquals(SpawnGate.LOW_END, planned.gate)
        assertTrue(planned.spawned.isEmpty())
        assertTrue(planned.visible.isEmpty())
        assertEquals(1, planned.dropped.size)
        assertEquals(DropReason.LOW_END, planned.dropped.first().reason)
        assertEquals(1, planned.droppedByReason[DropReason.LOW_END])
    }

    /** 预算连续超限：本帧不生成新流星；存活残留继续收束，不被清出。 */
    @Test
    fun budgetOverBlocksSpawnButKeepsResidual() {
        val planned = asPlanned(
            plan(previous = listOf(meteor("r1", remaining = 1_000L)), budgetOver = true, delta = 16),
        )
        assertEquals(SpawnGate.BUDGET_OVER, planned.gate)
        assertTrue(planned.spawned.isEmpty())
        assertEquals(1, planned.visible.size)
        assertEquals(984L, planned.visible.first().remainingLifeMs)
        assertFalse(planned.dropped.any { it.reason == DropReason.LOW_END })
    }

    /** 寿命尽：剩余寿命扣减到 ≤0，记 LIFETIME_ENDED，不入可见列表。 */
    @Test
    fun lifetimeEndedMeteorIsDroppedWithReason() {
        val planned = asPlanned(
            // 非生成种子：寿命尽结算是本帧唯一可见事件，不混入新生成流星。
            plan(seed = 1L, previous = listOf(meteor("r1", remaining = 10L)), delta = 1_000L),
        )
        assertTrue(planned.visible.isEmpty())
        assertEquals(1, planned.dropped.size)
        assertEquals(DropReason.LIFETIME_ENDED, planned.dropped.first().reason)
    }

    /** 帧间隔为 0：不扣寿命、不生成，残留原样保留。 */
    @Test
    fun zeroFrameDeltaAgesNothingAndSpawnsNothing() {
        val planned = asPlanned(
            plan(previous = listOf(meteor("r1", remaining = 500L)), delta = 0L),
        )
        assertTrue(planned.spawned.isEmpty())
        assertEquals(500L, planned.visible.first().remainingLifeMs)
    }

    /** 帧间隔 >1s：钳位到 1s 推进并留痕；短寿命残留按钳位后寿命结算。 */
    @Test
    fun oversizedFrameDeltaIsClamped() {
        val planned = asPlanned(
            // 非生成种子：钳位推进后的寿命尽结算，不混入新生成流星。
            plan(seed = 1L, previous = listOf(meteor("r1", remaining = 100L)), delta = 5_000L),
        )
        assertTrue(planned.deltaClamped)
        assertTrue(planned.visible.isEmpty())
        assertEquals(DropReason.LIFETIME_ENDED, planned.dropped.first().reason)
    }

    /** 屏幕宽为 0：落 InvalidViewport，不做生成判断。 */
    @Test
    fun zeroWidthReturnsInvalidViewport() {
        val result = plan(widthPx = 0, heightPx = 1_200)
        assertTrue(result is MeteorShowerVerdict.InvalidViewport)
    }

    /** 屏幕高为 0：落 InvalidViewport。 */
    @Test
    fun zeroHeightReturnsInvalidViewport() {
        val result = plan(widthPx = 800, heightPx = 0)
        assertTrue(result is MeteorShowerVerdict.InvalidViewport)
    }

    /** 缩放档越界：钳回合法区间并标 zoomCoerced，照常出 Planned 结论。 */
    @Test
    fun zoomTierOutOfRangeIsCoerced() {
        val planned = asPlanned(plan(zoomTier = 9))
        assertTrue(planned.zoomCoerced)
    }

    /** 种子为 0：归一化后照常出 Planned，不抛异常。 */
    @Test
    fun zeroSeedPlansWithoutCrash() {
        val planned = asPlanned(plan(seed = 0L))
        assertTrue(planned.totalCount >= 0)
    }

    /** 负数种子：照常出 Planned，闸口开放，可见不超上限，不抛异常。 */
    @Test
    fun negativeSeedPlansWithoutCrash() {
        val planned = asPlanned(plan(seed = -7L))
        assertEquals(SpawnGate.OPEN, planned.gate)
        assertTrue(planned.visible.size <= MeteorShowerPlanner.MAX_CONCURRENT)
    }

    /** 超大种子（Long.MAX_VALUE）：40 帧不崩，可见恒不超上限。 */
    @Test
    fun hugeSeedPlansWithoutCrash() {
        val result = simulate(Long.MAX_VALUE, frames = 40)
        assertTrue(result.second.size <= MeteorShowerPlanner.MAX_CONCURRENT)
    }

    /** 万帧连续序列：可见条数恒不超上限，两遍回放末帧逐字段一致。 */
    @Test
    fun tenThousandFramesStayBoundedAndReproducible() {
        val first = simulate(seed = 3L, frames = 10_000, delta = 16L)
        val second = simulate(seed = 3L, frames = 10_000, delta = 16L)
        assertTrue(first.second.size <= MeteorShowerPlanner.MAX_CONCURRENT)
        assertEquals(first.second, second.second)
        assertEquals(first.first.map { it.id }, second.first.map { it.id })
    }

    /** 关闭后再次开启：先低端机清零，再开闸不崩、闸口回 OPEN，可见不超上限。 */
    @Test
    fun reopenAfterLowEndReturnsToOpenGate() {
        val cleared = asPlanned(plan(lowEnd = true))
        assertTrue(cleared.visible.isEmpty())
        val reopened = asPlanned(plan(previous = cleared.visible, lowEnd = false))
        assertEquals(SpawnGate.OPEN, reopened.gate)
        assertTrue(reopened.visible.size <= MeteorShowerPlanner.MAX_CONCURRENT)
    }

    /** 不同种子：首帧生成的流星字段不雷同（夹具 19 / 54 首轮单位值均命中生成概率）。 */
    @Test
    fun differentSeedsProduceDifferentMeteors() {
        val first = asPlanned(plan(seed = 19L))
        val second = asPlanned(plan(seed = 54L))
        assertEquals(1, first.spawned.size)
        assertEquals(1, second.spawned.size)
        val a = first.spawned.first()
        val b = second.spawned.first()
        assertTrue(a.startX != b.startX || a.endY != b.endY || a.brightness != b.brightness)
    }

    /** 丢弃留痕清单条数与原因聚合计数之和一致。 */
    @Test
    fun droppedListSizeMatchesReasonAggregate() {
        val previous = listOf(
            meteor("keep", remaining = 5_000L),
            meteor("gone", remaining = 10L),
        )
        val planned = asPlanned(plan(previous = previous, delta = 1_000L))
        val aggregate = planned.droppedByReason.values.sum()
        assertEquals(planned.dropped.size, aggregate)
    }
}
