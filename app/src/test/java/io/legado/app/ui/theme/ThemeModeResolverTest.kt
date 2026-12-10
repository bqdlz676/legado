package io.legado.app.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB296 · 深浅色跟随 / 锁定状态机单测（纯 JVM，零平台依赖）。
 *
 * 覆盖：三类拒绝分支（模式未知 / 自定义缺基准色 / 跟随系统值非法）、首帧未初始化确定序、
 * 跟随取系统值、手动锁定忽略翻转并留痕、切回跟随即时生效、自定义基准出帧、拒绝态终端性、
 * 归约幂等与模式名解析。断言落到具体原因码、生效方案与翻转留痕标记。
 *
 * 夹具口径：全部输入由入参注入，不读系统配置；本件不跑编译 / 单测真值，红绿只认云端 CI。
 */
class ThemeModeResolverTest {

    private val pending: ThemeModeState = ThemeModeState.PendingFirstFrame()

    private fun reduce(state: ThemeModeState, event: ThemeModeEvent): ThemeModeState =
        ThemeModeResolver.reduce(state, event)

    private fun resolved(state: ThemeModeState): ThemeModeState.Resolved =
        state as ThemeModeState.Resolved

    private fun rejected(state: ThemeModeState): ThemeModeState.Rejected =
        state as ThemeModeState.Rejected

    private fun pending(state: ThemeModeState): ThemeModeState.PendingFirstFrame =
        state as ThemeModeState.PendingFirstFrame

    // ─────────────────────────── 拒绝分支 ───────────────────────────

    @Test
    fun `null mode rejected with MODE_UNKNOWN`() {
        val state = rejected(reduce(pending, ThemeModeEvent.SelectMode(null, null)))
        assertEquals(ThemeModeRejectReason.MODE_UNKNOWN, state.reason)
        assertTrue(state.message.contains("null"))
    }

    @Test
    fun `custom with null baseline rejected with CUSTOM_BASELINE_MISSING`() {
        val state = rejected(reduce(pending, ThemeModeEvent.SelectMode(ThemeUserMode.CUSTOM, null)))
        assertEquals(ThemeModeRejectReason.CUSTOM_BASELINE_MISSING, state.reason)
    }

    @Test
    fun `custom with blank baseline color rejected with CUSTOM_BASELINE_MISSING`() {
        val baseline = ThemeCustomBaseline(ThemeScheme.LIGHT, "")
        val state = rejected(reduce(pending, ThemeModeEvent.SelectMode(ThemeUserMode.CUSTOM, baseline)))
        assertEquals(ThemeModeRejectReason.CUSTOM_BASELINE_MISSING, state.reason)
    }

    @Test
    fun `custom with whitespace baseline color rejected with CUSTOM_BASELINE_MISSING`() {
        val baseline = ThemeCustomBaseline(ThemeScheme.DARK, "   ")
        val state = rejected(reduce(pending, ThemeModeEvent.SelectMode(ThemeUserMode.CUSTOM, baseline)))
        assertEquals(ThemeModeRejectReason.CUSTOM_BASELINE_MISSING, state.reason)
    }

    @Test
    fun `follow system with invalid system report rejected with SYSTEM_SCHEME_INVALID`() {
        val seed = reduce(pending, ThemeModeEvent.ObserveSystem(SystemReport.Invalid("neon")))
        val state = rejected(reduce(seed, ThemeModeEvent.SelectMode(ThemeUserMode.FOLLOW_SYSTEM, null)))
        assertEquals(ThemeModeRejectReason.SYSTEM_SCHEME_INVALID, state.reason)
        assertTrue(state.message.contains("neon"))
    }

    @Test
    fun `observe invalid system while following rejects with SYSTEM_SCHEME_INVALID`() {
        val seed = reduce(pending, ThemeModeEvent.ObserveSystem(SystemReport.Reported(SystemScheme.LIGHT)))
        val follow = resolved(reduce(seed, ThemeModeEvent.SelectMode(ThemeUserMode.FOLLOW_SYSTEM, null)))
        val state = rejected(reduce(follow, ThemeModeEvent.ObserveSystem(SystemReport.Invalid("twilight"))))
        assertEquals(ThemeModeRejectReason.SYSTEM_SCHEME_INVALID, state.reason)
        assertTrue(state.message.contains("twilight"))
    }

    // ─────────────────────────── 首帧与跟随主路径 ───────────────────────────

    @Test
    fun `resolve frame before any selection stays pending first frame`() {
        val state = reduce(pending, ThemeModeEvent.ResolveFrame)
        assertTrue(state is ThemeModeState.PendingFirstFrame)
    }

    @Test
    fun `follow system with absent system report stays pending`() {
        val state = pending(reduce(pending, ThemeModeEvent.SelectMode(ThemeUserMode.FOLLOW_SYSTEM, null)))
        assertEquals(SystemReport.Absent, state.lastReport)
    }

    @Test
    fun `follow system adopts reported dark`() {
        val seed = reduce(pending, ThemeModeEvent.ObserveSystem(SystemReport.Reported(SystemScheme.DARK)))
        val state = resolved(reduce(seed, ThemeModeEvent.SelectMode(ThemeUserMode.FOLLOW_SYSTEM, null)))
        assertEquals(ThemeScheme.DARK, state.effective)
        assertFalse(state.systemFlipIgnored)
    }

    @Test
    fun `follow system adopts reported light`() {
        val seed = reduce(pending, ThemeModeEvent.ObserveSystem(SystemReport.Reported(SystemScheme.LIGHT)))
        val state = resolved(reduce(seed, ThemeModeEvent.SelectMode(ThemeUserMode.FOLLOW_SYSTEM, null)))
        assertEquals(ThemeScheme.LIGHT, state.effective)
    }

    @Test
    fun `observe system change while following updates scheme`() {
        val seed = reduce(pending, ThemeModeEvent.ObserveSystem(SystemReport.Reported(SystemScheme.LIGHT)))
        val follow = resolved(reduce(seed, ThemeModeEvent.SelectMode(ThemeUserMode.FOLLOW_SYSTEM, null)))
        val updated = resolved(reduce(follow, ThemeModeEvent.ObserveSystem(SystemReport.Reported(SystemScheme.DARK))))
        assertEquals(ThemeScheme.DARK, updated.effective)
    }

    // ─────────────────────────── 手动锁定与翻转忽略 ───────────────────────────

    @Test
    fun `locked light ignores system dark flip and flags ignored`() {
        val locked = resolved(reduce(pending, ThemeModeEvent.SelectMode(ThemeUserMode.LOCKED_LIGHT, null)))
        val flipped = resolved(reduce(locked, ThemeModeEvent.ObserveSystem(SystemReport.Reported(SystemScheme.DARK))))
        assertEquals(ThemeScheme.LIGHT, flipped.effective)
        assertTrue(flipped.systemFlipIgnored)
    }

    @Test
    fun `locked dark ignores system light flip and flags ignored`() {
        val locked = resolved(reduce(pending, ThemeModeEvent.SelectMode(ThemeUserMode.LOCKED_DARK, null)))
        val flipped = resolved(reduce(locked, ThemeModeEvent.ObserveSystem(SystemReport.Reported(SystemScheme.LIGHT))))
        assertEquals(ThemeScheme.DARK, flipped.effective)
        assertTrue(flipped.systemFlipIgnored)
    }

    @Test
    fun `locked scheme stays unchanged after system flip back`() {
        val locked = resolved(reduce(pending, ThemeModeEvent.SelectMode(ThemeUserMode.LOCKED_LIGHT, null)))
        val flipped = resolved(reduce(locked, ThemeModeEvent.ObserveSystem(SystemReport.Reported(SystemScheme.DARK))))
        assertTrue(flipped.systemFlipIgnored)
        val back = resolved(reduce(flipped, ThemeModeEvent.ObserveSystem(SystemReport.Reported(SystemScheme.LIGHT))))
        assertEquals(ThemeScheme.LIGHT, back.effective)
    }

    @Test
    fun `locked light selection resolves light`() {
        val state = resolved(reduce(pending, ThemeModeEvent.SelectMode(ThemeUserMode.LOCKED_LIGHT, null)))
        assertEquals(ThemeScheme.LIGHT, state.effective)
        assertEquals(ThemeUserMode.LOCKED_LIGHT, state.selection)
    }

    @Test
    fun `locked dark selection resolves dark`() {
        val state = resolved(reduce(pending, ThemeModeEvent.SelectMode(ThemeUserMode.LOCKED_DARK, null)))
        assertEquals(ThemeScheme.DARK, state.effective)
        assertEquals(ThemeUserMode.LOCKED_DARK, state.selection)
    }

    // ─────────────────────────── 切回跟随与自定义 ───────────────────────────

    @Test
    fun `switching back to follow adopts current system scheme immediately`() {
        val seed = reduce(pending, ThemeModeEvent.ObserveSystem(SystemReport.Reported(SystemScheme.LIGHT)))
        val locked = resolved(reduce(seed, ThemeModeEvent.SelectMode(ThemeUserMode.LOCKED_DARK, null)))
        assertEquals(ThemeScheme.DARK, locked.effective)
        val back = resolved(reduce(locked, ThemeModeEvent.SelectMode(ThemeUserMode.FOLLOW_SYSTEM, null)))
        assertEquals(ThemeScheme.LIGHT, back.effective)
    }

    @Test
    fun `custom with valid baseline resolves baseline scheme`() {
        val baseline = ThemeCustomBaseline(ThemeScheme.DARK, "#1A1410")
        val state = resolved(reduce(pending, ThemeModeEvent.SelectMode(ThemeUserMode.CUSTOM, baseline)))
        assertEquals(ThemeScheme.DARK, state.effective)
        assertTrue(state.baseline is ThemeCustomBaselineSlot.Defined)
    }

    @Test
    fun `custom baseline ignores system flip`() {
        val baseline = ThemeCustomBaseline(ThemeScheme.LIGHT, "#F7F1E6")
        val custom = resolved(reduce(pending, ThemeModeEvent.SelectMode(ThemeUserMode.CUSTOM, baseline)))
        val flipped = resolved(reduce(custom, ThemeModeEvent.ObserveSystem(SystemReport.Reported(SystemScheme.DARK))))
        assertEquals(ThemeScheme.LIGHT, flipped.effective)
        assertTrue(flipped.systemFlipIgnored)
    }

    // ─────────────────────────── 终端性与幂等 ───────────────────────────

    @Test
    fun `rejected state stays rejected on later observe system`() {
        val bad = rejected(reduce(pending, ThemeModeEvent.SelectMode(null, null)))
        val state = reduce(bad, ThemeModeEvent.ObserveSystem(SystemReport.Reported(SystemScheme.LIGHT)))
        assertTrue(state is ThemeModeState.Rejected)
        assertEquals(ThemeModeRejectReason.MODE_UNKNOWN, (state as ThemeModeState.Rejected).reason)
    }

    @Test
    fun `resolve frame on resolved follow state is idempotent`() {
        val seed = reduce(pending, ThemeModeEvent.ObserveSystem(SystemReport.Reported(SystemScheme.DARK)))
        val follow = resolved(reduce(seed, ThemeModeEvent.SelectMode(ThemeUserMode.FOLLOW_SYSTEM, null)))
        val again = resolved(reduce(follow, ThemeModeEvent.ResolveFrame))
        assertEquals(ThemeScheme.DARK, again.effective)
        assertEquals(follow.selection, again.selection)
        assertEquals(follow.lastReport, again.lastReport)
    }

    @Test
    fun `invalid report before selection does not reject until follow selected`() {
        val seed = reduce(pending, ThemeModeEvent.ObserveSystem(SystemReport.Invalid("neon")))
        assertTrue(seed is ThemeModeState.PendingFirstFrame)
        assertEquals(SystemReport.Invalid("neon"), (seed as ThemeModeState.PendingFirstFrame).lastReport)
    }

    // ─────────────────────────── 模式名解析 ───────────────────────────

    @Test
    fun `parser recognizes enum names and Chinese aliases`() {
        assertEquals(ThemeUserMode.FOLLOW_SYSTEM, ThemeModeResolver.parseUserMode("跟随系统"))
        assertEquals(ThemeUserMode.LOCKED_LIGHT, ThemeModeResolver.parseUserMode("LOCKED_LIGHT"))
        assertEquals(ThemeUserMode.LOCKED_DARK, ThemeModeResolver.parseUserMode("锁暗色"))
        assertEquals(ThemeUserMode.CUSTOM, ThemeModeResolver.parseUserMode("custom"))
    }

    @Test
    fun `parser returns null for blank and unknown mode names`() {
        assertEquals(null, ThemeModeResolver.parseUserMode(null))
        assertEquals(null, ThemeModeResolver.parseUserMode("   "))
        assertEquals(null, ThemeModeResolver.parseUserMode("neon"))
    }
}
