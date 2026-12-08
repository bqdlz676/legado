package io.legado.app.core.theme

import io.legado.app.core.theme.ThemeTierScheduleContract.BookKind
import io.legado.app.core.theme.ThemeTierScheduleContract.FollowMode
import io.legado.app.core.theme.ThemeTierScheduleContract.ScheduleConclusion
import io.legado.app.core.theme.ThemeTierScheduleContract.ScheduleFlag
import io.legado.app.core.theme.ThemeTierScheduleContract.SignalSource
import io.legado.app.core.theme.ThemeTierScheduleContract.ThemeTier
import io.legado.app.core.theme.ThemeTierScheduleContract.ThemeTierOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 主题档位调度契约单测（纯 JVM，不依赖 Android / Compose 运行时）。
 * 锁定：四档烛光 / 暗角硬规则；跟随系统 / 跟随时间切档；省电降纯黑并标注；夜间窗 22:00–06:00 边界；
 * 显式选档覆盖跟随信号并记录被覆盖信号；未知名 / 空串回落纸白；时段非法独立态；书类透传；同输入逐项相等。
 */
class ThemeTierScheduleTest {

    /** 白昼代表小时：午后，跟随时间回纸白。 */
    private val dayHour = 13

    /** 夜间代表小时：深夜，跟随时间切暗色。 */
    private val nightHour = 23

    private fun schedule(
        tierName: String = ThemeTier.PAPER_WHITE.name,
        followMode: FollowMode = FollowMode.EXPLICIT,
        systemDarkOn: Boolean = false,
        powerSaveOn: Boolean = false,
        hour: Int? = dayHour,
        bookKind: BookKind = BookKind.MODERN,
    ) = ThemeTierScheduleContract.Contract.schedule(
        requestedTierName = tierName,
        followMode = followMode,
        systemDarkOn = systemDarkOn,
        powerSaveOn = powerSaveOn,
        hour = hour,
        bookKind = bookKind,
    )

    private fun requireResolved(o: ThemeTierOutcome): ScheduleConclusion {
        assertEquals("应正常生效，实得 $o", true, o is ThemeTierOutcome.Resolved)
        return (o as ThemeTierOutcome.Resolved).conclusion
    }

    private fun requireFallback(o: ThemeTierOutcome): ScheduleConclusion {
        assertEquals("应回落纸白，实得 $o", true, o is ThemeTierOutcome.UnknownTierFallback)
        return (o as ThemeTierOutcome.UnknownTierFallback).conclusion
    }

    private fun requireInvalid(o: ThemeTierOutcome): ThemeTierOutcome.InvalidHour {
        assertEquals("应时段非法，实得 $o", true, o is ThemeTierOutcome.InvalidHour)
        return o as ThemeTierOutcome.InvalidHour
    }

    // ── 四档烛光 / 暗角硬规则 ─────────────────────────────────────────────

    /** 纸白：烛光 ON、暗角 ON。 */
    @Test
    fun paperWhite_candleAndVignetteOn() {
        val c = requireResolved(schedule(tierName = "PAPER_WHITE"))
        assertEquals(ThemeTier.PAPER_WHITE, c.tier)
        assertEquals("纸白烛光应开", true, c.candleOn)
        assertEquals("纸白暗角应开", true, c.vignetteOn)
    }

    /** 护眼：烛光 ON、暗角 ON。 */
    @Test
    fun eyeCare_candleAndVignetteOn() {
        val c = requireResolved(schedule(tierName = "EYE_CARE"))
        assertEquals(ThemeTier.EYE_CARE, c.tier)
        assertEquals("护眼烛光应开", true, c.candleOn)
        assertEquals("护眼暗角应开", true, c.vignetteOn)
    }

    /** 暗色：烛光 OFF、暗角 OFF，信号不得反转。 */
    @Test
    fun dark_candleAndVignetteOff() {
        val c = requireResolved(schedule(tierName = "DARK"))
        assertEquals(ThemeTier.DARK, c.tier)
        assertEquals("暗色烛光应关", false, c.candleOn)
        assertEquals("暗色暗角应关", false, c.vignetteOn)
    }

    /** 纯黑：烛光 OFF、暗角 OFF。 */
    @Test
    fun pureBlack_candleAndVignetteOff() {
        val c = requireResolved(schedule(tierName = "PURE_BLACK"))
        assertEquals(ThemeTier.PURE_BLACK, c.tier)
        assertEquals("纯黑烛光应关", false, c.candleOn)
        assertEquals("纯黑暗角应关", false, c.vignetteOn)
    }

    // ── 跟随系统 ─────────────────────────────────────────────────────────

    /** 跟随系统且暗色开启 → 切暗色。 */
    @Test
    fun followSystem_darkOn_resolvesDark() {
        val c = requireResolved(
            schedule(followMode = FollowMode.FOLLOW_SYSTEM, systemDarkOn = true),
        )
        assertEquals(ThemeTier.DARK, c.tier)
        assertTrue(c.flags.contains(ScheduleFlag.SYSTEM_DARK_SLOT))
        assertEquals(false, c.candleOn)
        assertEquals(false, c.vignetteOn)
    }

    /** 跟随系统且亮色 → 回纸白。 */
    @Test
    fun followSystem_darkOff_resolvesPaperWhite() {
        val c = requireResolved(
            schedule(followMode = FollowMode.FOLLOW_SYSTEM, systemDarkOn = false),
        )
        assertEquals(ThemeTier.PAPER_WHITE, c.tier)
        assertTrue(c.flags.contains(ScheduleFlag.SYSTEM_LIGHT_SLOT))
        assertEquals(true, c.candleOn)
        assertEquals(true, c.vignetteOn)
    }

    // ── 省电降档 ─────────────────────────────────────────────────────────

    /** 省电模式 + 暗色基础档 → 降纯黑并标注省电降档。 */
    @Test
    fun powerSave_dark_downgradesPureBlack() {
        val c = requireResolved(
            schedule(
                followMode = FollowMode.FOLLOW_SYSTEM,
                systemDarkOn = true,
                powerSaveOn = true,
            ),
        )
        assertEquals(ThemeTier.PURE_BLACK, c.tier)
        assertTrue("应标省电降档", c.flags.contains(ScheduleFlag.POWER_SAVE_DOWNGRADE))
        assertEquals(false, c.candleOn)
        assertEquals(false, c.vignetteOn)
    }

    /** 省电模式不强压亮纸本：白昼跟随时间 + 省电仍留纸白，不黑。 */
    @Test
    fun powerSave_lightBase_notDowngraded() {
        val c = requireResolved(
            schedule(
                followMode = FollowMode.FOLLOW_TIME,
                powerSaveOn = true,
                hour = dayHour,
            ),
        )
        assertEquals(ThemeTier.PAPER_WHITE, c.tier)
        assertFalse("亮色基础档不应标省电降档", c.flags.contains(ScheduleFlag.POWER_SAVE_DOWNGRADE))
        assertEquals(true, c.candleOn)
    }

    /** 省电降档后的纯黑仍守硬规则：烛光 / 暗角 OFF，不被省电信号反转。 */
    @Test
    fun candleHardRule_notReversedByPowerSave() {
        val c = requireResolved(
            schedule(
                followMode = FollowMode.FOLLOW_SYSTEM,
                systemDarkOn = true,
                powerSaveOn = true,
            ),
        )
        assertEquals(ThemeTier.PURE_BLACK, c.tier)
        assertEquals("省电纯黑烛光仍应关", false, c.candleOn)
        assertEquals("省电纯黑暗角仍应关", false, c.vignetteOn)
    }

    // ── 跟随时间与夜间边界 ────────────────────────────────────────────────

    /** 跟随时间夜间（23 点）→ 切暗色。 */
    @Test
    fun followTime_nightHour_resolvesDark() {
        val c = requireResolved(
            schedule(followMode = FollowMode.FOLLOW_TIME, hour = nightHour),
        )
        assertEquals(ThemeTier.DARK, c.tier)
        assertTrue(c.flags.contains(ScheduleFlag.TIME_NIGHT_SLOT))
    }

    /** 跟随时间白昼（13 点）→ 回纸白。 */
    @Test
    fun followTime_dayHour_resolvesPaperWhite() {
        val c = requireResolved(
            schedule(followMode = FollowMode.FOLLOW_TIME, hour = dayHour),
        )
        assertEquals(ThemeTier.PAPER_WHITE, c.tier)
        assertTrue(c.flags.contains(ScheduleFlag.TIME_DAY_SLOT))
    }

    /** 边界 05:00 仍属夜间窗。 */
    @Test
    fun boundary_hour5_isNight() {
        assertTrue(ThemeTierScheduleContract.Contract.isNight(5))
    }

    /** 边界 06:00 已出夜间窗。 */
    @Test
    fun boundary_hour6_isDay() {
        assertFalse(ThemeTierScheduleContract.Contract.isNight(6))
    }

    /** 边界 21:00 仍属白昼窗。 */
    @Test
    fun boundary_hour21_isDay() {
        assertFalse(ThemeTierScheduleContract.Contract.isNight(21))
    }

    /** 边界 22:00 已入夜间窗。 */
    @Test
    fun boundary_hour22_isNight() {
        assertTrue(ThemeTierScheduleContract.Contract.isNight(22))
    }

    // ── 显式覆盖跟随 ──────────────────────────────────────────────────────

    /** 显式护眼，同时系统暗色 + 夜间 + 省电 → 显式护眼优先，三路信号记入被覆盖。 */
    @Test
    fun explicit_overridesFollow_signalsRecorded() {
        val c = requireResolved(
            schedule(
                tierName = "EYE_CARE",
                followMode = FollowMode.EXPLICIT,
                systemDarkOn = true,
                powerSaveOn = true,
                hour = nightHour,
            ),
        )
        assertEquals(ThemeTier.EYE_CARE, c.tier)
        assertTrue("应标跟随信号被覆盖", c.flags.contains(ScheduleFlag.FOLLOW_SIGNAL_OVERRIDDEN))
        assertEquals(
            listOf(SignalSource.SYSTEM_DARK, SignalSource.POWER_SAVE, SignalSource.TIME_NIGHT),
            c.overwrittenSignals,
        )
        assertEquals("护眼烛光仍应开", true, c.candleOn)
    }

    /** 显式选档不受省电降档改写：显式暗色 + 省电仍留暗色，不降纯黑。 */
    @Test
    fun explicit_powerSaveDoesNotDowngrade() {
        val c = requireResolved(
            schedule(tierName = "DARK", followMode = FollowMode.EXPLICIT, powerSaveOn = true),
        )
        assertEquals(ThemeTier.DARK, c.tier)
        assertFalse("显式暗色不应被省电降纯黑", c.flags.contains(ScheduleFlag.POWER_SAVE_DOWNGRADE))
        assertTrue(c.overwrittenSignals.contains(SignalSource.POWER_SAVE))
    }

    /** 显式选档且无信号冲突 → 无覆盖标记、被覆盖列表为空。 */
    @Test
    fun explicit_noConflict_noOverrideFlag() {
        val c = requireResolved(
            schedule(
                tierName = "PAPER_WHITE",
                followMode = FollowMode.EXPLICIT,
                systemDarkOn = false,
                powerSaveOn = false,
                hour = dayHour,
            ),
        )
        assertEquals(ThemeTier.PAPER_WHITE, c.tier)
        assertFalse(c.flags.contains(ScheduleFlag.FOLLOW_SIGNAL_OVERRIDDEN))
        assertEquals(0, c.overwrittenSignals.size)
    }

    // ── 未知档位回落 ──────────────────────────────────────────────────────

    /** 未知档位名 → 回落纸白并标注。 */
    @Test
    fun unknownName_fallbackPaperWhite() {
        val c = requireFallback(schedule(tierName = "雾蓝"))
        assertEquals(ThemeTier.PAPER_WHITE, c.tier)
        assertTrue(c.flags.contains(ScheduleFlag.UNKNOWN_TIER_FALLBACK))
        assertEquals("回落纸白烛光应开", true, c.candleOn)
        assertEquals("回落纸白暗角应开", true, c.vignetteOn)
    }

    /** 空串档位名 → 回落纸白。 */
    @Test
    fun blankName_fallbackPaperWhite() {
        val c = requireFallback(schedule(tierName = "   "))
        assertEquals(ThemeTier.PAPER_WHITE, c.tier)
        assertTrue(c.flags.contains(ScheduleFlag.UNKNOWN_TIER_FALLBACK))
    }

    /** 中文别名可正确解析，不走回落。 */
    @Test
    fun chineseAlias_parses() {
        val c = requireResolved(schedule(tierName = "纯黑"))
        assertEquals(ThemeTier.PURE_BLACK, c.tier)
        assertEquals(false, c.candleOn)
    }

    // ── 时段非法 ──────────────────────────────────────────────────────────

    /** 小时 -1 → 时段非法态。 */
    @Test
    fun invalidHour_negative_invalid() {
        val o = requireInvalid(schedule(hour = -1))
        assertEquals(BookKind.MODERN, o.bookKind)
        assertTrue(o.reason.contains("-1"))
    }

    /** 小时 24 → 时段非法态。 */
    @Test
    fun invalidHour_over23_invalid() {
        val o = requireInvalid(schedule(hour = 24))
        assertTrue(o.reason.contains("24"))
    }

    /** 小时缺省（null）→ 时段非法态，不猜昼夜。 */
    @Test
    fun invalidHour_null_invalid() {
        requireInvalid(schedule(hour = null))
    }

    // ── 书类透传 ─────────────────────────────────────────────────────────

    /** 古籍书类透传到四档，不被限制。 */
    @Test
    fun bookKind_ancient_passthroughAllTiers() {
        for (tier in ThemeTier.entries) {
            val c = requireResolved(
                schedule(tierName = tier.name, bookKind = BookKind.ANCIENT),
            )
            assertEquals(BookKind.ANCIENT, c.bookKind)
            assertEquals(tier, c.tier)
        }
    }

    /** 现代文书类透传保持原样。 */
    @Test
    fun bookKind_modern_passthrough() {
        val c = requireResolved(
            schedule(followMode = FollowMode.FOLLOW_TIME, hour = nightHour, bookKind = BookKind.MODERN),
        )
        assertEquals(BookKind.MODERN, c.bookKind)
        assertEquals(ThemeTier.DARK, c.tier)
    }

    // ── 确定性 ──────────────────────────────────────────────────────────

    /** 同输入两次结论逐项相等（确定性纯函数）。 */
    @Test
    fun determinism_sameInput_twiceEqual() {
        val a = schedule(
            tierName = "EYE_CARE",
            followMode = FollowMode.FOLLOW_SYSTEM,
            systemDarkOn = true,
            powerSaveOn = true,
            hour = 23,
            bookKind = BookKind.ANCIENT,
        )
        val b = schedule(
            tierName = "EYE_CARE",
            followMode = FollowMode.FOLLOW_SYSTEM,
            systemDarkOn = true,
            powerSaveOn = true,
            hour = 23,
            bookKind = BookKind.ANCIENT,
        )
        assertEquals(a, b)
        val ca = requireResolved(a)
        val cb = requireResolved(b)
        assertEquals(ca.tier, cb.tier)
        assertEquals(ca.candleOn, cb.candleOn)
        assertEquals(ca.vignetteOn, cb.vignetteOn)
        assertEquals(ca.flags, cb.flags)
        assertEquals(ca.overwrittenSignals, cb.overwrittenSignals)
    }
}
