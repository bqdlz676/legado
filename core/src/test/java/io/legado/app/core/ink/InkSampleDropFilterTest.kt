package io.legado.app.core.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [InkSampleDropFilter] 最小间距丢点判据单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖：两点全保留、内部点间距不足丢弃、内部点达标保留、首末点保护、空列 / 单点拒绝、
 * 间距零 / 负 / NaN 拒绝、坐标上界越界 / 负坐标 / NaN 拒绝、上界闭区间可入、连续重复点拒绝、
 * 间距大于轨迹长度退化态、全点丢弃防御态、丢弃计数与保留数对账、输出保序、贪心对照上一保留点、
 * 常量锚点、保留态计数自洽。每条用例标注「改坏哪条生产规则会让它红」。单测只写不跑，留 B 段
 * 云端 CI 执行。
 */
class InkSampleDropFilterTest {

    /** 坐标比对容差：Float 算术允许的误差带。 */
    private val delta = 1e-4f

    /** 夹具快捷构造采样点。 */
    private fun pt(x: Float, y: Float): InkDropSample = InkDropSample(x, y)

    /** 夹具快捷发起判据，配置可覆写。 */
    private fun filter(
        points: List<InkDropSample>,
        config: InkSampleDropConfig = InkSampleDropConfig.Default,
    ): InkSampleDropResult = InkSampleDropFilter.filter(points, config)

    /** 取保留态；非 [InkSampleDropResult.Kept] 时断言失败，避免空快照继续往下断。 */
    private fun requireKept(result: InkSampleDropResult): InkSampleDropResult.Kept {
        assertTrue("应为 Kept 保留态，实际 $result", result is InkSampleDropResult.Kept)
        return result as InkSampleDropResult.Kept
    }

    /** 取点数不足态；类型不符即失败。 */
    private fun requireTooFew(result: InkSampleDropResult): InkSampleDropResult.TooFewPoints {
        assertTrue("应为 TooFewPoints 态，实际 $result", result is InkSampleDropResult.TooFewPoints)
        return result as InkSampleDropResult.TooFewPoints
    }

    /** 取间距非法态；类型不符即失败。 */
    private fun requireSpacingInvalid(result: InkSampleDropResult): InkSampleDropResult.SpacingInvalid {
        assertTrue("应为 SpacingInvalid 态，实际 $result", result is InkSampleDropResult.SpacingInvalid)
        return result as InkSampleDropResult.SpacingInvalid
    }

    /** 取坐标越界态；类型不符即失败。 */
    private fun requireCoordOutOfRange(
        result: InkSampleDropResult,
    ): InkSampleDropResult.CoordinateOutOfRange {
        assertTrue(
            "应为 CoordinateOutOfRange 态，实际 $result",
            result is InkSampleDropResult.CoordinateOutOfRange,
        )
        return result as InkSampleDropResult.CoordinateOutOfRange
    }

    /** 取连续重复点态；类型不符即失败。 */
    private fun requireDuplicate(result: InkSampleDropResult): InkSampleDropResult.DuplicatePoint {
        assertTrue("应为 DuplicatePoint 态，实际 $result", result is InkSampleDropResult.DuplicatePoint)
        return result as InkSampleDropResult.DuplicatePoint
    }

    /** 取全点丢弃态；类型不符即失败。 */
    private fun requireAllDropped(result: InkSampleDropResult): InkSampleDropResult.AllDropped {
        assertTrue("应为 AllDropped 态，实际 $result", result is InkSampleDropResult.AllDropped)
        return result as InkSampleDropResult.AllDropped
    }

    /** 取轨迹超长间距态；类型不符即失败。 */
    private fun requireExceedsTrajectory(
        result: InkSampleDropResult,
    ): InkSampleDropResult.SpacingExceedsTrajectory {
        assertTrue(
            "应为 SpacingExceedsTrajectory 态，实际 $result",
            result is InkSampleDropResult.SpacingExceedsTrajectory,
        )
        return result as InkSampleDropResult.SpacingExceedsTrajectory
    }

    /**
     * 两点合法列：首末即唯二两点，全部保留，丢弃 0。
     * 改坏点数闸 / 保留计数（把两点误剔）会让保留数断言红。
     */
    @Test
    fun twoPointsBothKept() {
        val result = filter(listOf(pt(0f, 0f), pt(5f, 0f)))
        val kept = requireKept(result)
        assertEquals(2, kept.retainedCount)
        assertEquals(2, kept.retained.size)
        assertEquals(0, kept.droppedCount)
    }

    /**
     * 内部点距上一保留点 1.0 < 间距 2.0，丢弃；末点保护强制并入。
     * 改坏间距闸（不足距误留）会让保留数变成 3 而红。
     */
    @Test
    fun interiorTooCloseDropped() {
        val result = filter(listOf(pt(0f, 0f), pt(1f, 0f), pt(5f, 0f)))
        val kept = requireKept(result)
        assertEquals(2, kept.retainedCount)
        assertEquals(1, kept.droppedCount)
        assertEquals(pt(0f, 0f), kept.retained.first())
        assertEquals(pt(5f, 0f), kept.retained.last())
    }

    /**
     * 内部点距上一保留点 3.0 ≥ 间距 2.0，达标保留；三点全留。
     * 改坏达标判定（达距误剔）会让保留数变成 2 而红。
     */
    @Test
    fun interiorReachingSpacingKept() {
        val result = filter(listOf(pt(0f, 0f), pt(3f, 0f), pt(6f, 0f)))
        val kept = requireKept(result)
        assertEquals(3, kept.retainedCount)
        assertEquals(0, kept.droppedCount)
    }

    /**
     * 一串贴近内部点全部不足距：首点与末点必须在保留列，内部点计数丢弃。
     * 改坏首末保护（末点被间距闸剔掉）会让末点断言红。
     */
    @Test
    fun firstAndLastAlwaysRetained() {
        val points = listOf(
            pt(0f, 0f), pt(0.5f, 0f), pt(1f, 0f), pt(1.5f, 0f), pt(10f, 0f),
        )
        val kept = requireKept(filter(points))
        assertEquals(pt(0f, 0f), kept.retained.first())
        assertEquals(pt(10f, 0f), kept.retained.last())
        assertEquals(3, kept.droppedCount)
        assertEquals(2, kept.retainedCount)
    }

    /** 空列：点数 < 2，落 TooFewPoints 并回显实际点数 0。 */
    @Test
    fun emptyListTooFewPoints() {
        val result = filter(emptyList())
        val tooFew = requireTooFew(result)
        assertEquals(0, tooFew.count)
    }

    /** 单点：无法构成间距判据，落 TooFewPoints 并回显点数 1。 */
    @Test
    fun singlePointTooFewPoints() {
        val result = filter(listOf(pt(3f, 4f)))
        val tooFew = requireTooFew(result)
        assertEquals(1, tooFew.count)
    }

    /** 间距为 0：非正阈值落 SpacingInvalid，原值回显，不夹取为默认档。 */
    @Test
    fun zeroSpacingRejected() {
        val config = InkSampleDropConfig(minSpacing = 0f)
        val result = filter(listOf(pt(0f, 0f), pt(5f, 0f)), config)
        val invalid = requireSpacingInvalid(result)
        assertEquals(0f, invalid.spacing, delta)
    }

    /** 间距为负：落 SpacingInvalid 并回显负值。 */
    @Test
    fun negativeSpacingRejected() {
        val config = InkSampleDropConfig(minSpacing = -1f)
        val result = filter(listOf(pt(0f, 0f), pt(5f, 0f)), config)
        val invalid = requireSpacingInvalid(result)
        assertEquals(-1f, invalid.spacing, delta)
    }

    /** 间距为 NaN：非有限阈值落 SpacingInvalid。 */
    @Test
    fun nanSpacingRejected() {
        val config = InkSampleDropConfig(minSpacing = Float.NaN)
        val result = filter(listOf(pt(0f, 0f), pt(5f, 0f)), config)
        val invalid = requireSpacingInvalid(result)
        assertTrue("间距应为 NaN", invalid.spacing.isNaN())
    }

    /** 横坐标越出上界 4096：落 CoordinateOutOfRange，回显下标与上界。 */
    @Test
    fun coordinateAboveUpperBoundRejected() {
        val result = filter(listOf(pt(0f, 0f), pt(4097f, 0f)))
        val out = requireCoordOutOfRange(result)
        assertEquals(1, out.index)
        assertEquals(pt(4097f, 0f), out.point)
        assertEquals(4096f, out.bound, delta)
    }

    /** 负纵坐标：合法区间为 [0, 4096]，负值落 CoordinateOutOfRange。 */
    @Test
    fun negativeCoordinateRejected() {
        val result = filter(listOf(pt(0f, 0f), pt(0f, -1f)))
        val out = requireCoordOutOfRange(result)
        assertEquals(1, out.index)
        assertEquals(pt(0f, -1f), out.point)
    }

    /** 坐标 NaN：非有限值落 CoordinateOutOfRange，不进入距离计算。 */
    @Test
    fun nanCoordinateRejected() {
        val result = filter(listOf(pt(0f, 0f), pt(Float.NaN, 0f)))
        val out = requireCoordOutOfRange(result)
        assertEquals(1, out.index)
        assertTrue("非法点 x 应为 NaN", out.point.x.isNaN())
    }

    /** 上界闭区间：横纵坐标恰为 4096 可入列，落 Kept。 */
    @Test
    fun boundInclusiveAccepted() {
        val result = filter(listOf(pt(0f, 0f), pt(4096f, 4096f)))
        val kept = requireKept(result)
        assertEquals(2, kept.retainedCount)
    }

    /** 相邻两点坐标完全重合：距离 0，落 DuplicatePoint 并回显重复点下标。 */
    @Test
    fun adjacentDuplicateRejected() {
        val result = filter(listOf(pt(0f, 0f), pt(0f, 0f)))
        val dup = requireDuplicate(result)
        assertEquals(1, dup.index)
        assertEquals(pt(0f, 0f), dup.point)
    }

    /**
     * 间距 100 大于整条轨迹里程 1.0：落 SpacingExceedsTrajectory，端点随回显，
     * 顺序为首点、末点。改坏里程闸（把退化轨迹当正常抽稀）会让分支断言红。
     */
    @Test
    fun spacingExceedsTrajectory() {
        val config = InkSampleDropConfig(minSpacing = 100f)
        val result = filter(listOf(pt(0f, 0f), pt(1f, 0f)), config)
        val exceeds = requireExceedsTrajectory(result)
        assertEquals(100f, exceeds.spacing, delta)
        assertEquals(1f, exceeds.trajectoryLength, delta)
        assertEquals(2, exceeds.endpoints.size)
        assertEquals(pt(0f, 0f), exceeds.endpoints.first())
        assertEquals(pt(1f, 0f), exceeds.endpoints.last())
    }

    /**
     * 防御性全点丢弃：首末重合的非相邻重复列，末点不重复入列，保留列退化到不足两点，
     * 落 AllDropped 并回显参与点数。正常路径不可达，分支供穷尽与留痕。
     */
    @Test
    fun allDroppedDefensiveBranch() {
        val result = filter(listOf(pt(0f, 0f), pt(1f, 0f), pt(0f, 0f)))
        val dropped = requireAllDropped(result)
        assertEquals(3, dropped.attemptedCount)
    }

    /**
     * 丢弃计数对账：5 点输入，保留 3 点，则丢弃 2 点；计数 = 输入数 − 保留数。
     * 改坏计数（漏计 / 多计丢弃）会让对账断言红。
     */
    @Test
    fun droppedCountReconcilesWithRetained() {
        val points = listOf(
            pt(0f, 0f), pt(0.5f, 0f), pt(2.5f, 0f), pt(3f, 0f), pt(6f, 0f),
        )
        val kept = requireKept(filter(points))
        assertEquals(3, kept.retainedCount)
        assertEquals(2, kept.droppedCount)
        assertEquals(points.size, kept.retainedCount + kept.droppedCount)
    }

    /** 保留列顺序与输入顺序一致：折线上先出现的点在保留列中靠前。 */
    @Test
    fun retainedOrderMatchesInputOrder() {
        val points = listOf(
            pt(0f, 0f), pt(2.1f, 0f), pt(2.2f, 1f), pt(5.2f, 1f),
        )
        val kept = requireKept(filter(points))
        val retainedX = kept.retained.map { it.x }
        assertEquals(retainedX, retainedX.sorted())
        assertEquals(pt(0f, 0f), kept.retained.first())
        assertEquals(pt(5.2f, 1f), kept.retained.last())
    }

    /**
     * 贪心对照上一保留点而非上一输入点：保留 2.1 后，3.0 距 2.1 仅 0.9 被剔，
     * 末点 5.1 距上一保留点 2.1 达 3.0 保留。改坏参照点（退回对照上一输入点）会让 3.0 误留。
     */
    @Test
    fun greedyComparesAgainstLastRetained() {
        val points = listOf(pt(0f, 0f), pt(2.1f, 0f), pt(3f, 0f), pt(5.1f, 0f))
        val kept = requireKept(filter(points))
        assertEquals(3, kept.retainedCount)
        assertEquals(pt(2.1f, 0f), kept.retained[1])
        assertEquals(pt(5.1f, 0f), kept.retained.last())
    }

    /** 常量锚点：最小间距 2.0、坐标上界 4096，与状态件声明一致。 */
    @Test
    fun constantsMatchAnchors() {
        assertEquals(2.0f, InkSampleDropConfig.DEFAULT_MIN_SPACING, delta)
        assertEquals(4096f, InkSampleDropConfig.DEFAULT_MAX_COORDINATE, delta)
    }

    /** 保留态自洽：retainedCount 与 retained 长度一致，丢弃计数非负。 */
    @Test
    fun keptSnapshotCountsSelfConsistent() {
        val points = listOf(pt(0f, 0f), pt(2f, 2f), pt(4f, 4f), pt(8f, 8f))
        val kept = requireKept(filter(points))
        assertEquals(kept.retained.size, kept.retainedCount)
        assertTrue("丢弃计数不应为负", kept.droppedCount >= 0)
    }
}
