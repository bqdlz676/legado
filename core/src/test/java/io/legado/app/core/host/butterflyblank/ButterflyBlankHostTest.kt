package io.legado.app.core.host.butterflyblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ButterflyBlankHost 单测：六种空态逐一覆盖，另测边界等值、部分 NaN、幂等与汇总口径。
 * 疏密用两点距离构造：两点集合的最近邻距离即相互距离，可直接反推阈值归属。
 */
class ButterflyBlankHostTest {

    private val host = ButterflyBlankHost()

    /** 构造研判点位；测试间独立生成，不共享可变列表。 */
    private fun pt(x: Double, y: Double): BlankPoint = BlankPoint(x, y)

    @Test
    fun emptyPoints_returnEmptyStatus() {
        // 空采样归 EMPTY，点数 0，返回对象非空。
        val frame = host.handle(emptyList(), "f1")
        assertEquals(BlankStatus.EMPTY, frame.status)
        assertEquals(BlankCode.EMPTY, frame.errorCode)
    }

    @Test
    fun singlePoint_returnSingleStatus() {
        // 单只归 SINGLE；没有邻接关系，最近邻距离记 0。
        val frame = host.handle(listOf(pt(3.0, 4.0)), "f2")
        assertEquals(BlankStatus.SINGLE, frame.status)
        assertEquals(0.0, frame.neighborDistance, 1e-9)
    }

    @Test
    fun stillPoints_returnStillStatus() {
        // 多点坐标重合归 STILL，不按极密重复归类；静止与极密口径分开。
        val frame = host.handle(listOf(pt(2.0, 2.0), pt(2.0, 2.0), pt(2.0, 2.0)), "f3")
        assertEquals(BlankStatus.STILL, frame.status)
    }

    @Test
    fun allNan_returnAllNanStatus() {
        // 坐标全 NaN 归 ALL_NAN，不进距离公式，不产生 NaN 距离。
        val frame = host.handle(listOf(pt(Double.NaN, Double.NaN), pt(Double.NaN, 0.0)), "f4")
        assertEquals(BlankStatus.ALL_NAN, frame.status)
        assertTrue(frame.neighborDistance == 0.0)
    }

    @Test
    fun tightCluster_returnDenseStatus() {
        // 点位挤在 0.2 范围内，平均最近邻距离低于密阈值，归极密。
        val frame = host.handle(listOf(pt(0.0, 0.0), pt(0.2, 0.0), pt(0.1, 0.1)), "f5")
        assertEquals(BlankStatus.DENSE, frame.status)
    }

    @Test
    fun scatteredPoints_returnSparseStatus() {
        // 两点相距 30，超过疏阈值，归极疏。
        val frame = host.handle(listOf(pt(0.0, 0.0), pt(30.0, 0.0)), "f6")
        assertEquals(BlankStatus.SPARSE, frame.status)
    }

    @Test
    fun normalSpacing_returnNormalStatus() {
        // 两点相距 5，落在疏密阈值之间，归正常。
        val frame = host.handle(listOf(pt(0.0, 0.0), pt(5.0, 0.0)), "f7")
        assertEquals(BlankStatus.NORMAL, frame.status)
    }

    @Test
    fun partialNan_continuesWithFiniteSubset() {
        // 部分 NaN 不崩：剔坏点后按有限子集研判，同时打 PARTIAL_NAN 错误码。
        val frame = host.handle(listOf(pt(0.0, 0.0), pt(Double.NaN, Double.NaN)), "f8")
        assertEquals(BlankCode.PARTIAL_NAN, frame.errorCode)
        assertEquals(1, frame.pointCount)
    }

    @Test
    fun handle_isIdempotent() {
        // 同一批点位连续研判两次类别与距离一致；Host 无状态，不残留上一帧结果。
        val points = listOf(pt(0.0, 0.0), pt(5.0, 0.0))
        val first = host.handle(points, "f9")
        val second = host.handle(points, "f9")
        assertEquals(first.status, second.status)
        assertEquals(first.neighborDistance, second.neighborDistance, 1e-9)
    }

    @Test
    fun neighborDistance_twoPointsEqualsEuclidean() {
        // 两点集合的最近邻距离就是欧氏距离；核对距离口径，防止被曼哈顿距离替代。
        val frame = host.handle(listOf(pt(0.0, 0.0), pt(3.0, 4.0)), "f10")
        assertEquals(5.0, frame.neighborDistance, 1e-9)
    }

    @Test
    fun frameId_isPreservedInResult() {
        // 帧标识原样回传，上层靠它把研判结果对回原始采集帧。
        val frame = host.handle(listOf(pt(1.0, 1.0)), "frame-123")
        assertEquals("frame-123", frame.frameId)
    }

    @Test
    fun tallyCounts_eachStatusTalliedCorrectly() {
        // 汇总后各类别计数与输入一一对应，缺档补 0。
        val frames = listOf(
            host.handle(listOf(pt(0.0, 0.0)), "a"),
            host.handle(listOf(pt(0.0, 0.0), pt(5.0, 0.0)), "b"),
            host.handle(listOf(pt(0.0, 0.0), pt(5.0, 0.0)), "c")
        )
        val tally = ButterflyBlankStats().tally(frames)
        assertEquals(1, tally.counts[BlankStatus.SINGLE])
        assertEquals(2, tally.counts[BlankStatus.NORMAL])
    }

    @Test
    fun tallyAnomalyRatio_nonNormalOverTotal() {
        // 异常占比等于非正常帧数除以总帧数；一异常两正常时占比为 1/3。
        val frames = listOf(
            host.handle(emptyList(), "a"),
            host.handle(listOf(pt(0.0, 0.0), pt(5.0, 0.0)), "b"),
            host.handle(listOf(pt(0.0, 0.0), pt(5.0, 0.0)), "c")
        )
        val tally = ButterflyBlankStats().tally(frames)
        assertEquals(1.0 / 3.0, tally.anomalyRatio, 1e-9)
    }

    @Test
    fun tallyEmptyList_returnsZeroedObject() {
        // 汇总空列表回零值对象，错误码 EMPTY，绝不返回 null。
        val tally = ButterflyBlankStats().tally(emptyList())
        assertEquals(0, tally.normalCount)
        assertEquals(BlankCode.EMPTY, tally.errorCode)
    }

    @Test
    fun hugeCoordinates_classifyWithoutCrash() {
        // 极大坐标不抛异常，按距离落档；压力输入也要有确定类别。
        val frame = host.handle(listOf(pt(0.0, 0.0), pt(1.0e9, 0.0)), "f11")
        assertEquals(BlankStatus.SPARSE, frame.status)
    }

    @Test
    fun denseBoundaryEquality_belongsToDense() {
        // 等值归属：平均最近邻距离等于密阈值即判极密，口径为小于等于。
        val frame = host.handle(listOf(pt(0.0, 0.0), pt(BlankBound.DENSE_NEIGHBOR, 0.0)), "f12")
        assertEquals(BlankStatus.DENSE, frame.status)
    }

    @Test
    fun sparseBoundaryEquality_belongsToSparse() {
        // 等值归属：距离等于疏阈值即判极疏，口径为大于等于。
        val frame = host.handle(listOf(pt(0.0, 0.0), pt(BlankBound.SPARSE_NEIGHBOR, 0.0)), "f13")
        assertEquals(BlankStatus.SPARSE, frame.status)
    }

    @Test
    fun healthyBatch_whenAnomalyRatioLow() {
        // 异常占比低于阈值判健康；三帧全正常时占比 0，应放行。
        val frames = listOf(
            host.handle(listOf(pt(0.0, 0.0), pt(5.0, 0.0)), "a"),
            host.handle(listOf(pt(1.0, 1.0), pt(6.0, 1.0)), "b")
        )
        val tally = ButterflyBlankStats().tally(frames)
        assertTrue(ButterflyBlankStats().isHealthy(tally))
    }
}
