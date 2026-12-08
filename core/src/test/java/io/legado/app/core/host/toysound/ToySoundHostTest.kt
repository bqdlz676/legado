package io.legado.app.core.host.toysound

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 陶哨兜底模块测试：六种落位、确定对象、归一化夹紧、幂等、空态。 */
class ToySoundHostTest {

    private val host = ToySoundHost()
    private val stats = ToySoundStats()

    @Test
    fun `空哨体归入 EMPTY_BODY`() {
        val result = host.resolve(SoundInput(0.0, 0.0, 0.0, 0, ""))
        assertEquals(FallbackKind.EMPTY_BODY, result.kind)
        assertFalse(result.valid)
    }

    @Test
    fun `零壁厚归入 ZERO_WALL`() {
        val result = host.resolve(SoundInput(60.0, 0.0, 12.0, 4, "哨"))
        assertEquals(FallbackKind.ZERO_WALL, result.kind)
    }

    @Test
    fun `负容积归入 NEGATIVE_VOLUME`() {
        val result = host.resolve(SoundInput(-5.0, 2.0, 12.0, 4, "哨"))
        assertEquals(FallbackKind.NEGATIVE_VOLUME, result.kind)
    }

    @Test
    fun `全 NaN 归入 ALL_NAN`() {
        val result = host.resolve(SoundInput(Double.NaN, Double.NaN, Double.NaN, 4, "哨"))
        assertEquals(FallbackKind.ALL_NAN, result.kind)
    }

    @Test
    fun `超上限归入 HUGE`() {
        val result = host.resolve(SoundInput(9000.0, 2.0, 12.0, 4, "哨"))
        assertEquals(FallbackKind.HUGE, result.kind)
    }

    @Test
    fun `低于下限归入 TINY`() {
        val result = host.resolve(SoundInput(0.2, 2.0, 12.0, 4, "哨"))
        assertEquals(FallbackKind.TINY, result.kind)
    }

    @Test
    fun `区间内参数走正常估计`() {
        val result = host.resolve(SoundInput(60.0, 2.5, 12.0, 5, "哨"))
        assertEquals(FallbackKind.NORMAL, result.kind)
        assertTrue(result.valid)
        assertTrue(result.baseFreqHz > 0.0)
    }

    @Test
    fun `三量恰在工艺上限判正常`() {
        // 极巨判定 `> MAX` 严格高于，等值边界放行。手算：volume=5000.0 不 >5000.0、
        // wall=20.0 不 >20.0、mouth=500.0 不 >500.0；极微 `< MIN` 亦不触发，落 NORMAL。
        val result = host.resolve(
            SoundInput(SoundBounds.VOLUME_MAX_CM3, SoundBounds.WALL_MAX_MM, SoundBounds.MOUTH_MAX_MM2, 4, "哨")
        )
        assertEquals(FallbackKind.NORMAL, result.kind)
        assertTrue(result.valid)
    }

    @Test
    fun `三量恰在工艺下限判正常`() {
        // 极微判定 `< MIN` 严格低于，等值边界放行。手算：volume=1.0 不 <1.0、
        // wall=0.5 不 <0.5、mouth=1.0 不 <1.0；极巨不触发，落 NORMAL。
        val result = host.resolve(
            SoundInput(SoundBounds.VOLUME_MIN_CM3, SoundBounds.WALL_MIN_MM, SoundBounds.MOUTH_MIN_MM2, 4, "哨")
        )
        assertEquals(FallbackKind.NORMAL, result.kind)
        assertTrue(result.valid)
    }

    // 手算：孔数 `coerceIn(0,8)` 闭端，0 与 8 压线保留；9 邻外上界夹回 8，-1 邻外下界夹回 0。
    @Test
    fun `孔数钳制上下界压线与邻外`() {
        assertEquals(0, host.clampHoles(0))
        assertEquals(8, host.clampHoles(8))
        assertEquals(8, host.clampHoles(9))
        assertEquals(0, host.clampHoles(-1))
    }

    // 手算：极微 `<MIN` 严格低于，wall=0.499<0.5、mouth=0.999<1.0 落 TINY；
    // 极巨 `>MAX` 严格高于，wall=20.01>20.0、mouth=500.1>500.0 落 HUGE。
    @Test
    fun `壁厚哨口邻外第一值各落极微极巨`() {
        val tinyWall = host.resolve(SoundInput(60.0, 0.499, 12.0, 4, "哨"))
        assertEquals(FallbackKind.TINY, tinyWall.kind)
        val tinyMouth = host.resolve(SoundInput(60.0, 2.5, 0.999, 4, "哨"))
        assertEquals(FallbackKind.TINY, tinyMouth.kind)
        val hugeWall = host.resolve(SoundInput(60.0, 20.01, 12.0, 4, "哨"))
        assertEquals(FallbackKind.HUGE, hugeWall.kind)
        val hugeMouth = host.resolve(SoundInput(60.0, 2.5, 500.1, 4, "哨"))
        assertEquals(FallbackKind.HUGE, hugeMouth.kind)
    }

    @Test
    fun `兜底结果消息非空`() {
        val result = host.resolve(SoundInput(-1.0, 0.0, 0.0, 0, ""))
        assertTrue(result.message.isNotBlank())
    }

    @Test
    fun `异常件数值缺省落零`() {
        val result = host.huge()
        assertEquals(0.0, result.baseFreqHz, 1e-9)
        assertEquals(0, result.holeCount)
        assertEquals(0.0, result.clayMassGrams, 1e-9)
    }

    @Test
    fun `极巨件归一化值夹紧到上限`() {
        val result = host.huge()
        assertEquals(SoundBounds.VOLUME_MAX_CM3, result.normalizedVolumeCm3, 1e-9)
        assertEquals(SoundBounds.WALL_MAX_MM, result.normalizedWallMm, 1e-9)
        assertEquals(SoundBounds.MOUTH_MAX_MM2, result.normalizedMouthMm2, 1e-9)
    }

    @Test
    fun `极微件归一化值夹紧到下限`() {
        val result = host.tiny()
        assertEquals(SoundBounds.VOLUME_MIN_CM3, result.normalizedVolumeCm3, 1e-9)
        assertEquals(SoundBounds.WALL_MIN_MM, result.normalizedWallMm, 1e-9)
        assertEquals(SoundBounds.MOUTH_MIN_MM2, result.normalizedMouthMm2, 1e-9)
    }

    @Test
    fun `同一入参两次解析一致（幂等）`() {
        val input = SoundInput(60.0, 2.5, 12.0, 5, "哨")
        val first = host.resolve(input)
        val second = host.resolve(input)
        assertEquals(first.kind, second.kind)
        assertEquals(first.baseFreqHz, second.baseFreqHz, 1e-9)
    }

    @Test
    fun `计票表七类槽位齐全`() {
        val results = host.resolveAll(
            listOf(
                SoundInput(0.0, 0.0, 0.0, 0, ""),
                SoundInput(60.0, 2.5, 12.0, 5, "哨")
            )
        )
        val tally = stats.tally(results)
        assertEquals(7, tally.counts.size)
        assertTrue(tally.counts.containsKey(FallbackKind.NORMAL))
        assertTrue(tally.counts.containsKey(FallbackKind.EMPTY_BODY))
    }

    @Test
    fun `正常件占比计算正确`() {
        val results = host.resolveAll(
            listOf(
                SoundInput(60.0, 2.5, 12.0, 5, "哨"),
                SoundInput(-1.0, 1.0, 1.0, 0, "哨")
            )
        )
        assertEquals(0.5, stats.normalFraction(results), 1e-9)
    }

    @Test
    fun `空批次计票不除零`() {
        val tally = stats.tally(emptyList())
        assertEquals(0, tally.total)
        assertEquals(0.0, stats.normalFraction(emptyList()), 1e-9)
    }

    @Test
    fun `非有限值夹紧回下限`() {
        assertEquals(SoundBounds.WALL_MIN_MM, host.clampValue(Double.NaN, SoundBounds.WALL_MIN_MM, SoundBounds.WALL_MAX_MM), 1e-9)
    }
}
