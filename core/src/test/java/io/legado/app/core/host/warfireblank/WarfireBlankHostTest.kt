package io.legado.app.core.host.warfireblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * warfireblank 单元测试。
 * 覆盖：六种边界输入各返回确定对象、无 null、无异常、归一化口径、幂等、统计覆盖度。
 */
class WarfireBlankHostTest {

    @Test
    fun `空墩台返回一十号且不安全`() {
        val r = WarfireBlankHost.resolve(BlankInput.empty())
        assertEquals(BlankCode.EMPTY, r.statusCode)
        assertFalse(r.safe)
        assertEquals(0.0, r.viewDistanceKm, 1e-9)
    }

    @Test
    fun `零燃料保留视距燃料归零`() {
        val r = WarfireBlankHost.resolve(BlankInput.zeroFuel())
        assertEquals(BlankCode.ZERO_FUEL, r.statusCode)
        assertEquals(0.0, r.fuelKg, 1e-9)
        assertTrue(r.viewDistanceKm > 0.0)
    }

    @Test
    fun `负高度钳制为零`() {
        val r = WarfireBlankHost.resolve(BlankInput.negativeHeight())
        assertEquals(BlankCode.NEG_HEIGHT, r.statusCode)
        assertEquals(0.0, r.heightM, 1e-9)
        assertFalse(r.safe)
    }

    @Test
    fun `全 NaN 兜底为零值且字段有限`() {
        val r = WarfireBlankHost.resolve(BlankInput.allNaN())
        assertEquals(BlankCode.ALL_NAN, r.statusCode)
        assertTrue(r.heightM.isFinite())
        assertTrue(r.fuelKg.isFinite())
        assertTrue(r.weather.isFinite())
        assertTrue(r.viewDistanceKm.isFinite())
    }

    @Test
    fun `极巨输入封顶到量程内`() {
        val r = WarfireBlankHost.resolve(BlankInput.huge())
        assertEquals(BlankCode.HUGE, r.statusCode)
        assertTrue(r.heightM <= 10_000.0)
        assertTrue(r.fuelKg <= 10_000.0)
        assertTrue(r.viewDistanceKm.isFinite())
    }

    @Test
    fun `极微输入按机器零处理`() {
        val r = WarfireBlankHost.resolve(BlankInput.tiny())
        assertEquals(BlankCode.TINY, r.statusCode)
        assertEquals(0.0, r.heightM, 1e-9)
        assertEquals(0.0, r.fuelKg, 1e-9)
    }

    @Test
    fun `六种情形全部标记已处置`() {
        val cases = listOf(
            BlankInput.empty(),
            BlankInput.zeroFuel(),
            BlankInput.negativeHeight(),
            BlankInput.allNaN(),
            BlankInput.huge(),
            BlankInput.tiny()
        )
        for (input in cases) {
            assertTrue(WarfireBlankHost.resolve(input).handled)
        }
    }

    @Test
    fun `结果字段非空且说明文字可读`() {
        val r = WarfireBlankHost.resolve(BlankInput.allNaN())
        assertTrue(r.note.isNotEmpty())
        assertTrue(r.weather in 0.0..1.0)
    }

    @Test
    fun `同一输入重复兜底结果一致（幂等）`() {
        val once = WarfireBlankHost.resolve(BlankInput.huge())
        val twice = WarfireBlankHost.resolve(BlankInput.huge())
        assertEquals(once, twice)
    }

    @Test
    fun `汇总按六种状态码分别计数`() {
        val results = allCases().map { WarfireBlankHost.resolve(it) }
        val summary = WarfireBlankStats.summarize(results)
        assertEquals(6, summary.total)
        assertEquals(1, WarfireBlankStats.countCode(results, BlankCode.EMPTY))
        assertEquals(1, WarfireBlankStats.countCode(results, BlankCode.HUGE))
    }

    @Test
    fun `六情形处置率为一`() {
        val results = allCases().map { WarfireBlankHost.resolve(it) }
        assertEquals(1.0, WarfireBlankStats.recoveryRate(results), 1e-9)
    }

    @Test
    fun `不安全条目可统计`() {
        val results = allCases().map { WarfireBlankHost.resolve(it) }
        assertTrue(WarfireBlankStats.unsafeCount(results) >= 1)
    }

    @Test
    fun `覆盖度自检六种情形齐全`() {
        val results = allCases().map { WarfireBlankHost.resolve(it) }
        assertTrue(WarfireBlankStats.coversAllKinds(results))
    }

    @Test
    fun `未登记 cause 走通用归一化不抛异常`() {
        val generic = BlankInput(8.0, 6.0, 0.7, "unknown")
        val r = WarfireBlankHost.resolve(generic)
        assertTrue(r.handled)
        assertTrue(r.viewDistanceKm.isFinite())
    }

    @Test
    fun `通用路径天气 NaN 取中性值`() {
        val generic = BlankInput(8.0, 6.0, Double.NaN, "unknown")
        val r = WarfireBlankHost.resolve(generic)
        assertTrue(r.weather.isFinite())
        assertTrue(r.weather in 0.0..1.0)
    }

    @Test
    fun `空批汇总返回零值不抛异常`() {
        val summary = WarfireBlankStats.summarize(emptyList())
        assertEquals(0, summary.total)
        assertEquals(0.0, summary.recoveryRate, 1e-9)
        assertTrue(WarfireBlankStats.notes(emptyList()).isEmpty())
    }

    @Test
    fun `safe count and unsafe rate complement each other`() {
        val results = allCases().map { WarfireBlankHost.resolve(it) }
        assertEquals(
            WarfireBlankStats.safeCount(results) + WarfireBlankStats.unsafeCount(results),
            results.size
        )
        assertEquals(
            WarfireBlankStats.unsafeCount(results).toDouble() / results.size,
            WarfireBlankStats.unsafeRate(results),
            1e-9
        )
    }

    @Test
    fun `finite count equals total for normalized cases`() {
        val results = allCases().map { WarfireBlankHost.resolve(it) }
        assertEquals(results.size, WarfireBlankStats.finiteCount(results))
    }

    @Test
    fun `generic path safe when height and fuel positive`() {
        val r = WarfireBlankHost.resolve(BlankInput(8.0, 6.0, 0.7, "unknown"))
        assertTrue(r.safe)
    }

    @Test
    fun `expected code unknown cause returns zero`() {
        assertEquals(0, WarfireBlankHost.expectedCode("not-registered"))
    }

    private fun allCases(): List<BlankInput> = listOf(
        BlankInput.empty(),
        BlankInput.zeroFuel(),
        BlankInput.negativeHeight(),
        BlankInput.allNaN(),
        BlankInput.huge(),
        BlankInput.tiny()
    )
}
