package io.legado.app.core.host.bamboojarblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底测试：覆盖空器形、零底径、负高、全 NaN、极巨、极微，
 * 以及正常态、优先级、幂等、边界与批量统计。
 */
class BlankHostTest {

    private fun normal() = BlankInput(30.0, 20.0, 25.0, 0.5)

    @Test
    fun `输入对象为空按空器形兜底`() {
        val result = BlankHost.resolve(null)
        assertEquals(BlankFault.EMPTY_FORM, result.fault)
    }

    @Test
    fun `四个字段全缺判空器形`() {
        val result = BlankHost.resolve(BlankInput(null, null, null, null))
        assertEquals(BlankFault.EMPTY_FORM, result.fault)
    }

    @Test
    fun `底径为零判零底径`() {
        val result = BlankHost.resolve(normal().copy(bottomDiameter = 0.0))
        assertEquals(BlankFault.ZERO_BOTTOM, result.fault)
    }

    @Test
    fun `高度为负判负高`() {
        val result = BlankHost.resolve(normal().copy(height = -5.0))
        assertEquals(BlankFault.NEG_HEIGHT, result.fault)
    }

    @Test
    fun `现存参数全 NaN 判全 NaN`() {
        val result = BlankHost.resolve(
            BlankInput(Double.NaN, Double.NaN, Double.NaN, Double.NaN)
        )
        assertEquals(BlankFault.ALL_NAN, result.fault)
    }

    @Test
    fun `参数超上限判极巨`() {
        val result = BlankHost.resolve(normal().copy(topDiameter = 2e4))
        assertEquals(BlankFault.OVERSIZE, result.fault)
    }

    @Test
    fun `正值低于下限判极微`() {
        val result = BlankHost.resolve(normal().copy(topDiameter = 1e-9))
        assertEquals(BlankFault.UNDERSIZE, result.fault)
    }

    @Test
    fun `六种兜底结果均非 null`() {
        val cases = listOf(
            BlankHost.resolve(null),
            BlankHost.resolve(BlankInput(null, null, null, null)),
            BlankHost.resolve(normal().copy(bottomDiameter = 0.0)),
            BlankHost.resolve(normal().copy(height = -5.0)),
            BlankHost.resolve(BlankInput(Double.NaN, Double.NaN, Double.NaN, Double.NaN)),
            BlankHost.resolve(normal().copy(topDiameter = 2e4)),
            BlankHost.resolve(normal().copy(topDiameter = 1e-9))
        )
        cases.forEach { assertNotNull(it) }
        assertEquals(7, cases.size)
    }

    @Test
    fun `正常输入判 NONE 且侧面积为正`() {
        val result = BlankHost.resolve(normal())
        assertEquals(BlankFault.NONE, result.fault)
        assertTrue(result.safeArea > 0.0)
    }

    @Test
    fun `现存参数全 NaN 判全 NaN`() {
        val result = BlankHost.resolve(
            BlankInput(Double.NaN, Double.NaN, Double.NaN, Double.NaN)
        )
        assertEquals(BlankFault.ALL_NAN, result.fault)
    }

    @Test
    fun `部分 NaN 叠加负高判负高而非全 NaN`() {
        val result = BlankHost.resolve(
            BlankInput(Double.NaN, Double.NaN, -3.0, Double.NaN)
        )
        assertEquals(BlankFault.NEG_HEIGHT, result.fault)
    }

    @Test
    fun `同一输入两次兜底结果幂等一致`() {
        val first = BlankHost.resolve(normal().copy(height = -5.0))
        val second = BlankHost.resolve(normal().copy(height = -5.0))
        assertEquals(first.fault, second.fault)
        assertEquals(first.repairedHeight, second.repairedHeight, 1e-9)
    }

    @Test
    fun `上限边界值判 NONE 超出则极巨`() {
        val atMax = BlankHost.resolve(
            BlankInput(BlankBounds.MAX_DIM, BlankBounds.MAX_DIM, BlankBounds.MAX_DIM, BlankBounds.MAX_SPACING)
        )
        assertEquals(BlankFault.NONE, atMax.fault)
        val over = BlankHost.resolve(normal().copy(stripSpacing = 20.0))
        assertEquals(BlankFault.OVERSIZE, over.fault)
    }

    @Test
    fun `下限边界值判 NONE 低于则极微`() {
        val atMin = BlankHost.resolve(
            BlankInput(BlankBounds.MIN_DIM, BlankBounds.MIN_DIM, BlankBounds.MIN_DIM, BlankBounds.MIN_SPACING)
        )
        assertEquals(BlankFault.NONE, atMin.fault)
        val under = BlankHost.resolve(normal().copy(stripSpacing = 1e-4))
        assertEquals(BlankFault.UNDERSIZE, under.fault)
    }

    @Test
    fun `兜底态安全侧面积记零`() {
        val faulted = BlankHost.resolve(normal().copy(height = -5.0))
        assertEquals(0.0, faulted.safeArea, 1e-9)
    }

    @Test
    fun `批量统计识别主导故障`() {
        val results = listOf(
            BlankHost.resolve(normal()),
            BlankHost.resolve(normal().copy(height = -5.0)),
            BlankHost.resolve(normal().copy(bottomDiameter = 0.0)),
            BlankHost.resolve(normal().copy(height = -5.0))
        )
        val summary = BlankStats.summarize(results)
        assertEquals(4, summary.totalCount)
        assertEquals(BlankFault.NEG_HEIGHT, summary.dominantFault)
        assertEquals(2, BlankStats.filterFault(results, BlankFault.NEG_HEIGHT).size)
    }

    @Test
    fun `空清单汇总返回零值`() {
        val summary = BlankStats.summarize(emptyList())
        assertEquals(0, summary.totalCount)
        assertEquals(BlankFault.NONE, summary.dominantFault)
    }
}
