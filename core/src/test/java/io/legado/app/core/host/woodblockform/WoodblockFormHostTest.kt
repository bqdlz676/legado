package io.legado.app.core.host.woodblockform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 版式形制测试：覆盖正常核算、边界（0/1/极大/NaN）、非法入参、幂等、空态与余量归属。
 * 只依赖 JUnit4 断言，不启动 Android 环境。
 */
class WoodblockFormHostTest {

    private val host = WoodblockFormHost

    @Test
    fun `正常规格 可容字数等于行数乘每行字数`() {
        val result = host.analyze(240.0, 150.0, 20, 20)
        assertTrue(result.valid)
        assertEquals(WoodblockFormCode.OK, result.errorCode)
        assertEquals(400, result.capacity)
    }

    @Test
    fun `单字格宽等于版宽除以每行字数`() {
        val result = host.analyze(240.0, 150.0, 20, 20)
        assertEquals(7.5, result.cell.cellWidth, 1e-9)
    }

    @Test
    fun `字格取方形 高宽同尺`() {
        val result = host.analyze(240.0, 150.0, 20, 20)
        assertEquals(result.cell.cellWidth, result.cell.cellHeight, 1e-9)
    }

    @Test
    fun `天头宽于地脚 符合版框惯例`() {
        val result = host.analyze(240.0, 150.0, 20, 20)
        assertTrue(result.topMargin > result.bottomMargin)
        assertEquals(54.0, result.topMargin, 1e-9)
        assertEquals(36.0, result.bottomMargin, 1e-9)
    }

    @Test
    fun `上下余量之和等于竖向总余量`() {
        val result = host.analyze(240.0, 150.0, 20, 20)
        assertEquals(result.leftoverHeight, result.topMargin + result.bottomMargin, 1e-9)
    }

    @Test
    fun `零版高返回错误码不抛异常`() {
        val result = host.analyze(0.0, 150.0, 20, 20)
        assertFalse(result.valid)
        assertEquals(WoodblockFormCode.BAD_HEIGHT, result.errorCode)
    }

    @Test
    fun `零版宽返回错误码不抛异常`() {
        val result = host.analyze(240.0, 0.0, 20, 20)
        assertFalse(result.valid)
        assertEquals(WoodblockFormCode.BAD_WIDTH, result.errorCode)
    }

    @Test
    fun `零行数返回错误码不抛异常`() {
        val result = host.analyze(240.0, 150.0, 0, 20)
        assertFalse(result.valid)
        assertEquals(WoodblockFormCode.BAD_ROWS, result.errorCode)
    }

    @Test
    fun `零每行字数拦截除零`() {
        val result = host.analyze(240.0, 150.0, 20, 0)
        assertFalse(result.valid)
        assertEquals(WoodblockFormCode.BAD_CHARS, result.errorCode)
    }

    @Test
    fun `NaN 版高按非法入参处理`() {
        val result = host.analyze(Double.NaN, 150.0, 20, 20)
        assertFalse(result.valid)
        assertEquals(WoodblockFormCode.BAD_HEIGHT, result.errorCode)
    }

    @Test
    fun `负版宽按非法入参处理`() {
        val result = host.analyze(240.0, -150.0, 20, 20)
        assertFalse(result.valid)
        assertEquals(WoodblockFormCode.BAD_WIDTH, result.errorCode)
    }

    @Test
    fun `方形字格总高超框判高向越界`() {
        val result = host.analyze(10.0, 150.0, 20, 20)
        assertFalse(result.valid)
        assertEquals(WoodblockFormCode.HEIGHT_OVERFLOW, result.errorCode)
    }

    @Test
    fun `极大有限输入不溢出不崩溃`() {
        val result = host.analyze(1.0e6, 1.0e6, 1000, 1000)
        assertTrue(result.valid)
        assertEquals(1_000_000, result.capacity)
    }

    @Test
    fun `同一规格两次核算结果幂等一致`() {
        val first = host.analyze(240.0, 150.0, 20, 20)
        val second = host.analyze(240.0, 150.0, 20, 20)
        assertEquals(first, second)
    }

    @Test
    fun `非法结果字格为安全零值且非 null`() {
        val result = host.analyze(0.0, 0.0, 0, 0)
        assertFalse(result.valid)
        assertEquals(0.0, result.cell.cellWidth, 1e-9)
        assertEquals(0, result.capacity)
    }

    @Test
    fun `空列表统计返回 Empty 口径`() {
        val stats = WoodblockFormStats.summarize(emptyList())
        assertEquals(WoodblockFormStats.Empty, stats)
        assertEquals(0, stats.total)
    }

    @Test
    fun `统计汇总容量总和与错误分布正确`() {
        val results = host.analyzeAll(
            listOf(
                WoodblockFormSpec(240.0, 150.0, 20, 20),
                WoodblockFormSpec(0.0, 150.0, 20, 20),
                WoodblockFormSpec(240.0, 150.0, 10, 10)
            )
        )
        val stats = WoodblockFormStats.summarize(results)
        assertEquals(3, stats.total)
        assertEquals(2, stats.validCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(500, stats.totalCapacity)
        assertEquals(1, stats.errorBreakdown[WoodblockFormCode.BAD_HEIGHT])
    }

    @Test
    fun `单行列字边界一行一字可核算`() {
        val result = host.analyze(240.0, 30.0, 1, 1)
        assertTrue(result.valid)
        assertEquals(1, result.capacity)
        assertEquals(30.0, result.cell.cellWidth, 1e-9)
    }

    // 主路径：行数 1、每行字数 1 压正整数下限等号，合法入算。
    @Test
    fun `row char lower bound equal valid`() {
        val result = host.analyze(240.0, 150.0, 1, 1)
        assertTrue(result.valid)
        assertEquals(WoodblockFormCode.OK, result.errorCode)
        assertEquals(1, result.capacity)
    }

    // 边界：文本总高恰等于版框高、余量 0 等号，不判高向越界，余量归零但有效。
    @Test
    fun `zero leftover equal height stays valid`() {
        val result = host.analyze(10.0, 30.0, 10, 30)
        assertTrue(result.valid)
        assertEquals(0.0, result.leftoverHeight, 1e-9)
        assertEquals(WoodblockFormCode.OK, result.errorCode)
    }
}
