package io.legado.app.ui.association

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB253 · 节点半径档位与标签贴圆几何单测：基线半径、度数递增、上下限夹取、度数上限夹回留痕、
 * 六类边界拒绝（空表 / 负度数 / 半径非正 / 倒挂 / 标签超直径 / 非有限与非正尺寸 / 重复 id / 配置负值）、
 * 贴圆锚点偏移、字典序稳定、幂等、复位事件、饱和计数，外加 reducer 事件迁移。
 *
 * 纯 JVM，不引平台 / 视图类型；断言既断状态类型与原因码，也断半径数值、有效度数、锚点偏移与计数。
 */
class NodeRadiusFitterTest {

    private fun node(
        id: String,
        degree: Int,
        labelWidth: Double = 10.0,
        labelHeight: Double = 4.0,
        text: String = "人物",
    ) = NodeRadiusInput(id, degree, labelWidth, labelHeight, text)

    private fun asFitted(state: NodeRadiusState) = state as NodeRadiusState.Fitted

    private fun asRejected(state: NodeRadiusState) = state as NodeRadiusState.Rejected

    private fun fitById(state: NodeRadiusState): Map<String, NodeRadiusFit> =
        asFitted(state).fits.associateBy { it.id }

    // ── 主路径：半径档位 ──

    @Test
    fun `单节点基线半径`() {
        val result = NodeRadiusFitter.fit(listOf(node("n1", degree = 0)))

        val fitted = asFitted(result)
        assertEquals(1, fitted.fits.size)
        val fit = fitted.fits.first()
        assertEquals(9.0, fit.radius, 1e-9)
        assertEquals(18.0, fit.diameter, 1e-9)
        assertEquals(RadiusSaturation.NORMAL, fit.saturation)
        assertEquals(0, fitted.saturatedCount)
    }

    @Test
    fun `度数升高半径随之增大`() {
        val zero = NodeRadiusFitter.fit(listOf(node("n1", degree = 0)))
        val one = NodeRadiusFitter.fit(listOf(node("n1", degree = 1)))

        assertEquals(9.0, asFitted(zero).fits.first().radius, 1e-9)
        assertEquals(9.6, asFitted(one).fits.first().radius, 1e-9)
    }

    @Test
    fun `半径上限夹取留痕封顶`() {
        val result = NodeRadiusFitter.fit(listOf(node("n1", degree = 11)))

        val fit = asFitted(result).fits.first()
        assertEquals(15.0, fit.radius, 1e-9)
        assertEquals(RadiusSaturation.CEIL_CLAMPED, fit.saturation)
    }

    @Test
    fun `半径下限夹取留痕托底`() {
        val config = NodeRadiusConfig(
            baseRadius = 10.0,
            perDegree = 0.1,
            minRadius = 12.0,
            maxRadius = 20.0,
        )
        val result = NodeRadiusFitter.fit(listOf(node("n1", degree = 0)), config)

        val fit = asFitted(result).fits.first()
        assertEquals(12.0, fit.radius, 1e-9)
        assertEquals(RadiusSaturation.FLOOR_CLAMPED, fit.saturation)
    }

    @Test
    fun `度数超上限夹回有效度数并留痕`() {
        val config = NodeRadiusConfig(
            baseRadius = 5.0,
            perDegree = 0.2,
            minRadius = 5.0,
            maxRadius = 40.0,
            degreeCap = 10,
        )
        val result = NodeRadiusFitter.fit(listOf(node("n1", degree = 20)), config)

        val fit = asFitted(result).fits.first()
        assertEquals(20, fit.degree)
        assertEquals(10, fit.effectiveDegree)
        assertEquals(7.0, fit.radius, 1e-9)
        assertEquals(RadiusSaturation.DEGREE_CAPPED, fit.saturation)
    }

    @Test
    fun `度数正好达上限不触发夹取留痕`() {
        val config = NodeRadiusConfig(
            baseRadius = 5.0,
            perDegree = 0.2,
            minRadius = 5.0,
            maxRadius = 40.0,
            degreeCap = 10,
        )
        val result = NodeRadiusFitter.fit(listOf(node("n1", degree = 10)), config)

        val fit = asFitted(result).fits.first()
        assertEquals(10, fit.effectiveDegree)
        assertEquals(RadiusSaturation.NORMAL, fit.saturation)
    }

    @Test
    fun `饱和计数只统计被夹节点`() {
        val result = NodeRadiusFitter.fit(
            listOf(node("hot", degree = 11), node("cold", degree = 0)),
        )

        val fitted = asFitted(result)
        assertEquals(1, fitted.saturatedCount)
        assertEquals(
            RadiusSaturation.CEIL_CLAMPED,
            fitById(result).getValue("hot").saturation,
        )
        assertEquals(
            RadiusSaturation.NORMAL,
            fitById(result).getValue("cold").saturation,
        )
    }

    // ── 标签贴圆锚点 ──

    @Test
    fun `标签落右方位锚点偏移外推留白`() {
        val result = NodeRadiusFitter.fit(listOf(node("n1", degree = 0, labelHeight = 4.0)))

        val anchor = asFitted(result).fits.first().labelAnchor
        assertEquals(LabelDirection.RIGHT, anchor.direction)
        assertEquals(15.0, anchor.offsetX, 1e-9)
        assertEquals(-2.0, anchor.offsetY, 1e-9)
    }

    @Test
    fun `标签宽未超直径正常落位`() {
        val result = NodeRadiusFitter.fit(
            listOf(node("n1", degree = 0, labelWidth = 17.0, labelHeight = 4.0)),
        )

        val fitted = asFitted(result)
        assertEquals(1, fitted.fits.size)
        assertEquals(18.0, fitted.fits.first().diameter, 1e-9)
    }

    // ── 边界拒绝：六类硬伤 ──

    @Test
    fun `节点数为零拒绝`() {
        val result = NodeRadiusFitter.fit(emptyList())

        val rejected = asRejected(result)
        assertEquals(NodeRadiusRejectReason.EMPTY_NODES, rejected.reason)
        assertNull(rejected.offenderId)
    }

    @Test
    fun `度数为负拒绝`() {
        val result = NodeRadiusFitter.fit(listOf(node("n1", degree = -1)))

        val rejected = asRejected(result)
        assertEquals(NodeRadiusRejectReason.NEGATIVE_DEGREE, rejected.reason)
        assertEquals("n1", rejected.offenderId)
    }

    @Test
    fun `半径下限为负拒绝`() {
        val config = NodeRadiusConfig(minRadius = -1.0)
        val result = NodeRadiusFitter.fit(listOf(node("n1", degree = 0)), config)

        val rejected = asRejected(result)
        assertEquals(NodeRadiusRejectReason.RADIUS_NON_POSITIVE, rejected.reason)
        assertNull(rejected.offenderId)
    }

    @Test
    fun `基线半径为零拒绝`() {
        val config = NodeRadiusConfig(baseRadius = 0.0)
        val result = NodeRadiusFitter.fit(listOf(node("n1", degree = 0)), config)

        assertEquals(
            NodeRadiusRejectReason.RADIUS_NON_POSITIVE,
            asRejected(result).reason,
        )
    }

    @Test
    fun `上下限倒挂拒绝`() {
        val config = NodeRadiusConfig(minRadius = 14.0, maxRadius = 12.0)
        val result = NodeRadiusFitter.fit(listOf(node("n1", degree = 0)), config)

        val rejected = asRejected(result)
        assertEquals(NodeRadiusRejectReason.INVERTED_BOUNDS, rejected.reason)
    }

    @Test
    fun `标签宽超节点直径拒绝带肇事节点`() {
        val result = NodeRadiusFitter.fit(
            listOf(node("n1", degree = 0, labelWidth = 20.0, labelHeight = 4.0)),
        )

        val rejected = asRejected(result)
        assertEquals(NodeRadiusRejectReason.LABEL_WIDER_THAN_DIAMETER, rejected.reason)
        assertEquals("n1", rejected.offenderId)
        assertTrue(rejected.detail.contains("20.0"))
    }

    @Test
    fun `标签宽非有限拒绝`() {
        val result = NodeRadiusFitter.fit(
            listOf(node("n1", degree = 0, labelWidth = Double.NaN)),
        )

        val rejected = asRejected(result)
        assertEquals(NodeRadiusRejectReason.NON_FINITE_VALUE, rejected.reason)
        assertEquals("n1", rejected.offenderId)
    }

    @Test
    fun `标签高非正拒绝`() {
        val result = NodeRadiusFitter.fit(
            listOf(node("n1", degree = 0, labelHeight = 0.0)),
        )

        val rejected = asRejected(result)
        assertEquals(NodeRadiusRejectReason.SIZE_NON_POSITIVE, rejected.reason)
        assertEquals("n1", rejected.offenderId)
    }

    @Test
    fun `重复节点id拒绝`() {
        val result = NodeRadiusFitter.fit(
            listOf(node("dup", degree = 0), node("dup", degree = 2)),
        )

        val rejected = asRejected(result)
        assertEquals(NodeRadiusRejectReason.DUPLICATE_ID, rejected.reason)
        assertEquals("dup", rejected.offenderId)
    }

    @Test
    fun `度数上限为负拒绝`() {
        val config = NodeRadiusConfig(degreeCap = -1)
        val result = NodeRadiusFitter.fit(listOf(node("n1", degree = 0)), config)

        assertEquals(
            NodeRadiusRejectReason.INVALID_CONFIG,
            asRejected(result).reason,
        )
    }

    @Test
    fun `标签留白为负拒绝`() {
        val config = NodeRadiusConfig(labelClearance = -2.0)
        val result = NodeRadiusFitter.fit(listOf(node("n1", degree = 0)), config)

        assertEquals(
            NodeRadiusRejectReason.INVALID_CONFIG,
            asRejected(result).reason,
        )
    }

    // ── 稳定序与幂等 ──

    @Test
    fun `乱序输入输出按id字典序固定`() {
        val shuffled = listOf(node("z", degree = 1), node("a", degree = 0), node("m", degree = 2))
        val result = NodeRadiusFitter.fit(shuffled)

        assertEquals(listOf("a", "m", "z"), asFitted(result).fits.map { it.id })
    }

    @Test
    fun `同输入两次拟合逐字段一致`() {
        val input = listOf(node("b", degree = 5), node("a", degree = 3))
        val first = NodeRadiusFitter.fit(input)
        val second = NodeRadiusFitter.fit(input)

        assertEquals(asFitted(first).fits, asFitted(second).fits)
        assertEquals(asFitted(first).saturatedCount, asFitted(second).saturatedCount)
    }

    // ── reducer 事件迁移 ──

    @Test
    fun `拟合事件经reducer落定`() {
        val state = NodeRadiusReducer.reduce(
            NodeRadiusState.Rejected(NodeRadiusRejectReason.NOT_STARTED, "起步前"),
            NodeRadiusEvent.Fit(listOf(node("n1", degree = 0))),
        )

        assertTrue(state is NodeRadiusState.Fitted)
        assertEquals(9.0, asFitted(state).fits.first().radius, 1e-9)
    }

    @Test
    fun `复位事件回未起步态`() {
        val state = NodeRadiusReducer.reduce(
            NodeRadiusState.Fitted(emptyList(), 0),
            NodeRadiusEvent.Reset,
        )

        val rejected = asRejected(state)
        assertEquals(NodeRadiusRejectReason.NOT_STARTED, rejected.reason)
        assertNull(rejected.offenderId)
    }
}
