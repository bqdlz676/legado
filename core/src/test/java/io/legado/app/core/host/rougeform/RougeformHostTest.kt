package io.legado.app.core.host.rougeform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

/**
 * rougeform 测试：覆盖正常推算、边界（0 / 1 / 极大 / 极小 / NaN）、非法入参、
 * 幂等、空态与统计画像；断言均给具体值或具体区间，不写仅 assertNotNull 的占位。
 */
class RougeformHostTest {

    private val host = RougeformHost()

    @Test
    fun `正常圆柱推算总容积等于 pi r 平方 h`() {
        // d=2、h=1 → r=1，总容积 = π；四格粉盒的标准样例
        val model = host.dispatch(diameter = 2.0, height = 1.0, cells = 4, filledVolume = 0.0)
        assertEquals(RougeformStage.Ready, model.stage)
        assertEquals(RougeformCode.Ok, model.code)
        assertEquals(PI, model.totalVolume, 1e-9)
    }

    @Test
    fun `单格容积等于总容积除以格数`() {
        val model = host.dispatch(diameter = 2.0, height = 1.0, cells = 4, filledVolume = 0.0)
        assertEquals(PI / 4.0, model.cellVolume, 1e-9)
    }

    @Test
    fun `填充率等于填入体积除以总容积`() {
        val model = host.dispatch(diameter = 2.0, height = 1.0, cells = 4, filledVolume = PI / 2.0)
        assertEquals(0.5, model.fillRatio, 1e-9)
    }

    @Test
    fun `格数为一时单格容积等于总容积`() {
        val model = host.dispatch(diameter = 4.0, height = 3.0, cells = 1, filledVolume = 0.0)
        assertEquals(model.totalVolume, model.cellVolume, 1e-9)
    }

    @Test
    fun `空填入填充率为零`() {
        val model = host.dispatch(diameter = 2.0, height = 1.0, cells = 2, filledVolume = 0.0)
        assertEquals(0.0, model.fillRatio, 1e-9)
    }

    @Test
    fun `填满时填充率为一`() {
        val total = host.totalVolumeOf(2.0, 1.0)
        val model = host.dispatch(diameter = 2.0, height = 1.0, cells = 2, filledVolume = total)
        assertEquals(1.0, model.fillRatio, 1e-9)
    }

    @Test
    fun `填入超过总容积归因溢出且填充率封顶一`() {
        val total = host.totalVolumeOf(2.0, 1.0)
        val model = host.dispatch(diameter = 2.0, height = 1.0, cells = 2, filledVolume = total * 1.5)
        assertEquals(RougeformStage.Failed, model.stage)
        assertEquals(RougeformCode.FillOverflow, model.code)
        assertEquals(1.0, model.fillRatio, 1e-9)
    }

    @Test
    fun `负直径归因 InvalidDiameter 且容积归零`() {
        val model = host.dispatch(diameter = -1.0, height = 1.0, cells = 2, filledVolume = 0.0)
        assertEquals(RougeformCode.InvalidDiameter, model.code)
        assertEquals(0.0, model.totalVolume, 1e-9)
        assertEquals(0.0, model.cellVolume, 1e-9)
    }

    @Test
    fun `负高度归因 InvalidHeight`() {
        val model = host.dispatch(diameter = 2.0, height = -3.0, cells = 2, filledVolume = 0.0)
        assertEquals(RougeformCode.InvalidHeight, model.code)
    }

    @Test
    fun `零格数归因 InvalidCells`() {
        val model = host.dispatch(diameter = 2.0, height = 1.0, cells = 0, filledVolume = 0.0)
        assertEquals(RougeformCode.InvalidCells, model.code)
    }

    @Test
    fun `负填入体积归因 InvalidFill`() {
        val model = host.dispatch(diameter = 2.0, height = 1.0, cells = 2, filledVolume = -0.5)
        assertEquals(RougeformCode.InvalidFill, model.code)
    }

    @Test
    fun `直径为 NaN 归因 NonFiniteInput`() {
        val model = host.dispatch(diameter = Double.NaN, height = 1.0, cells = 2, filledVolume = 0.0)
        assertEquals(RougeformCode.NonFiniteInput, model.code)
    }

    @Test
    fun `高度为无穷归因 NonFiniteInput`() {
        val model = host.dispatch(diameter = 2.0, height = Double.POSITIVE_INFINITY, cells = 2, filledVolume = 0.0)
        assertEquals(RougeformCode.NonFiniteInput, model.code)
    }

    @Test
    fun `非法入参不抛异常且结果结构完整`() {
        val model = host.dispatch(diameter = -2.0, height = -1.0, cells = -3, filledVolume = -1.0)
        assertFalse(model.stage == RougeformStage.Ready)
        assertTrue(model.message.isNotEmpty())
        assertEquals(0.0, model.fillRatio, 1e-9)
    }

    @Test
    fun `同一入参两次推算结果幂等相等`() {
        val first = host.dispatch(2.0, 1.0, 4, PI / 2.0)
        val second = host.dispatch(2.0, 1.0, 4, PI / 2.0)
        assertEquals(first, second)
    }

    @Test
    fun `空态占位可直接持有不崩`() {
        val empty = RougeformModel.Empty
        assertEquals(RougeformStage.Empty, empty.stage)
        assertEquals(0, empty.cells)
        assertTrue(empty.totalVolume.isFinite())
    }

    @Test
    fun `极小正直径仍可推算成立`() {
        val model = host.dispatch(diameter = 1e-9, height = 1e-9, cells = 1, filledVolume = 0.0)
        assertEquals(RougeformStage.Ready, model.stage)
        assertTrue(model.totalVolume > 0.0)
    }

    @Test
    fun `极大有限尺寸推算不溢出为无穷`() {
        val model = host.dispatch(diameter = 1e6, height = 1e6, cells = 1000, filledVolume = 0.0)
        assertEquals(RougeformStage.Ready, model.stage)
        assertTrue(model.totalVolume.isFinite())
    }

    @Test
    fun `统计画像汇总就绪失败与错误码分布`() {
        val ok = host.dispatch(2.0, 1.0, 2, 0.0)
        val bad = host.dispatch(-1.0, 1.0, 2, 0.0)
        val stats = RougeformStats.snapshot(listOf(ok, bad))
        assertEquals(2, stats.total)
        assertEquals(1, stats.ready)
        assertEquals(1, stats.failed)
        assertEquals(1, stats.errorCodes[RougeformCode.InvalidDiameter])
        assertFalse(stats.healthy)
    }

    @Test
    fun `空列表统计回退 Empty 画像`() {
        val stats = RougeformStats.snapshot(emptyList())
        assertEquals(RougeformStats.Empty, stats)
        assertEquals(0, stats.total)
    }
}
