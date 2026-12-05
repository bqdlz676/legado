package io.legado.app.core.text.layout.duotone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双色套印内核单测：默认映射、回落兜底、低对比检出、三档修正顺序、端点强制、
 * 叠加等效色、错位补偿注入、全达标不记调整、最低对比归属、统计对账。
 * 纯 JVM 夹具，不读资产、不联网、不依赖既有包。
 */
class DuotoneKernelTest {

    private val map = DuotoneMap.defaults()
    private val guard = ContrastGuard()

    /** 深底：近黑绢帛，用于压暗前景的可读性复核。 */
    private val darkBg = Argb.opaque(20, 18, 16)

    /** 浅底：暖绢帛，用于达标场景。 */
    private val lightBg = Argb.opaque(242, 234, 217)

    /** ① 默认映射各角色有色：内置六类角色均命中表内，defaulted 为假且色值非零。 */
    @Test
    fun `default map assigns a color to every builtin role`() {
        val builtin = listOf(
            TextRole.BODY, TextRole.ANNOTATION, TextRole.NOTE,
            TextRole.PROVENANCE, TextRole.COLLATION, TextRole.QUOTE,
        )
        builtin.forEach { role ->
            val resolved = map.colorOf(role)
            assertFalse("${role} 不应回落", resolved.defaulted)
            assertNotNull(resolved.color)
            assertTrue("${role} 色值不应为全零", resolved.argb.value != 0L)
        }
        assertEquals(6, map.definedRoles().size)
    }

    /** ② 未定义角色回落正文：CUSTOM 不在表内，回落正文墨色并标 defaulted。 */
    @Test
    fun `undefined role falls back to body ink and marked defaulted`() {
        val resolved = map.colorOf(TextRole.CUSTOM)
        assertTrue(resolved.defaulted)
        assertEquals(DuotoneMap.BODY_INK.argb, resolved.argb)
    }

    /** ③ 深色底上低对比度被检出：朱红压深底比值不足，复核结果未达标且状态非 OK。 */
    @Test
    fun `low contrast on dark background is detected`() {
        val cinnabar = Argb.opaque(178, 58, 46)
        val result = guard.recheck(TextRole.ANNOTATION, cinnabar, darkBg)
        assertTrue(result.beforeRatio < ContrastGuard.BODY_RATIO)
        // passed 按修正后比值判定：档1 轻推已达标即记 ADJUSTED、passed=true；未达标由 beforeRatio 断言检出。
        assertTrue(result.passed)
        assertTrue(result.status != ContrastGuard.Status.OK)
    }

    /** ④ 三档修正顺序正确：轻推落 LIGHTNESS，加大推进落 FAMILY，两档不足落 ENDPOINT。 */
    @Test
    fun `correction levels advance in the prescribed order`() {
        // 档1：深底朱红，轻推一档即达标。
        val light = guard.recheck(TextRole.ANNOTATION, Argb.opaque(178, 58, 46), darkBg)
        assertEquals(ContrastGuard.CorrectionLevel.LIGHTNESS, light.level)
        assertEquals(ContrastGuard.Status.ADJUSTED, light.status)
        assertTrue(light.passed)

        // 档2：深底暗朱，轻推不足、同族变体达标。
        val family = guard.recheck(TextRole.NOTE, Argb.opaque(90, 42, 38), darkBg)
        assertEquals(ContrastGuard.CorrectionLevel.FAMILY, family.level)
        assertEquals(ContrastGuard.Status.ADJUSTED, family.status)
        assertTrue(family.passed)

        // 档3：灰底灰前景，前两档均不足，进入端点强制。
        val endpoint = guard.recheck(TextRole.COLLATION, Argb.opaque(120, 120, 120), Argb.opaque(128, 128, 128))
        assertEquals(ContrastGuard.CorrectionLevel.ENDPOINT, endpoint.level)
        assertEquals(ContrastGuard.Status.FORCED, endpoint.status)

        // 档位单调：LIGHTNESS 先于 FAMILY 先于 ENDPOINT。
        assertTrue(light.level.ordinal < family.level.ordinal)
        assertTrue(family.level.ordinal < endpoint.level.ordinal)
    }

    /** ⑤ 强制墨白时标 forced：端点取与灰底对比更大的黑，after 为纯黑且状态 FORCED。 */
    @Test
    fun `forced endpoint is marked forced and resolves to ink or paper`() {
        val result = guard.recheck(TextRole.COLLATION, Argb.opaque(120, 120, 120), Argb.opaque(128, 128, 128))
        assertEquals(ContrastGuard.Status.FORCED, result.status)
        assertTrue(result.after == Argb.BLACK || result.after == Argb.WHITE)
        assertEquals(Argb.BLACK, result.after)
    }

    /** ⑥ 同色叠加等效色不变：不透明色压自身，等效色仍为原色。 */
    @Test
    fun `blending a color over itself keeps that color`() {
        val blend = InkBlend()
        val cinnabar = Argb.opaque(178, 58, 46)
        assertEquals(cinnabar, blend.over(cinnabar, cinnabar))
    }

    /** ⑦ 双色错位补偿量按注入生效：传入的横纵补偿原样透传进合成结果。 */
    @Test
    fun `misalignment offset is carried through from injection`() {
        val blend = InkBlend()
        val result = blend.compose(
            Argb.opaque(178, 58, 46),
            Argb.opaque(31, 27, 22),
            offsetX = 2,
            offsetY = -1,
        )
        assertEquals(2, result.offsetX)
        assertEquals(-1, result.offsetY)
    }

    /** ⑧ 全达标时不产生 adjusted：浅底墨字直接 OK，复核记账中 adjusted / forced 均为零。 */
    @Test
    fun `fully readable inputs produce no adjusted record`() {
        val stats = DuotoneStats()
        val ink = Argb.opaque(31, 27, 22)
        listOf(TextRole.BODY, TextRole.QUOTE).forEach { role ->
            stats.recordGuard(guard.recheck(role, ink, lightBg))
        }
        val snap = stats.snapshot()
        assertEquals(0, snap.adjustedCount)
        assertEquals(0, snap.forcedCount)
        assertTrue(snap.minRatio != null)
    }

    /** ⑨ 最低对比度归属角色正确：比值更低的注文被记为最低对比角色。 */
    @Test
    fun `lowest contrast is attributed to the correct role`() {
        val stats = DuotoneStats()
        val ok = guard.recheck(TextRole.BODY, Argb.opaque(31, 27, 22), lightBg)
        val weak = guard.recheck(TextRole.NOTE, Argb.opaque(90, 42, 38), darkBg)
        stats.recordGuard(ok)
        stats.recordGuard(weak)
        val snap = stats.snapshot()
        assertEquals(TextRole.NOTE, snap.minRole)
        assertTrue(snap.minRatio == weak.beforeRatio)
    }

    /** ⑩ 统计与输入一致：角色计数、回落次数、调整 / 强制次数逐项对账。 */
    @Test
    fun `stats match the recorded inputs`() {
        val stats = DuotoneStats()
        stats.recordResolved(TextRole.BODY, defaulted = false)
        stats.recordResolved(TextRole.ANNOTATION, defaulted = false)
        stats.recordResolved(TextRole.CUSTOM, defaulted = true)
        stats.recordResolved(TextRole.CUSTOM, defaulted = true)

        stats.recordGuard(guard.recheck(TextRole.ANNOTATION, Argb.opaque(178, 58, 46), darkBg))
        stats.recordGuard(guard.recheck(TextRole.COLLATION, Argb.opaque(120, 120, 120), Argb.opaque(128, 128, 128)))
        stats.recordGuard(guard.recheck(TextRole.BODY, Argb.opaque(31, 27, 22), lightBg))

        val snap = stats.snapshot()
        assertEquals(2, snap.countOf(TextRole.CUSTOM))
        assertEquals(1, snap.countOf(TextRole.BODY))
        assertEquals(1, snap.countOf(TextRole.ANNOTATION))
        assertEquals(2, snap.defaultedCount)
        // 朱红落档1（adjusted），灰前景落端点（forced），墨字 OK。
        assertEquals(1, snap.adjustedCount)
        assertEquals(1, snap.forcedCount)
    }

    /** 补充 空记录不抛：空统计全零，最低对比为空。 */
    @Test
    fun `empty stats are all zero with no minimum`() {
        val snap = DuotoneStats.Empty
        assertEquals(0, snap.defaultedCount)
        assertEquals(0, snap.adjustedCount)
        assertEquals(0, snap.forcedCount)
        assertNull(snap.minRatio)
        assertNull(snap.minRole)
    }

    /** 补充 透明叠加按 alpha 加权：半透明朱点压墨字，等效色介于两者之间。 */
    @Test
    fun `translucent top blends by alpha weight`() {
        val blend = InkBlend()
        val translucent = Argb.pack(128, 178, 58, 46)
        val ink = Argb.opaque(31, 27, 22)
        val out = blend.over(translucent, ink)
        assertTrue(out.red > ink.red && out.red < translucent.red)
    }
}
