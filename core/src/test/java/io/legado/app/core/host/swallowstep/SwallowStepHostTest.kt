package io.legado.app.core.host.swallowstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SwallowStepHost 单测：覆盖五阶落档、边界等值归属、0/1/NaN/坏时间戳、幂等与统计口径。
 * 速度用总距离除以总时间构造：dt 固定 10，位移直接按目标速率反推，便于核对边界值。
 */
class SwallowStepHostTest {

    private val host = SwallowStepHost()

    /** 构造轨迹点；测试内不共享可变轨迹，每份输入独立生成。 */
    private fun pt(t: Double, x: Double, y: Double): TrackPoint = TrackPoint(t, x, y)

    /** 按目标速率造两点轨迹：dt=10，位移 = 速率 × 10，保证速率可反推核对。 */
    private fun trackAtSpeed(speed: Double): List<TrackPoint> =
        listOf(pt(0.0, 0.0, 0.0), pt(10.0, speed * 10.0, 0.0))

    @Test
    fun emptyTrack_returnEmptyCode() {
        // 空轨迹走 EMPTY，档位兜底 REST，返回对象非空。
        val report = host.classify(emptyList())
        assertEquals(StepCode.EMPTY, report.errorCode)
        assertEquals(StepLevel.REST, report.level)
    }

    @Test
    fun singlePoint_restWithZeroSegments() {
        // 单点是边界情形：无线段可算，速率 0 落栖档，段数为 0。
        val report = host.classify(listOf(pt(0.0, 3.0, 4.0)))
        assertEquals(StepCode.OK, report.errorCode)
        assertEquals(StepLevel.REST, report.level)
        assertEquals(0, report.segmentCount)
    }

    @Test
    fun stillPoints_restAtZeroSpeed() {
        // 坐标完全不变即静止，速率 0，落栖档；静止与单点口径一致。
        val report = host.classify(listOf(pt(0.0, 2.0, 2.0), pt(10.0, 2.0, 2.0)))
        assertEquals(StepLevel.REST, report.level)
        assertEquals(0.0, report.speed, 1e-9)
    }

    @Test
    fun slowMovement_fallsToStand() {
        // 速率 0.10 介于 B1 与 B2 之间，自立档。
        val report = host.classify(trackAtSpeed(0.10))
        assertEquals(StepLevel.STAND, report.level)
    }

    @Test
    fun normalWalking_fallsToWalk() {
        // 速率 0.40 介于 B2 与 B3 之间，自行档。
        val report = host.classify(trackAtSpeed(0.40))
        assertEquals(StepLevel.WALK, report.level)
    }

    @Test
    fun fastGlide_fallsToGlide() {
        // 速率 1.00 介于 B3 与 B4 之间，落翔档。
        val report = host.classify(trackAtSpeed(1.00))
        assertEquals(StepLevel.GLIDE, report.level)
    }

    @Test
    fun sprintMovement_fallsToRush() {
        // 速率 2.00 超过 B4，落疾档。
        val report = host.classify(trackAtSpeed(2.00))
        assertEquals(StepLevel.RUSH, report.level)
    }

    @Test
    fun boundaryB1Equality_belongsToUpperStand() {
        // 等值归属写死：速率等于 B1 归上一档 STAND，区间左闭右开。
        val report = host.classify(trackAtSpeed(StepBound.B1))
        assertEquals(StepLevel.STAND, report.level)
        assertEquals(StepBound.B1, report.speed, 1e-9)
    }

    @Test
    fun boundaryB4Equality_belongsToUpperRush() {
        // 等值归属写死：速率等于 B4 归上一档 RUSH，不留在翔档。
        val report = host.classify(trackAtSpeed(StepBound.B4))
        assertEquals(StepLevel.RUSH, report.level)
    }

    @Test
    fun boundaryB2Equality_belongsToUpperWalk() {
        // 补测 B2 等值：等于 B2 归 WALK，确认整条左闭右开口径一致。
        assertEquals(StepLevel.WALK, host.levelOf(StepBound.B2))
    }

    @Test
    fun nanCoordinate_returnNonFiniteCode() {
        // 坐标含 NaN 判 NON_FINITE；NaN 速率会让落档结果不可信，必须提前拦下。
        val report = host.classify(listOf(pt(0.0, Double.NaN, 0.0), pt(10.0, 1.0, 0.0)))
        assertEquals(StepCode.NON_FINITE, report.errorCode)
    }

    @Test
    fun nonPositiveTimeDelta_returnBadTimeCode() {
        // 时间差为 0 说明时间戳重复，速率不可计算，打 BAD_TIME 而不是除零崩溃。
        val report = host.classify(listOf(pt(0.0, 0.0, 0.0), pt(0.0, 1.0, 0.0)))
        assertEquals(StepCode.BAD_TIME, report.errorCode)
    }

    @Test
    fun classify_isIdempotent() {
        // 同一轨迹连续判定两次结果一致；Host 无状态，不残留上一条轨迹的累加值。
        val track = trackAtSpeed(0.40)
        val first = host.classify(track)
        val second = host.classify(track)
        assertEquals(first.level, second.level)
        assertEquals(first.speed, second.speed, 1e-9)
    }

    @Test
    fun averageSpeed_matchesTotalDistanceOverTime() {
        // 平均速率等于总位移除以总时长；两段轨迹分别核对，防止口径改成逐段平均。
        val track = listOf(pt(0.0, 0.0, 0.0), pt(5.0, 3.0, 0.0), pt(10.0, 3.0, 4.0))
        val report = host.classify(track)
        // 总距离/总时间（KDoc:7）：段1 路径长 √(3²+0)=3、段2 √(0+4²)=4，合计 7；时长 5+5=10，speed=0.7。
        assertEquals(0.7, report.speed, 1e-6)
    }

    @Test
    fun statsCounts_eachLevelTalliedCorrectly() {
        // 汇总后各档计数与输入一一对应，缺档补 0，展示层不会取到缺 key。
        val reports = listOf(
            host.classify(trackAtSpeed(0.0)),
            host.classify(trackAtSpeed(0.40)),
            host.classify(trackAtSpeed(0.40))
        )
        val stats = SwallowStepStats().summarize(reports)
        assertEquals(1, stats.counts[StepLevel.REST])
        assertEquals(2, stats.counts[StepLevel.WALK])
    }

    @Test
    fun statsDominant_picksMostFrequentLevel() {
        // 主档取计数最多者；两条行档压过一条栖档，主档应为行。
        val reports = listOf(
            host.classify(trackAtSpeed(0.0)),
            host.classify(trackAtSpeed(0.40)),
            host.classify(trackAtSpeed(0.40))
        )
        assertEquals(StepLevel.WALK, SwallowStepStats().summarize(reports).dominant)
    }

    @Test
    fun statsTransitionCount_countsAdjacentChanges() {
        // 相邻档位不同记一次切换；栖→行→行只算 1 次，连续同档不重复计。
        val reports = listOf(
            host.classify(trackAtSpeed(0.0)),
            host.classify(trackAtSpeed(0.40)),
            host.classify(trackAtSpeed(0.40))
        )
        assertEquals(1, SwallowStepStats().summarize(reports).transitionCount)
    }

    @Test
    fun statsEmptyList_returnsZeroedObject() {
        // 汇总空列表回零值对象，主档兜底 REST，错误码 EMPTY，绝不返回 null。
        val stats = SwallowStepStats().summarize(emptyList())
        assertEquals(0, stats.transitionCount)
        assertEquals(StepCode.EMPTY, stats.errorCode)
    }

    @Test
    fun statsTieDominant_takesLowerCodeLevel() {
        // 平票取 code 较小档位：栖与立各两条时主档为栖，结果不随输入顺序漂移。
        val reports = listOf(
            host.classify(trackAtSpeed(0.0)),
            host.classify(trackAtSpeed(0.0)),
            host.classify(trackAtSpeed(0.10)),
            host.classify(trackAtSpeed(0.10))
        )
        assertEquals(StepLevel.REST, SwallowStepStats().summarize(reports).dominant)
    }

    @Test
    fun hugeSpeed_fallsToRushWithoutCrash() {
        // 极大速率不抛异常，落疾档；边界压力输入也要有确定结果。
        val report = host.classify(trackAtSpeed(1.0e9))
        assertEquals(StepLevel.RUSH, report.level)
        assertTrue(report.speed > StepBound.B4)
    }
}
