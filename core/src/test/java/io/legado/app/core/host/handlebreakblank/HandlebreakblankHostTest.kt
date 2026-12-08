package io.legado.app.core.host.handlebreakblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底测试：六类分流、兜底值形态、字段确定性、幂等、空态、分布统计、
 * 边界合法值。每条退化输入都必须拿到确定对象，不允许 null 或异常逃逸。
 */
class HandlebreakblankHostTest {

    private val host = HandlebreakblankHost()

    // 正常样本：原样回显，不标记兜底
    @Test
    fun `正常样本原样采用`() {
        val r = host.resolve(BlankInput(300.0, 400.0, 5.0))
        assertEquals(BlankKind.OK.code, r.kindCode)
        assertFalse(r.recovered)
        assertEquals(300.0, r.outDiameter, 0.0)
        assertEquals(400.0, r.outHeight, 0.0)
        assertEquals(5.0, r.outStripWidth, 0.0)
    }

    // 空篓身：三项全零，整组回退默认档
    @Test
    fun `全零判空篓身`() {
        val r = host.resolve(BlankInput(0.0, 0.0, 0.0))
        assertEquals(BlankKind.EMPTY_BODY.code, r.kindCode)
        assertTrue(r.recovered)
        assertEquals(BlankBound.DEFAULT_DIAMETER, r.outDiameter, 0.0)
        assertEquals(BlankBound.DEFAULT_HEIGHT, r.outHeight, 0.0)
        assertEquals(BlankBound.DEFAULT_STRIP, r.outStripWidth, 0.0)
    }

    // 零篾宽：口径身高保留，仅篾宽回默认
    @Test
    fun `零篾宽回退篾宽`() {
        val r = host.resolve(BlankInput(280.0, 360.0, 0.0))
        assertEquals(BlankKind.ZERO_STRIP.code, r.kindCode)
        assertEquals(280.0, r.outDiameter, 0.0)
        assertEquals(360.0, r.outHeight, 0.0)
        assertEquals(BlankBound.DEFAULT_STRIP, r.outStripWidth, 0.0)
    }

    // 负口径：口径回默认，其余可用项保留
    @Test
    fun `负口径回退口径`() {
        val r = host.resolve(BlankInput(-60.0, 300.0, 4.0))
        assertEquals(BlankKind.NEG_DIAMETER.code, r.kindCode)
        assertEquals(BlankBound.DEFAULT_DIAMETER, r.outDiameter, 0.0)
        assertEquals(300.0, r.outHeight, 0.0)
        assertEquals(4.0, r.outStripWidth, 0.0)
    }

    // 全 NaN：三项非有限，整组默认档
    @Test
    fun `全 NaN 整组兜底`() {
        val r = host.resolve(BlankInput(Double.NaN, Double.NaN, Double.NaN))
        assertEquals(BlankKind.ALL_NAN.code, r.kindCode)
        assertEquals(BlankBound.DEFAULT_DIAMETER, r.outDiameter, 0.0)
        assertEquals(BlankBound.DEFAULT_HEIGHT, r.outHeight, 0.0)
        assertEquals(BlankBound.DEFAULT_STRIP, r.outStripWidth, 0.0)
    }

    // 极巨：任一项超上限，逐项裁顶
    @Test
    fun `极巨逐项裁顶`() {
        val r = host.resolve(BlankInput(5000.0, 400.0, 5.0))
        assertEquals(BlankKind.OVERSIZE.code, r.kindCode)
        assertEquals(BlankBound.MAX_DIAMETER, r.outDiameter, 0.0)
        assertEquals(400.0, r.outHeight, 0.0)
        assertEquals(5.0, r.outStripWidth, 0.0)
    }

    // 极微：为正但低于下限，逐项抬底
    @Test
    fun `极微逐项抬底`() {
        val r = host.resolve(BlankInput(0.001, 0.001, 0.001))
        assertEquals(BlankKind.TINY.code, r.kindCode)
        assertEquals(BlankBound.MIN_DIAMETER, r.outDiameter, 0.0)
        assertEquals(BlankBound.MIN_HEIGHT, r.outHeight, 0.0)
        assertEquals(BlankBound.MIN_STRIP, r.outStripWidth, 0.0)
    }

    // 兜底确定性：任一结果的数值字段有限、说明文字非空
    @Test
    fun `兜底结果字段确定非空`() {
        val inputs = listOf(
            BlankInput(0.0, 0.0, 0.0),
            BlankInput(300.0, 400.0, 0.0),
            BlankInput(-1.0, 2.0, 3.0),
            BlankInput(Double.NaN, 1.0, 2.0),
            BlankInput(9999.0, 1.0, 2.0),
            BlankInput(0.01, 1.0, 2.0)
        )
        for (input in inputs) {
            val r = host.resolve(input)
            assertTrue(r.outDiameter.isFinite())
            assertTrue(r.outHeight.isFinite())
            assertTrue(r.outStripWidth.isFinite())
            assertTrue(r.note.isNotBlank())
        }
    }

    // 幂等：同输入两次兜底等值
    @Test
    fun `两次兜底结果等值`() {
        val input = BlankInput(-20.0, 100.0, 3.0)
        val (first, second) = host.resolveTwice(input)
        assertEquals(first, second)
    }

    // 空批次统计：零值对象
    @Test
    fun `空批次统计为零值`() {
        val stats = host.summarize(emptyList())
        assertEquals(0, stats.totalCount)
        assertTrue(stats.kindCount.isEmpty())
        assertEquals(0.0, stats.recoveredRatio, 0.0)
    }

    // 六类计数：六样退化样本各归其类
    @Test
    fun `统计六类命中`() {
        val results = host.resolveAll(
            listOf(
                BlankInput(0.0, 0.0, 0.0),
                BlankInput(300.0, 400.0, 0.0),
                BlankInput(-1.0, 2.0, 3.0),
                BlankInput(Double.NaN, 2.0, 3.0),
                BlankInput(9999.0, 2.0, 3.0),
                BlankInput(0.01, 2.0, 3.0)
            )
        )
        val stats = host.summarize(results)
        assertEquals(6, stats.fallbackCount)
        assertEquals(1, stats.kindCount[BlankKind.EMPTY_BODY.code])
        assertEquals(1, stats.kindCount[BlankKind.ZERO_STRIP.code])
        assertEquals(1, stats.kindCount[BlankKind.NEG_DIAMETER.code])
        assertEquals(1, stats.kindCount[BlankKind.ALL_NAN.code])
        assertEquals(1, stats.kindCount[BlankKind.OVERSIZE.code])
        assertEquals(1, stats.kindCount[BlankKind.TINY.code])
    }

    // 兜底占比：兜底条数 / 总条数
    @Test
    fun `统计兜底占比`() {
        val results = host.resolveAll(
            listOf(
                BlankInput(300.0, 400.0, 5.0),
                BlankInput(0.0, 0.0, 0.0),
                BlankInput(300.0, 400.0, 0.0),
                BlankInput(-1.0, 2.0, 3.0)
            )
        )
        val stats = host.summarize(results)
        assertEquals(1, stats.okCount)
        assertEquals(3, stats.fallbackCount)
        assertTrue(Math.abs(stats.recoveredRatio - 0.75) < 1.0e-9)
        assertTrue(Math.abs(stats.okRatio - 0.25) < 1.0e-9)
    }

    // 无穷大任一单项：按非有限值归入全 NaN 档
    @Test
    fun `无穷大单项归全 NaN`() {
        val r = host.resolve(BlankInput(300.0, Double.POSITIVE_INFINITY, 5.0))
        assertEquals(BlankKind.ALL_NAN.code, r.kindCode)
    }

    // 上限边界值：恰在 MAX 内判正常，不裁顶
    @Test
    fun `上限边界值合法`() {
        val r = host.resolve(
            BlankInput(BlankBound.MAX_DIAMETER, BlankBound.MAX_HEIGHT, BlankBound.MAX_STRIP)
        )
        assertEquals(BlankKind.OK.code, r.kindCode)
    }

    // 下限边界值：恰在 MIN 上判正常，不抬底
    @Test
    fun `下限边界值合法`() {
        val r = host.resolve(
            BlankInput(BlankBound.MIN_DIAMETER, BlankBound.MIN_HEIGHT, BlankBound.MIN_STRIP)
        )
        assertEquals(BlankKind.OK.code, r.kindCode)
    }

    // 批量分流：正常与退化混排，逐条独立判定不串档
    @Test
    fun `批量混排逐条分流`() {
        val results = host.resolveAll(
            listOf(
                BlankInput(300.0, 400.0, 5.0),
                BlankInput(0.0, 0.0, 0.0),
                BlankInput(300.0, 400.0, 0.0)
            )
        )
        assertEquals(BlankKind.OK.code, results[0].kindCode)
        assertEquals(BlankKind.EMPTY_BODY.code, results[1].kindCode)
        assertEquals(BlankKind.ZERO_STRIP.code, results[2].kindCode)
    }

    // 极巨仅裁超界项：未超界的宽高原样保留
    @Test
    fun `极巨合法项保留`() {
        val r = host.resolve(BlankInput(300.0, 9999.0, 5.0))
        assertEquals(BlankKind.OVERSIZE.code, r.kindCode)
        assertEquals(300.0, r.outDiameter, 0.0)
        assertEquals(BlankBound.MAX_HEIGHT, r.outHeight, 0.0)
        assertEquals(5.0, r.outStripWidth, 0.0)
    }

    // 负口径下宽高不可用时回默认：兜底值仍为确定有限值
    @Test
    fun `负口径连带不可用项回默认`() {
        val r = host.resolve(BlankInput(-1.0, -2.0, -3.0))
        assertEquals(BlankKind.NEG_DIAMETER.code, r.kindCode)
        assertEquals(BlankBound.DEFAULT_HEIGHT, r.outHeight, 0.0)
        assertEquals(BlankBound.DEFAULT_STRIP, r.outStripWidth, 0.0)
    }

    // 摘要文案：类别标签 + 回退字段数，给具体值
    @Test
    fun `摘要文案带类别与回退字段数`() {
        val r = host.resolve(BlankInput(0.0, 0.0, 0.0))
        assertEquals("空篓身：回退 3 处字段", host.describe(r))
    }

    // 复检判定：正常样本与兜底成功条目都不放复检；以二次校验留痕标记为准
    @Test
    fun `复检判定正常与兜底成功都放行`() {
        val ok = host.resolve(BlankInput(300.0, 400.0, 5.0))
        val fallback = host.resolve(BlankInput(0.0, 0.0, 0.0))
        assertFalse(host.needsRecheck(ok))
        assertFalse(host.needsRecheck(fallback))
    }

    // 标准样篓：取默认档三件套
    @Test
    fun `标准样篓为默认档`() {
        val s = host.sampleInput()
        assertEquals(BlankBound.DEFAULT_DIAMETER, s.diameter, 0.0)
        assertEquals(BlankBound.DEFAULT_HEIGHT, s.height, 0.0)
        assertEquals(BlankBound.DEFAULT_STRIP, s.stripWidth, 0.0)
    }

    // 对账 · 回退字段数：分项兜底改一处，整组兜底改三处。
    @Test
    fun `revised field count per fallback kind`() {
        val zeroStrip = host.resolve(BlankInput(280.0, 360.0, 0.0))
        val emptyBody = host.resolve(BlankInput(0.0, 0.0, 0.0))
        assertEquals(1, zeroStrip.revisedFields)
        assertEquals(3, emptyBody.revisedFields)
    }

    // 对账 · 平均改动字段数与退化标签清单。
    @Test
    fun `stats average revised fields and fallback labels`() {
        val results = host.resolveAll(
            listOf(
                BlankInput(300.0, 400.0, 5.0),
                BlankInput(0.0, 0.0, 0.0),
                BlankInput(280.0, 360.0, 0.0)
            )
        )
        val stats = host.summarize(results)
        assertEquals(4, stats.revisedFieldTotal)
        assertEquals(2, stats.fallbackCount)
        assertEquals(2.0, stats.avgRevisedPerFallback, 1e-9)
        assertEquals(2, stats.fallbackLabels.size)
    }
}
