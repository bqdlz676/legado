package io.legado.app.core.a2.themeuse2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * themeuse2 三包件（Roles / Dark / ThemeUseStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：缺角色标 missing 回落中性；HSL 明度反演保色相、alpha 不动；
 * WCAG 比值纯黑纯白不除零、低于 4.5 标 lowContrast；统计快照与操作逐项对账。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class ThemeUse2Test {

    private val black = 0xFF000000.toInt()
    private val white = 0xFFFFFFFF.toInt()

    /** 正常：四角色全给合法色，原样落盘，无 missing。 */
    @Test
    fun fullRolesKeepInputs() {
        val roles = Roles(
            mapOf(
                Role.BACKGROUND to white,
                Role.FOREGROUND to black,
                Role.ACCENT to 0xFF9A6A33.toInt(),
                Role.BORDER to 0xFFB8AC96.toInt(),
            )
        )
        assertEquals(0, roles.missingCount)
        assertEquals(white, roles.argb(Role.BACKGROUND))
        assertEquals(black, roles.argb(Role.FOREGROUND))
        assertFalse(roles.role(Role.FOREGROUND).missing)
    }

    /** 边界：只给背景，其余三角色缺输入，全部标 missing 回落中性默认。 */
    @Test
    fun missingRolesFallbackNeutral() {
        val roles = Roles(mapOf(Role.BACKGROUND to white))
        assertFalse(roles.role(Role.BACKGROUND).missing)
        assertEquals(3, roles.missingCount)
        assertTrue(roles.role(Role.FOREGROUND).missing)
        assertTrue(roles.role(Role.ACCENT).missing)
        assertTrue(roles.role(Role.BORDER).missing)
    }

    /** 边界：空输入四角色全缺，全部标 missing，色板仍可落盘不抛空。 */
    @Test
    fun emptyInputAllMissing() {
        val roles = Roles(emptyMap())
        assertEquals(4, roles.missingCount)
        Role.entries.forEach { assertTrue(roles.role(it).missing) }
    }

    /** 对账：missingRoles 列表与 missingCount 逐项一致。 */
    @Test
    fun missingRolesListMatchesCount() {
        val roles = Roles(mapOf(Role.ACCENT to 0xFF9A6A33.toInt()))
        assertEquals(3, roles.missingRoles().size)
        assertTrue(Role.BACKGROUND in roles.missingRoles())
        assertTrue(Role.FOREGROUND in roles.missingRoles())
        assertTrue(Role.BORDER in roles.missingRoles())
    }

    /** 正常：纯黑反演为纯白，明度 0 翻到 1。 */
    @Test
    fun invertBlackToWhite() {
        assertEquals(white, Dark.invert(black))
    }

    /** 正常：反演保色相——蓝色调反演后仍是蓝通道占优，不翻成红/绿主导。 */
    @Test
    fun invertPreservesHueOrder() {
        val blue = 0xFF1A2B4A.toInt()
        val out = Dark.invert(blue)
        val r = (out ushr 16) and 0xFF
        val g = (out ushr 8) and 0xFF
        val b = out and 0xFF
        assertTrue(b > r && b > g)
    }

    /** 边界：反演不动 alpha，半透明色反演后仍是同一透明度。 */
    @Test
    fun invertKeepsAlpha() {
        val src = 0x80101010.toInt()
        val out = Dark.invert(src)
        assertEquals(0x80, (out ushr 24) and 0xFF)
    }

    /** 正常：纯黑正文压纯白背景，对比度 21.0，达标无加深建议。 */
    @Test
    fun blackOnWhitePasses() {
        val check = Dark.check(black, white)
        assertFalse(check.invalid)
        assertEquals(21.0, check.ratio, 1e-9)
        assertFalse(check.lowContrast)
        assertEquals(0.0, check.deepenFraction, 1e-9)
    }

    /** 正常：纯白压纯白，比值 1.0，标 lowContrast 并给出加深量。 */
    @Test
    fun whiteOnWhiteIsLowContrast() {
        val check = Dark.check(white, white)
        assertFalse(check.invalid)
        assertEquals(1.0, check.ratio, 1e-9)
        assertTrue(check.lowContrast)
        assertTrue(check.deepenFraction > 0.0)
        assertTrue(check.deepenFraction <= 1.0)
    }

    /** 非法输入：透明色进复核，标 invalid，比值记 0 不参与画像。 */
    @Test
    fun invalidColorCheckMarksInvalid() {
        val check = Dark.check(0x00FFFFFF.toInt(), white)
        assertTrue(check.invalid)
        assertEquals(0.0, check.ratio, 1e-9)
        assertFalse(check.lowContrast)
    }

    /** 对账：一整套角色上报后取色次数与 missing 计数逐项一致。 */
    @Test
    fun recorderRoleCountersMatch() {
        val recorder = ThemeUseStatsRecorder()
        recorder.recordRoles(Roles(mapOf(Role.FOREGROUND to black)))
        val stats = recorder.snapshot()
        assertEquals(4L, stats.roleLookups)
        assertEquals(3L, stats.missing)
        assertEquals(0L, stats.lowContrast)
    }

    /** 对账：复核混合达标/低对比/非法三条支路，分母与平均比值只算有效支路。 */
    @Test
    fun recorderCheckBranches() {
        val recorder = ThemeUseStatsRecorder()
        recorder.recordCheck(Dark.check(black, white))
        recorder.recordCheck(Dark.check(white, white))
        recorder.recordCheck(Dark.check(0x00FFFFFF.toInt(), white))
        val stats = recorder.snapshot()
        assertEquals(2L, stats.contrastChecked)
        assertEquals(1L, stats.lowContrast)
        assertEquals(1L, stats.contrastPassed)
        assertEquals((21.0 + 1.0) / 2.0, stats.averageContrast, 1e-9)
    }

    /** 边界：Empty 快照各项归零，平均对比度 0，不除零。 */
    @Test
    fun emptyStatsZeroed() {
        assertEquals(0L, ThemeUseStats.Empty.roleLookups)
        assertEquals(0L, ThemeUseStats.Empty.missing)
        assertEquals(0L, ThemeUseStats.Empty.lowContrast)
        assertEquals(0.0, ThemeUseStats.Empty.averageContrast, 1e-9)
        assertEquals(0L, ThemeUseStats.Empty.contrastPassed)
    }

    /** 正常：相对亮度纯黑为 0、纯白为 1，夹在中间的灰介于二者之间。 */
    @Test
    fun luminanceRangeBounded() {
        assertEquals(0.0, Dark.relativeLuminance(black), 1e-9)
        assertEquals(1.0, Dark.relativeLuminance(white), 1e-9)
        val gray = Dark.relativeLuminance(0xFF808080.toInt())
        assertTrue(gray > 0.0 && gray < 1.0)
    }
}
