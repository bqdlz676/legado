package io.legado.app.core.host.proofsheetblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 校样兜底测试：覆盖六类病态输入、边界等值、非法入参、幂等与空态统计。
 * 所有用例断言结果对象确定非 null，且不抛异常。
 */
class ProofsheetBlankHostTest {

    @Test
    fun `空版框回落默认版面且标记修复`() {
        val result = ProofsheetBlankHost.emptyFrame()
        assertEquals(BlankKind.EMPTY_FRAME, result.kind)
        assertTrue(result.restored)
        assertEquals(240.0, result.frameHeight, 1e-9)
        assertEquals(150.0, result.frameWidth, 1e-9)
    }

    @Test
    fun `零行数补为默认行数`() {
        val result = ProofsheetBlankHost.zeroRows()
        assertEquals(BlankKind.ZERO_ROWS, result.kind)
        assertEquals(20, result.rowCount)
    }

    @Test
    fun `负版宽取绝对值后钳制`() {
        val result = ProofsheetBlankHost.negativeWidth()
        assertEquals(BlankKind.NEG_WIDTH, result.kind)
        assertEquals(150.0, result.frameWidth, 1e-9)
        assertTrue(result.restored)
    }

    @Test
    fun `全 NaN 回落默认版面不抛异常`() {
        val result = ProofsheetBlankHost.allNan()
        assertEquals(BlankKind.ALL_NAN, result.kind)
        assertEquals(240.0, result.frameHeight, 1e-9)
        assertEquals(20, result.rowCount)
    }

    @Test
    fun `极巨尺寸逐项钳到上限`() {
        val result = ProofsheetBlankHost.oversized()
        assertEquals(BlankKind.OVERSIZED, result.kind)
        assertEquals(2000.0, result.frameHeight, 1e-9)
        assertEquals(1000.0, result.frameWidth, 1e-9)
        assertEquals(200, result.rowCount)
        assertEquals(100, result.charsPerLine)
    }

    @Test
    fun `极微尺寸钳到下限`() {
        val result = ProofsheetBlankHost.tiny()
        assertEquals(BlankKind.TINY, result.kind)
        assertEquals(0.5, result.frameHeight, 1e-9)
        assertEquals(0.5, result.frameWidth, 1e-9)
    }

    @Test
    fun `正常输入原样通过且不标记修复`() {
        val result = ProofsheetBlankHost.resolve(240.0, 150.0, 20, 20)
        assertEquals(BlankKind.NORMAL, result.kind)
        assertFalse(result.restored)
    }

    @Test
    fun `六类工厂各返回确定非 null 对象`() {
        val factories = listOf(
            ProofsheetBlankHost.emptyFrame(),
            ProofsheetBlankHost.zeroRows(),
            ProofsheetBlankHost.negativeWidth(),
            ProofsheetBlankHost.allNan(),
            ProofsheetBlankHost.oversized(),
            ProofsheetBlankHost.tiny()
        )
        assertEquals(6, factories.size)
        for (item in factories) {
            assertTrue(item.frameHeight.isFinite())
            assertTrue(item.frameWidth.isFinite())
            assertTrue(item.rowCount >= 1)
        }
    }

    @Test
    fun `单行 NaN 尺寸钳到下限不流出 NaN`() {
        val result = ProofsheetBlankHost.resolve(Double.NaN, 150.0, 20, 20)
        assertTrue(result.frameHeight.isFinite())
        assertEquals(0.5, result.frameHeight, 1e-9)
    }

    @Test
    fun `同一入参两次兜底幂等一致`() {
        val first = ProofsheetBlankHost.resolve(5000.0, 3000.0, 300, 150)
        val second = ProofsheetBlankHost.resolve(5000.0, 3000.0, 300, 150)
        assertEquals(first, second)
    }

    @Test
    fun `超上限行数与字号分别钳制`() {
        val result = ProofsheetBlankHost.resolve(240.0, 150.0, 300, 150)
        assertEquals(BlankKind.OVERSIZED, result.kind)
        assertEquals(200, result.rowCount)
        assertEquals(100, result.charsPerLine)
    }

    @Test
    fun `上限边界值不判极巨`() {
        val result = ProofsheetBlankHost.resolve(2000.0, 1000.0, 20, 20)
        assertEquals(BlankKind.NORMAL, result.kind)
    }

    @Test
    fun `下限边界值不判极微`() {
        val result = ProofsheetBlankHost.resolve(0.5, 0.5, 20, 20)
        assertEquals(BlankKind.NORMAL, result.kind)
    }

    @Test
    fun `双负尺寸按空版框回落`() {
        val result = ProofsheetBlankHost.resolve(-10.0, -10.0, 20, 20)
        assertEquals(BlankKind.EMPTY_FRAME, result.kind)
        assertTrue(result.restored)
    }

    @Test
    fun `空列表统计返回 Empty 口径`() {
        val stats = ProofsheetBlankStats.summarize(emptyList())
        assertEquals(ProofsheetBlankStats.Empty, stats)
        assertEquals(0, stats.total)
    }

    @Test
    fun `统计类别分布与修复计数正确`() {
        val results = listOf(
            ProofsheetBlankHost.emptyFrame(),
            ProofsheetBlankHost.zeroRows(),
            ProofsheetBlankHost.oversized(),
            ProofsheetBlankHost.tiny(),
            ProofsheetBlankHost.resolve(240.0, 150.0, 20, 20)
        )
        val stats = ProofsheetBlankStats.summarize(results)
        assertEquals(5, stats.total)
        assertEquals(1, stats.normalCount)
        assertEquals(4, stats.fallbackCount)
        assertEquals(2, stats.clampedCount)
        assertEquals(2, stats.defaultReusedCount)
        assertEquals(1, stats.byKind[BlankKind.OVERSIZED.label])
    }

    @Test
    fun `极小宽值钳制后不低于下限`() {
        val result = ProofsheetBlankHost.resolve(0.01, 0.01, 1, 1)
        assertEquals(0.5, result.frameWidth, 1e-9)
        assertTrue(result.frameHeight >= 0.5)
    }

    @Test
    fun `rows and chars at upper bound stay normal`() {
        val result = ProofsheetBlankHost.resolve(240.0, 150.0, 200, 100)
        assertEquals(BlankKind.NORMAL, result.kind)
        assertEquals(200, result.rowCount)
        assertEquals(100, result.charsPerLine)
    }

    @Test
    fun `rows and chars at lower bound stay normal`() {
        val result = ProofsheetBlankHost.resolve(240.0, 150.0, 1, 1)
        assertEquals(BlankKind.NORMAL, result.kind)
        assertEquals(1, result.rowCount)
        assertEquals(1, result.charsPerLine)
    }
}
