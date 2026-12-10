package io.legado.app.core.host.stemsocketblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底纯 JVM 单测：覆盖空花头、零瓣径、负瓣数、全 NaN、极巨、极微，
 * 以及正常放行、幂等、空态统计；断言收口字段确定且非空。
 */
class StemsocketblankHostTest {

    private fun host() = StemsocketblankHost()

    @Test
    fun `空花头返默认独头单层`() {
        val r = host().guard(BlankInput(false, 0.0, 0.0, 0.0))
        assertEquals(BlankKind.EMPTY_HEAD, r.kind)
        assertTrue(r.isSafe)
        assertEquals(BlankSpec.DEFAULT_DIAMETER_MM, r.safeDiameterMm, 0.0)
        assertEquals(BlankSpec.DEFAULT_COUNT, r.safePetalCount)
        assertEquals(BlankSpec.DEFAULT_LAYER, r.safeLayerCount)
    }

    @Test
    fun `零瓣径落零瓣径场景`() {
        val r = host().guard(BlankInput(true, 0.0, 6.0, 2.0))
        assertEquals(BlankKind.ZERO_DIAMETER, r.kind)
        assertEquals(BlankCode.REJECTED_DEFAULT, r.code)
    }

    @Test
    fun `负瓣数落负瓣数场景并夹回下限`() {
        val r = host().guard(BlankInput(true, 12.0, -3.0, 2.0))
        assertEquals(BlankKind.NEGATIVE_COUNT, r.kind)
        assertEquals(BlankSpec.MIN_PETAL_COUNT, r.safePetalCount)
    }

    @Test
    fun `参数全 NaN 落全 NaN 场景`() {
        val r = host().guard(
            BlankInput(true, Double.NaN, Double.NaN, Double.NaN)
        )
        assertEquals(BlankKind.ALL_NAN, r.kind)
        assertEquals(BlankCode.REJECTED_DEFAULT, r.code)
        assertTrue(r.isSafe)
    }

    @Test
    fun `极巨瓣径夹回上限`() {
        val r = host().guard(BlankInput(true, 500.0, 30.0, 4.0))
        assertEquals(BlankKind.OVERSIZE, r.kind)
        assertEquals(BlankCode.CLAMPED, r.code)
        assertEquals(BlankSpec.MAX_DIAMETER_MM, r.safeDiameterMm, 0.0)
    }

    @Test
    fun `极微瓣径夹回下限`() {
        val r = host().guard(BlankInput(true, 0.2, 6.0, 1.0))
        assertEquals(BlankKind.UNDERSIZE, r.kind)
        assertEquals(BlankCode.CLAMPED, r.code)
        assertEquals(BlankSpec.MIN_DIAMETER_MM, r.safeDiameterMm, 0.0)
    }

    @Test
    fun `正常入参原样放行`() {
        val r = host().guard(BlankInput(true, 18.0, 10.0, 2.0))
        assertEquals(BlankKind.PASSTHROUGH, r.kind)
        assertEquals(BlankCode.RECOVERED, r.code)
        assertEquals(18.0, r.safeDiameterMm, 0.0)
    }

    @Test
    fun `兜底结果字段全部非空不逃逸 null`() {
        val r = host().guard(BlankInput(true, 0.0, -1.0, Double.NaN))
        assertTrue(r.note.isNotBlank())
        assertTrue(r.safePetalCount > 0)
        assertTrue(r.safeLayerCount > 0)
    }

    @Test
    fun `空花头工厂与守卫入口结果一致`() {
        assertEquals(host().emptyHead(), host().guard(BlankInput(false, 0.0, 0.0, 0.0)))
    }

    @Test
    fun `零瓣径工厂命中对应场景`() {
        assertEquals(BlankKind.ZERO_DIAMETER, host().zeroDiameter().kind)
    }

    @Test
    fun `负瓣数工厂命中对应场景`() {
        assertEquals(BlankKind.NEGATIVE_COUNT, host().negativeCount().kind)
    }

    @Test
    fun `全 NaN 工厂命中对应场景`() {
        assertEquals(BlankKind.ALL_NAN, host().allNaN().kind)
    }

    @Test
    fun `极巨工厂收口瓣径为上限`() {
        val r = host().oversize()
        assertEquals(BlankKind.OVERSIZE, r.kind)
        assertEquals(BlankSpec.MAX_DIAMETER_MM, r.safeDiameterMm, 0.0)
    }

    @Test
    fun `极微工厂收口瓣径为下限`() {
        val r = host().undersize()
        assertEquals(BlankKind.UNDERSIZE, r.kind)
        assertEquals(BlankSpec.MIN_DIAMETER_MM, r.safeDiameterMm, 0.0)
    }

    @Test
    fun `同一输入两次收口一致幂等`() {
        val h = host()
        val input = BlankInput(true, 0.5, -2.0, 3.0)
        assertEquals(h.guard(input), h.guard(input))
    }

    @Test
    fun `空批次统计各计数为零`() {
        val stats = StemsocketblankStats().summarize(emptyList())
        assertEquals(0, stats.total)
        assertEquals(0, stats.safeCount)
        assertEquals(0, stats.recoveredCount)
        assertTrue(stats.kindsPresent.isEmpty())
    }

    @Test
    fun `统计归集六种场景与处置码`() {
        val h = host()
        val results = h.guardAll(
            listOf(
                BlankInput(false, 0.0, 0.0, 0.0),
                BlankInput(true, 0.0, 6.0, 2.0),
                BlankInput(true, 12.0, -3.0, 2.0),
                BlankInput(true, Double.NaN, Double.NaN, Double.NaN),
                BlankInput(true, 500.0, 30.0, 4.0),
                BlankInput(true, 0.2, 6.0, 1.0)
            )
        )
        val stats = StemsocketblankStats().summarize(results)
        assertEquals(6, stats.total)
        assertEquals(1, stats.byKind[BlankKind.EMPTY_HEAD])
        assertEquals(1, stats.byKind[BlankKind.ZERO_DIAMETER])
        assertEquals(1, stats.byKind[BlankKind.NEGATIVE_COUNT])
        assertEquals(1, stats.byKind[BlankKind.ALL_NAN])
        assertEquals(1, stats.byKind[BlankKind.OVERSIZE])
        assertEquals(1, stats.byKind[BlankKind.UNDERSIZE])
        // CLAMPED=夹回边界：负瓣数抬到瓣数下限（主件 60）、超上限夹回（73）、低下限夹回（86），共 3 条。
        assertEquals(3, stats.clampedCount)
        assertEquals(2, stats.rejectedCount)
    }

    @Test
    fun `层数非有限值收口到默认层`() {
        val r = host().guard(BlankInput(true, 15.0, 6.0, Double.NaN))
        assertEquals(BlankSpec.DEFAULT_LAYER, r.safeLayerCount)
    }

    @Test
    fun `安全率与复核条数口径正确`() {
        val results = host().guardAll(
            listOf(
                BlankInput(true, 18.0, 10.0, 2.0),
                BlankInput(true, 500.0, 30.0, 4.0)
            )
        )
        val stats = StemsocketblankStats().summarize(results)
        assertEquals(1.0, StemsocketblankStats().safeRate(stats), 1e-9)
        assertEquals(1, StemsocketblankStats().reviewCount(stats))
    }

    // 主路径：瓣径 1.0、瓣数 1、层数 1 压在下限等号，原样放行。
    @Test
    fun `lower bound equal inputs pass through`() {
        val r = host().guard(BlankInput(true, 1.0, 1.0, 1.0))
        assertEquals(BlankKind.PASSTHROUGH, r.kind)
        assertEquals(1.0, r.safeDiameterMm, 0.0)
        assertEquals(BlankSpec.MIN_PETAL_COUNT, r.safePetalCount)
        assertEquals(BlankSpec.MIN_LAYER, r.safeLayerCount)
    }

    // 边界：瓣径 300.0、瓣数 200、层数 12 压在上限等号，原样放行。
    @Test
    fun `upper bound equal inputs pass through`() {
        val r = host().guard(BlankInput(true, 300.0, 200.0, 12.0))
        assertEquals(BlankKind.PASSTHROUGH, r.kind)
        assertEquals(BlankSpec.MAX_DIAMETER_MM, r.safeDiameterMm, 0.0)
        assertEquals(BlankSpec.MAX_PETAL_COUNT, r.safePetalCount)
        assertEquals(BlankSpec.MAX_LAYER, r.safeLayerCount)
    }
}
