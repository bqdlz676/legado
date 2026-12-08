package io.legado.app.core.host.skinbreakblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 兜底宿主测试：六种破损输入逐类覆盖正常、边界（0/负/NaN/极巨/极微）、幂等、空态、钳制区间。
 * 每条断言给具体类别与钳制值，不接受 null 占位。
 */
class SkinBreakBlankHostTest {

    private val nowMs = 1_733_680_000_000L

    private fun host() = SkinBreakBlankHost()

    private fun spec(
        waist: Double = 220.0,
        face: Double = 260.0,
        length: Double = 420.0,
        force: Double = 1800.0
    ) = FallbackSpec(waist, face, length, force)

    @Test
    fun `空鼓身落 EMPTY_BODY 并补参考腰径`() {
        val state = host().resolve(spec(waist = 0.0), nowMs)
        val resolution = (state as BlankState.Degraded).resolution
        assertEquals(BrokenKind.EMPTY_BODY, resolution.kind)
        assertEquals(FallbackSpec.DEFAULT_WAIST, resolution.waistMm, 1e-9)
    }

    @Test
    fun `零鼓面径落 ZERO_FACE 并补参考面径`() {
        val state = host().resolve(spec(face = 0.0), nowMs)
        val resolution = (state as BlankState.Degraded).resolution
        assertEquals(BrokenKind.ZERO_FACE, resolution.kind)
        assertEquals(FallbackSpec.DEFAULT_FACE, resolution.faceMm, 1e-9)
    }

    @Test
    fun `负鼓长落 NEGATIVE_LENGTH 并补参考鼓长`() {
        val state = host().resolve(spec(length = -5.0), nowMs)
        val resolution = (state as BlankState.Degraded).resolution
        assertEquals(BrokenKind.NEGATIVE_LENGTH, resolution.kind)
        assertEquals(FallbackSpec.DEFAULT_LENGTH, resolution.lengthMm, 1e-9)
    }

    @Test
    fun `参数全 NaN 落 ALL_NAN 并换参考规格`() {
        val state = host().resolve(FallbackSpec.EMPTY, nowMs)
        val resolution = (state as BlankState.Degraded).resolution
        assertEquals(BrokenKind.ALL_NAN, resolution.kind)
        assertTrue(resolution.waistMm.isFinite())
        assertTrue(resolution.faceMm.isFinite())
        assertTrue(resolution.lengthMm.isFinite())
    }

    @Test
    fun `极巨腰径落 OVERSIZED 并钳到上限`() {
        val state = host().resolve(spec(waist = 20000.0), nowMs)
        val resolution = (state as BlankState.Degraded).resolution
        assertEquals(BrokenKind.OVERSIZED, resolution.kind)
        assertTrue(resolution.waistMm <= FallbackSpec.MAX_MM)
    }

    @Test
    fun `极微腰径落 UNDERSIZED 并钳到下限`() {
        val state = host().resolve(spec(waist = 1.0), nowMs)
        val resolution = (state as BlankState.Degraded).resolution
        assertEquals(BrokenKind.UNDERSIZED, resolution.kind)
        assertTrue(resolution.waistMm >= FallbackSpec.MIN_MM)
    }

    @Test
    fun `正常规格落 Ready 且类别为 NONE`() {
        val state = host().resolve(spec(), nowMs)
        val resolution = (state as BlankState.Ready).resolution
        assertEquals(BrokenKind.NONE, resolution.kind)
    }

    @Test
    fun `六种兜底结果字段全部有限非空`() {
        val cases = listOf(
            spec(waist = 0.0),
            spec(face = 0.0),
            spec(length = -5.0),
            FallbackSpec.EMPTY,
            spec(waist = 20000.0),
            spec(waist = 1.0)
        )
        cases.forEach {
            val resolution = (host().resolve(it, nowMs) as BlankState.Degraded).resolution
            assertTrue(resolution.waistMm.isFinite())
            assertTrue(resolution.faceMm.isFinite())
            assertTrue(resolution.lengthMm.isFinite())
            assertTrue(resolution.forceN.isFinite())
            assertTrue(resolution.recovered)
        }
    }

    @Test
    fun `同一规格两次解析类别与钳制值一致幂等`() {
        val h = host()
        val input = spec(waist = 20000.0)
        val first = (h.resolve(input, nowMs) as BlankState.Degraded).resolution
        val second = (h.resolve(input, nowMs) as BlankState.Degraded).resolution
        assertEquals(first.kind, second.kind)
        assertEquals(first.waistMm, second.waistMm, 1e-12)
    }

    @Test
    fun `兜底路径不抛异常正常返回`() {
        val state = host().resolve(spec(face = Double.NaN), nowMs)
        assertTrue(state is BlankState.Degraded)
    }

    @Test
    fun `全 NaN 优先于零面径判定`() {
        val state = host().resolve(FallbackSpec.EMPTY, nowMs)
        val resolution = (state as BlankState.Degraded).resolution
        assertEquals(BrokenKind.ALL_NAN, resolution.kind)
    }

    @Test
    fun `极巨值钳到上限 极微值钳到下限`() {
        val over = (host().resolve(
            spec(waist = 50000.0, face = 9000.0, length = 20000.0, force = 200000.0),
            nowMs
        ) as BlankState.Degraded).resolution
        assertTrue(over.waistMm <= FallbackSpec.MAX_MM)
        assertTrue(over.faceMm <= FallbackSpec.MAX_MM)
        assertTrue(over.lengthMm <= FallbackSpec.MAX_MM)
        assertTrue(over.forceN <= FallbackSpec.MAX_FORCE_N)
        val under = (host().resolve(
            spec(waist = 1.0, face = 2.0, length = 3.0, force = 0.0),
            nowMs
        ) as BlankState.Degraded).resolution
        assertTrue(under.waistMm >= FallbackSpec.MIN_MM)
        assertTrue(under.faceMm >= FallbackSpec.MIN_MM)
        assertTrue(under.lengthMm >= FallbackSpec.MIN_MM)
        assertTrue(under.forceN >= FallbackSpec.MIN_FORCE_N)
    }

    @Test
    fun `显式空规格落 Empty`() {
        val state = host().resolveEmpty(nowMs)
        assertTrue(state is BlankState.Empty)
    }

    @Test
    fun `六类兜底分别累加对应计数桶`() {
        val h = host()
        h.resolve(spec(waist = 0.0), nowMs)
        h.resolve(spec(face = 0.0), nowMs)
        h.resolve(spec(length = -5.0), nowMs)
        h.resolve(FallbackSpec.EMPTY, nowMs)
        h.resolve(spec(waist = 20000.0), nowMs)
        h.resolve(spec(waist = 1.0), nowMs)
        val stats = h.snapshot()
        assertEquals(1, stats.emptyBody)
        assertEquals(1, stats.zeroFace)
        assertEquals(1, stats.negativeLength)
        assertEquals(1, stats.allNan)
        assertEquals(1, stats.oversized)
        assertEquals(1, stats.undersized)
    }

    @Test
    fun `负绷力落极微桶并钳到绷力下限`() {
        val state = host().resolve(spec(force = -100.0), nowMs)
        val resolution = (state as BlankState.Degraded).resolution
        assertEquals(BrokenKind.UNDERSIZED, resolution.kind)
        assertTrue(resolution.forceN >= FallbackSpec.MIN_FORCE_N)
    }

    @Test
    fun `极巨绷力落极巨桶并钳到绷力上限`() {
        val state = host().resolve(spec(force = 200000.0), nowMs)
        val resolution = (state as BlankState.Degraded).resolution
        assertEquals(BrokenKind.OVERSIZED, resolution.kind)
        assertTrue(resolution.forceN <= FallbackSpec.MAX_FORCE_N)
    }
}
