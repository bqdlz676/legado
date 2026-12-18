package io.legado.app.core.theme.v3

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FEED-THEME-01 单一主题与动效层内核单测（纯 JVM，只用 org.junit + JDK，不引 Android / Compose 类型）。
 *
 * 断言回源规格 §6.0：手动 > 定时 > 跟随系统；手动切明/暗 toast「已关闭深色跟随系统」；
 * 定时失败降级跟随系统并标记下次启动补齐；别名只改映射不改 page key；缺日夜配对给诊断；
 * 素材过期提示原文文案；减弱动效开启后全部动效降级静态指示且不阻塞；加载动效不阻塞；
 * 加载失败/配置损坏 kill switch 回默认主题；坏输入不崩。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class ThemeV3KernelTest {

    // —— 优先级状态机：手动 > 定时 > 跟随系统 ——

    @Test
    fun manualDarkWinsOverScheduledAndSystem() {
        // 改坏点：手动深色被定时浅色或系统浅色压过 → 红。
        val result = ThemePriorityResolver.resolve(
            ThemeInputs(
                manualOverride = ThemeMode.DARK,
                scheduledActive = true,
                scheduledDark = false,
                systemDark = false,
            ),
        )
        assertEquals(ThemeMode.DARK, result.finalMode)
        assertEquals(ThemeSource.MANUAL, result.source)
        assertTrue(result.followSystemDisabled)
    }

    @Test
    fun manualLightWinsOverScheduledAndSystem() {
        // 改坏点：手动浅色被定时深色或系统深色压过 → 红。
        val result = ThemePriorityResolver.resolve(
            ThemeInputs(
                manualOverride = ThemeMode.LIGHT,
                scheduledActive = true,
                scheduledDark = true,
                systemDark = true,
            ),
        )
        assertEquals(ThemeMode.LIGHT, result.finalMode)
        assertEquals(ThemeSource.MANUAL, result.source)
    }

    @Test
    fun scheduledWinsOverSystemWhenNoManual() {
        // 改坏点：无手动时定时深色被系统浅色压过 → 红。
        val result = ThemePriorityResolver.resolve(
            ThemeInputs(scheduledActive = true, scheduledDark = true, systemDark = false),
        )
        assertEquals(ThemeMode.DARK, result.finalMode)
        assertEquals(ThemeSource.SCHEDULED, result.source)
    }

    @Test
    fun systemResolvesWhenNoManualAndNoScheduled() {
        // 改坏点：定时输入缺失时未回落跟随系统 → 红。
        val dark = ThemePriorityResolver.resolve(ThemeInputs(systemDark = true))
        assertEquals(ThemeMode.DARK, dark.finalMode)
        assertEquals(ThemeSource.SYSTEM, dark.source)
        val light = ThemePriorityResolver.resolve(ThemeInputs(systemDark = false))
        assertEquals(ThemeMode.LIGHT, light.finalMode)
        assertEquals(ThemeSource.SYSTEM, light.source)
    }

    // —— 任意顺序操作后最终主题可预测（顺序 1：系统 → 定时 → 手动）——

    @Test
    fun orderSequenceSystemThenScheduledThenManual() {
        // 改坏点：最终结论取决于操作顺序而非最终输入状态 → 红。
        val step1 = ThemePriorityResolver.resolve(ThemeInputs(systemDark = true))
        val step2 = ThemePriorityResolver.resolve(ThemeInputs(systemDark = true, scheduledActive = true, scheduledDark = true))
        val step3 = ThemePriorityResolver.resolve(
            ThemeInputs(manualOverride = ThemeMode.LIGHT, scheduledActive = true, scheduledDark = true, systemDark = true),
        )
        assertEquals(ThemeMode.DARK, step1.finalMode)
        assertEquals(ThemeMode.DARK, step2.finalMode)
        assertEquals(ThemeMode.LIGHT, step3.finalMode)
        // 最终状态直解析与顺序走到的结论逐项相等。
        val direct = ThemePriorityResolver.resolve(
            ThemeInputs(manualOverride = ThemeMode.LIGHT, scheduledActive = true, scheduledDark = true, systemDark = true),
        )
        assertEquals(direct, step3)
    }

    // —— 顺序 2：手动 → 定时失败 → 系统，手动始终粘住 ——

    @Test
    fun orderSequenceManualThenScheduledFailureKeepsManual() {
        // 改坏点：定时失败把手动选择也一起降级 → 红。
        val step1 = ThemePriorityResolver.resolve(ThemeInputs(manualOverride = ThemeMode.DARK))
        val step2 = ThemePriorityResolver.resolve(
            ThemeInputs(manualOverride = ThemeMode.DARK, scheduledFailed = true, systemDark = false),
        )
        assertEquals(ThemeMode.DARK, step1.finalMode)
        assertEquals(ThemeMode.DARK, step2.finalMode)
        assertEquals(ThemeSource.MANUAL, step2.source)
        assertFalse(step2.repairPending)
    }

    // —— 顺序 3：定时 → 手动清除 → 跟随系统 ——

    @Test
    fun orderSequenceScheduledThenManualClearedFallsToSystem() {
        // 改坏点：清除手动后仍残留定时/手动结论 → 红。
        val step1 = ThemePriorityResolver.resolve(
            ThemeInputs(scheduledActive = true, scheduledDark = true, systemDark = false),
        )
        val step2 = ThemePriorityResolver.resolve(ThemeInputs(systemDark = false))
        assertEquals(ThemeMode.DARK, step1.finalMode)
        assertEquals(ThemeMode.LIGHT, step2.finalMode)
        assertEquals(ThemeSource.SYSTEM, step2.source)
    }

    // —— 手动切换提示：已关闭深色跟随系统 ——

    @Test
    fun manualSwitchCarriesDisableFollowSystemToast() {
        // 改坏点：手动切明/暗缺少关闭跟随系统 toast，或文案被改写 → 红。
        val dark = ThemePriorityResolver.resolve(ThemeInputs(manualOverride = ThemeMode.DARK))
        assertEquals(ThemePriorityResolver.TOAST_DISABLE_FOLLOW_SYSTEM, dark.toastMessage)
        val light = ThemePriorityResolver.resolve(ThemeInputs(manualOverride = ThemeMode.LIGHT))
        assertEquals(ThemePriorityResolver.TOAST_DISABLE_FOLLOW_SYSTEM, light.toastMessage)
        // 非手动场景不带该 toast。
        val system = ThemePriorityResolver.resolve(ThemeInputs(systemDark = true))
        assertNull(system.toastMessage)
    }

    // —— 定时失败：降级系统 + 下次启动补齐 ——

    @Test
    fun scheduledFailedFallsToSystemAndRepairPending() {
        // 改坏点：定时失败未降级系统，或未打标 repairPending → 红。
        val result = ThemePriorityResolver.resolve(
            ThemeInputs(scheduledFailed = true, scheduledDark = true, systemDark = true),
        )
        assertEquals(ThemeMode.DARK, result.finalMode)
        assertEquals(ThemeSource.SYSTEM, result.source)
        assertTrue(result.repairPending)
    }

    @Test
    fun startupRepairConsumesPendingFlagWhenScheduledRecovers() {
        // 改坏点：启动补齐后标记仍挂着，或定时恢复成功却回落系统 → 红。
        val repaired = ThemePriorityResolver.resolveAtStartup(
            previousRepairPending = true,
            inputs = ThemeInputs(scheduledActive = true, scheduledDark = true),
        )
        assertEquals(ThemeMode.DARK, repaired.finalMode)
        assertEquals(ThemeSource.SCHEDULED, repaired.source)
        assertFalse(repaired.repairPending)

        // 本轮定时仍失败：保留补齐标记，继续回落系统。
        val stillBroken = ThemePriorityResolver.resolveAtStartup(
            previousRepairPending = true,
            inputs = ThemeInputs(scheduledFailed = true, systemDark = false),
        )
        assertEquals(ThemeMode.LIGHT, stillBroken.finalMode)
        assertEquals(ThemeSource.SYSTEM, stillBroken.source)
        assertTrue(stillBroken.repairPending)
    }

    // —— 主题别名：只改映射不改 page key ——

    @Test
    fun aliasHitMapsToCanonicalKey() {
        // 改坏点：别名未按表改写 → 红。
        val map = ThemeAliasMap(mapOf("home_page_old" to "home_page_new"))
        assertEquals("home_page_new", map.aliasToKey("home_page_old"))
    }

    @Test
    fun aliasMissKeepsOriginalPageKey() {
        // 改坏点：未命中返回 null / 空串，或改写了原 page key → 红。
        val map = ThemeAliasMap(mapOf("a" to "b"))
        assertEquals("unknown_key", map.aliasToKey("unknown_key"))
    }

    @Test
    fun aliasNullOrBlankSafe() {
        // 改坏点：null key / 空表 / null 表抛异常 → 红。
        val empty = ThemeAliasMap(emptyMap())
        assertEquals("page_key", empty.aliasToKey("page_key"))
        val nullTable = ThemeAliasMap(null)
        assertEquals("page_key", nullTable.aliasToKey("page_key"))
        assertEquals("", nullTable.aliasToKey(null))
        assertEquals("", nullTable.aliasToKey(""))
    }

    // —— 日夜成对资源诊断 ——

    @Test
    fun diagnosePairMissingDarkReportsDiagnosisAndDefaultFallback() {
        // 改坏点：缺夜套仍返回半套 key，或诊断清单空白 → 红。
        val diagnosis = ThemeResourceVersion.diagnosePair(
            kind = "card",
            available = setOf("theme/light/card"),
        )
        assertFalse(diagnosis.paired)
        assertTrue(diagnosis.fallbackToDefault)
        assertEquals(listOf("theme/dark/card"), diagnosis.missing)
        assertEquals("theme/default/card", diagnosis.lightKey)
        assertEquals("theme/default/card", diagnosis.darkKey)
    }

    @Test
    fun diagnosePairCompleteKeepsLightDarkKeys() {
        val diagnosis = ThemeResourceVersion.diagnosePair(
            kind = "cover",
            available = setOf("theme/light/cover", "theme/dark/cover"),
        )
        assertTrue(diagnosis.paired)
        assertFalse(diagnosis.fallbackToDefault)
        assertEquals(emptyList<String>(), diagnosis.missing)
        assertEquals("theme/light/cover", diagnosis.lightKey)
        assertEquals("theme/dark/cover", diagnosis.darkKey)
    }

    // —— 素材版本提示 ——

    @Test
    fun versionLowShowsUpdateNotice() {
        // 改坏点：过期未给原文提示文案 → 红。
        val notice = ThemeResourceVersion.checkVersion(current = 2, required = 5)
        assertTrue(notice.needsUpdate)
        assertEquals(ThemeResourceVersion.ASSET_OUTDATED_MESSAGE, notice.message)
    }

    @Test
    fun versionUpToDateHasNoNotice() {
        val notice = ThemeResourceVersion.checkVersion(current = 5, required = 5)
        assertFalse(notice.needsUpdate)
        assertNull(notice.message)
    }

    @Test
    fun versionNullAndNegativeClamped() {
        // 改坏点：null / 负版本号被当成正常值误判过期 → 红。
        assertFalse(ThemeResourceVersion.checkVersion(current = null, required = 0).needsUpdate)
        assertFalse(ThemeResourceVersion.checkVersion(current = -3, required = 0).needsUpdate)
        assertFalse(ThemeResourceVersion.checkVersion(current = 0, required = null).needsUpdate)
    }

    // —— 减弱动效：全降级静态进度且不阻塞 ——

    @Test
    fun reduceMotionDegradesAllKindsStaticAndNonBlocking() {
        // 改坏点：减弱动效下仍保留动画 / 非零时长 / 阻塞 → 红。
        listOf(MotionKind.LOADING, MotionKind.TRANSITION, MotionKind.FEED_CARD, MotionKind.TAP).forEach { kind ->
            val profile = MotionPolicy.decide(reduceMotion = true, kind = kind)
            assertEquals(MotionClass.DEGRADED_STATIC, profile.motionClass)
            assertFalse(profile.animated)
            assertEquals(0L, profile.durationMs)
            assertFalse(profile.blocking)
            assertTrue(profile.loadingNonBlocking)
            assertEquals(MotionPolicy.STATIC_INDICATOR_TEXT, profile.staticIndicator)
        }
    }

    @Test
    fun loadingMotionNeverBlocksAndNullSwitchNotDegraded() {
        // 改坏点：加载动效被标阻塞，或 null 开关被误当成减弱开启 → 红。
        val loading = MotionPolicy.decide(reduceMotion = false, kind = MotionKind.LOADING)
        assertTrue(loading.animated)
        assertFalse(loading.blocking)
        assertTrue(loading.loadingNonBlocking)
        val unknown = MotionPolicy.decide(reduceMotion = null, kind = MotionKind.FEED_CARD)
        assertTrue(unknown.animated)
        assertEquals(MotionClass.ANIMATED, unknown.motionClass)
    }

    // —— kill switch：加载失败回默认主题 ——

    @Test
    fun killSwitchUnknownEmptyCorruptedFallBackToDefault() {
        // 改坏点：未知/空集/损坏原样返回或抛异常 → 红。
        val unknown = ThemeKillSwitch.load(themeId = "ghost", available = setOf(ThemeKillSwitch.DEFAULT_THEME_ID, "ink"))
        assertEquals(ThemeKillSwitch.DEFAULT_THEME_ID, unknown.themeId)
        assertTrue(unknown.fellBack)
        assertNotNull(unknown.reason)

        val blank = ThemeKillSwitch.load(themeId = "  ", available = setOf(ThemeKillSwitch.DEFAULT_THEME_ID))
        assertEquals(ThemeKillSwitch.DEFAULT_THEME_ID, blank.themeId)
        assertTrue(blank.fellBack)

        val empty = ThemeKillSwitch.load(themeId = "ink", available = emptySet())
        assertEquals(ThemeKillSwitch.DEFAULT_THEME_ID, empty.themeId)
        assertTrue(empty.fellBack)

        val corrupted = ThemeKillSwitch.load(themeId = "ink", available = setOf("ink"), corrupted = true)
        assertEquals(ThemeKillSwitch.DEFAULT_THEME_ID, corrupted.themeId)
        assertTrue(corrupted.fellBack)
        assertNotNull(corrupted.reason)
    }

    @Test
    fun killSwitchKnownThemeLoadsWithoutFallback() {
        val result = ThemeKillSwitch.load(themeId = "ink", available = setOf(ThemeKillSwitch.DEFAULT_THEME_ID, "ink"))
        assertEquals("ink", result.themeId)
        assertFalse(result.fellBack)
        assertNull(result.reason)
    }

    // —— 坏输入不崩：null 全量 / 空表 / 空白串 ——

    @Test
    fun badInputsDoNotThrow() {
        // 改坏点：任一 null / 空集 / 空白入参抛 NPE 或返回空白态 → 红。
        val resolved = ThemePriorityResolver.resolve(ThemeInputs())
        assertEquals(ThemeMode.LIGHT, resolved.finalMode)
        val alias = ThemeAliasMap(null)
        assertEquals("", alias.aliasToKey(null))
        val pair = ThemeResourceVersion.diagnosePair("", null)
        assertTrue(pair.paired)
        val notice = ThemeResourceVersion.checkVersion(null, null)
        assertFalse(notice.needsUpdate)
        val motion = MotionPolicy.decide(null, MotionKind.TAP)
        assertTrue(motion.animated)
        val outcome = ThemeKillSwitch.load(null, null)
        assertEquals(ThemeKillSwitch.DEFAULT_THEME_ID, outcome.themeId)
        assertTrue(outcome.fellBack)
    }
}
