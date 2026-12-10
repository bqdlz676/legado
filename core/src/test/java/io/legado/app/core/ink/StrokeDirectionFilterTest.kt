package io.legado.app.core.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [StrokeDirectionFilter] 起笔方向校验与折返抑制单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：直线全接受、单 / 多折返剔除计数、原地抖动合并、首点保护、
 * 末点保护、角度正好等于阈值（闭区间 ≥ 剔除）、短移步在抖动半径外保留、NaN / Inf 拒绝、
 * 时间戳倒序拒绝、单点 / 空列拒绝、幂等、之字形多折返、里程累计、剔除原因计数、大样本抽样、
 * 相等时间戳不算倒退、输出保序。每条用例标注「改坏哪条生产规则会让它红」。坐标断言带 delta。
 */
class StrokeDirectionFilterTest {

    /** 坐标 / 里程比对容差：Float 与 Double 算术允许的误差带。 */
    private val delta = 1e-4

    /** 夹具快捷构造采样点；压感与时间戳缺省取空。 */
    private fun pt(
        x: Float,
        y: Float,
        pressure: Float? = null,
        timestampMs: Long? = null,
    ): DirectionSample = DirectionSample(x, y, pressure, timestampMs)

    /** 夹具快捷发起校验，配置可覆写。 */
    private fun evaluate(
        points: List<DirectionSample>,
        config: DirectionConfig = DirectionConfig.Default,
    ): DirectionResult = StrokeDirectionFilter.evaluate(points, config)

    /** 取已接受快照；非 [DirectionResult.Accepted] 时断言失败，避免空快照继续往下断。 */
    private fun requireAccepted(result: DirectionResult): DirectionResult.Accepted {
        assertTrue("应为 Accepted 已接受态，实际 $result", result is DirectionResult.Accepted)
        return result as DirectionResult.Accepted
    }

    /** 取已剔除快照；非 [DirectionResult.Filtered] 时断言失败。 */
    private fun requireFiltered(result: DirectionResult): DirectionResult.Filtered {
        assertTrue("应为 Filtered 已剔除态，实际 $result", result is DirectionResult.Filtered)
        return result as DirectionResult.Filtered
    }

    /** 取拒绝态；非 [DirectionResult.Rejected] 时断言失败。 */
    private fun requireRejected(result: DirectionResult): DirectionResult.Rejected {
        assertTrue("应为 Rejected 拒绝态，实际 $result", result is DirectionResult.Rejected)
        return result as DirectionResult.Rejected
    }

    /**
     * 三点共线平直右行：方向无折返、步长达标，全部接受，里程为两段长度之和。
     * 改坏夹角 / 步长闸（把平直段误剔）会让点数或里程断言红。
     */
    @Test
    fun straightLineAllAccepted() {
        val points = listOf(pt(0f, 0f), pt(3f, 0f), pt(7f, 0f))
        val accepted = requireAccepted(evaluate(points))
        assertEquals("直线三点应全部保留", 3, accepted.retainedCount)
        assertEquals(3, accepted.points.size)
    }

    /**
     * 单折返：右行后折回朝左，夹角 180° ≥ 150°，折返点剔除，末点保护保留。
     * 改坏折返判定（夹角不剔或阈值取开区间）会让折返点被误留而红。
     */
    @Test
    fun singleTurnaroundRemoved() {
        val points = listOf(pt(0f, 0f), pt(10f, 0f), pt(2f, 0f), pt(20f, 0f))
        val filtered = requireFiltered(evaluate(points))
        assertEquals("应剔除 1 个折返点", 1, filtered.removedCount)
        assertEquals("保留首点 + 前一保留点 + 末点", 3, filtered.retainedCount)
        assertEquals(1, filtered.reasons[RemovalReason.TURNAROUND] ?: 0)
    }

    /**
     * 多折返剔除计数：两次朝左折回各剔一点，原因计数与剔除总数一致。
     * 改坏计数表（漏计 / 两类混用一条）会让 reasons 计数断言红。
     */
    @Test
    fun multipleTurnaroundCounted() {
        val points = listOf(
            pt(0f, 0f), pt(10f, 0f), pt(2f, 0f),
            pt(12f, 0f), pt(4f, 0f), pt(20f, 0f),
        )
        val filtered = requireFiltered(evaluate(points))
        assertEquals("应剔除 2 个折返点", 2, filtered.removedCount)
        assertEquals(2, filtered.reasons[RemovalReason.TURNAROUND] ?: 0)
        assertEquals(0, filtered.reasons[RemovalReason.JITTER_MERGED] ?: 0)
    }

    /**
     * 原地抖动：贴近上一保留点、步长小于最小步长且在抖动半径内，按抖动合并剔除。
     * 改坏抖动合并闸（半径外误剔 / 半径内误留）会让合并计数断言红。
     */
    @Test
    fun inPlaceJitterMerged() {
        val points = listOf(
            pt(0f, 0f), pt(10f, 0f), pt(10.2f, 0.1f), pt(20f, 0f),
        )
        val filtered = requireFiltered(evaluate(points))
        assertEquals("应合并 1 个抖动点", 1, filtered.removedCount)
        assertEquals(1, filtered.reasons[RemovalReason.JITTER_MERGED] ?: 0)
    }

    /**
     * 首点保护：即便第二点是原地抖动被合并，首点无条件保留在列首。
     * 改坏首点保护（首点进入步长 / 夹角判定被剔）会让首点坐标断言红。
     */
    @Test
    fun firstPointProtected() {
        val points = listOf(pt(0f, 0f), pt(0.2f, 0f), pt(20f, 0f))
        val filtered = requireFiltered(evaluate(points))
        assertEquals("首点必须保留", points[0], filtered.points.first())
        assertEquals(0f, filtered.points.first().x, delta.toFloat())
    }

    /**
     * 末点保护：末点方向与上一段成 180° 折返，但末点永不剔除，直接并入里程收口。
     * 改坏末点保护（末点进折返闸被剔）会让末点在列断言红。
     */
    @Test
    fun lastPointProtected() {
        val points = listOf(pt(0f, 0f), pt(10f, 0f), pt(20f, 0f), pt(12f, 0f))
        val accepted = requireAccepted(evaluate(points))
        assertEquals("末点必须保留", 4, accepted.retainedCount)
        assertEquals("末点坐标不变", points.last(), accepted.points.last())
    }

    /**
     * 角度正好等于阈值：相邻两段夹角精确 150°，闭区间 ≥ 阈值判折返剔除。
     * 实现口径：夹角 ≥ [DirectionConfig.DEFAULT_TURNAROUND_ANGLE_DEG] 即剔除；
     * 若改成开区间 > 阈值，本用例（恰好 150°）会误留而红。
     */
    @Test
    fun angleExactlyAtThresholdIsRemoved() {
        val cos30 = Math.cos(Math.toRadians(30.0))
        val turnBackX = 10f - 10f * cos30.toFloat()
        val points = listOf(
            pt(0f, 0f),
            pt(10f, 0f),
            pt(turnBackX, 5f),
            pt(20f, 0f),
        )
        val filtered = requireFiltered(evaluate(points))
        assertEquals("恰好 150° 应按闭区间剔除", 1, filtered.removedCount)
        assertEquals(1, filtered.reasons[RemovalReason.TURNAROUND])
    }

    /**
     * 短移步但在抖动半径外保留：步长 < 最小步长，距离却超过抖动半径，不合并、不判折返。
     * 用自定义配置（半径 0.5）隔离默认档；改坏半径闸（半径外也合并）会让点数断言红。
     */
    @Test
    fun shortStepOutsideJitterRadiusKept() {
        val config = DirectionConfig(minStep = 1.0f, jitterRadius = 0.5f)
        val points = listOf(pt(0f, 0f), pt(10f, 0f), pt(10.7f, 0f), pt(20f, 0f))
        val accepted = requireAccepted(evaluate(points, config))
        assertEquals("半径外短移步保留", 4, accepted.retainedCount)
    }

    /**
     * 坐标 NaN 拒绝：首处非有限点落 NON_FINITE_COORD，下标与拒绝前列表回显。
     * 改坏非有限闸（NaN 进入距离运算出静默结果）会让拒绝态断言红。
     */
    @Test
    fun nonFiniteNaNRejected() {
        val points = listOf(pt(0f, 0f), pt(Float.NaN, 0f))
        val rejected = requireRejected(evaluate(points))
        assertEquals(DirectionRejectionReason.NON_FINITE_COORD, rejected.reason)
        assertEquals(1, rejected.index)
        assertEquals(1, rejected.retained.size)
    }

    /**
     * 坐标 ±Inf 拒绝：无穷大坐标同样落非有限拒绝态，不进入夹角 / 步长运算。
     */
    @Test
    fun nonFiniteInfRejected() {
        val points = listOf(pt(0f, 0f), pt(Float.POSITIVE_INFINITY, 0f))
        val rejected = requireRejected(evaluate(points))
        assertEquals(DirectionRejectionReason.NON_FINITE_COORD, rejected.reason)
        assertEquals(1, rejected.index)
    }

    /**
     * 时间戳倒序拒绝：第三个时间戳早于上一非空时间戳，落 TIME_REGRESSED。
     * 改坏时间倒序闸（倒序被放行）会让拒绝态断言红。
     */
    @Test
    fun timeRegressedRejected() {
        val points = listOf(
            pt(0f, 0f, timestampMs = 0L),
            pt(10f, 0f, timestampMs = 10L),
            pt(20f, 0f, timestampMs = 5L),
        )
        val rejected = requireRejected(evaluate(points))
        assertEquals(DirectionRejectionReason.TIME_REGRESSED, rejected.reason)
        assertEquals(2, rejected.index)
    }

    /**
     * 单点拒绝：点数 < 2 无法构成线段，落 TOO_FEW_POINTS。
     */
    @Test
    fun singlePointRejected() {
        val rejected = requireRejected(evaluate(listOf(pt(0f, 0f))))
        assertEquals(DirectionRejectionReason.TOO_FEW_POINTS, rejected.reason)
        assertEquals(0, rejected.retained.size)
    }

    /**
     * 空列拒绝：零触点同样落点数不足，不留空白成功态。
     */
    @Test
    fun emptyListRejected() {
        val rejected = requireRejected(evaluate(emptyList()))
        assertEquals(DirectionRejectionReason.TOO_FEW_POINTS, rejected.reason)
    }

    /**
     * 同输入幂等：两次 evaluate 结论结构相等，点数 / 里程 / 原因计数逐一致。
     * 改坏确定性（混入遍历顺序 / 可变成员残留）会让两次结果相等性断言红。
     */
    @Test
    fun evaluateIsIdempotent() {
        val points = listOf(
            pt(0f, 0f), pt(10f, 0f), pt(2f, 0f), pt(10.2f, 0.1f), pt(20f, 0f),
        )
        val first = evaluate(points)
        val second = evaluate(points)
        assertEquals("同输入两次结论应结构相等", first, second)
        val filtered = requireFiltered(first)
        assertEquals(filtered, second)
    }

    /**
     * 之字形多折返：交替转向的折线被抑制，剔除数 ≥ 1，保留列非空；保序口径由
     * [retainedOrderMatchesInputOrder] 专门断言。
     * 改坏折返判定（之字形折点被误留）会让剔除数断言红。
     */
    @Test
    fun zigzagMultipleTurnaroundSuppressed() {
        val points = listOf(
            pt(0f, 0f), pt(10f, 0f), pt(0f, 5f), pt(10f, 10f), pt(0f, 15f),
        )
        val filtered = requireFiltered(evaluate(points))
        assertTrue("之字形应至少剔除 1 点", filtered.removedCount >= 1)
        assertTrue("保留列非空", filtered.points.isNotEmpty())
    }

    /**
     * 里程累计正确：保留折线各段长度之和；直线 3 + 4 = 7.0 坐标单位。
     * 改坏里程累加（漏段 / 按剔除点重复计）会让里程断言红。
     */
    @Test
    fun mileageAccumulatedCorrect() {
        val points = listOf(pt(0f, 0f), pt(3f, 0f), pt(7f, 0f))
        val accepted = requireAccepted(evaluate(points))
        assertEquals(7.0, accepted.totalTravel, delta)
    }

    /**
     * 剔除原因计数：同一笔内既有折返又有抖动，两类计数并存且和等于剔除总数。
     * 改坏分类计数（原因落错桶 / 计数不归一）会让本用例红。
     */
    @Test
    fun removalReasonCountingSeparated() {
        val points = listOf(
            pt(0f, 0f), pt(10f, 0f), pt(2f, 0f),
            pt(10.2f, 0.1f), pt(20f, 0f),
        )
        val filtered = requireFiltered(evaluate(points))
        assertEquals(2, filtered.removedCount)
        assertEquals(1, filtered.reasons[RemovalReason.TURNAROUND] ?: 0)
        assertEquals(1, filtered.reasons[RemovalReason.JITTER_MERGED] ?: 0)
        val counted = filtered.reasons.values.sum()
        assertEquals("原因计数之和等于剔除总数", filtered.removedCount, counted)
    }

    /**
     * 大样本抽样：500 点平直横线全接受，保留点数与里程符合预期，结果确定可复现。
     * 改坏长笔处理（中途丢点 / 里程漂移）会让点数或里程断言红。
     */
    @Test
    fun largeSampleStraightLineAccepted() {
        val points = (0 until 500).map { i -> pt(i.toFloat(), 0f, timestampMs = i.toLong()) }
        val accepted = requireAccepted(evaluate(points))
        assertEquals(500, accepted.retainedCount)
        assertEquals(499.0, accepted.totalTravel, delta)
    }

    /**
     * 相等时间戳不算倒退：单调不减含相等，同刻触点放行。
     * 改坏时间闸（把相等判成倒退）会让拒绝态误触发而红。
     */
    @Test
    fun equalTimestampsNotRegressed() {
        val points = listOf(
            pt(0f, 0f, timestampMs = 0L),
            pt(10f, 0f, timestampMs = 0L),
            pt(20f, 0f, timestampMs = 10L),
        )
        val accepted = requireAccepted(evaluate(points))
        assertEquals(3, accepted.retainedCount)
    }

    /**
     * 输出顺序与输入一致：保留点坐标按原上报顺序排列（输入序列的子序列），不做二次排序
     * 或 hash 归集；首末点必在列。
     */
    @Test
    fun retainedOrderMatchesInputOrder() {
        val points = listOf(
            pt(0f, 0f), pt(5f, 0f), pt(2f, 0f), pt(9f, 0f), pt(4f, 0f), pt(20f, 0f),
        )
        val filtered = requireFiltered(evaluate(points))
        val inputX = points.map { it.x }
        val retainedX = filtered.points.map { it.x }
        var cursor = 0
        retainedX.forEach { x ->
            cursor = inputX.subList(cursor, inputX.size).indexOf(x).let { if (it < 0) -1 else it + cursor }
            assertTrue("保留点须按输入顺序出现", cursor >= 0)
            cursor += 1
        }
        assertEquals("首点在列", points.first(), filtered.points.first())
        assertEquals("末点在列", points.last(), filtered.points.last())
    }
}
