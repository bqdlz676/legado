package io.legado.app.core.host.readingtheme

import io.legado.app.core.host.readingtheme.ReadingThemeEvent
import io.legado.app.core.host.readingtheme.ReadingThemeModel
import io.legado.app.core.host.readingtheme.ReadingThemeStats
import io.legado.app.core.host.readingtheme.ThemeKind
import io.legado.app.core.host.readingtheme.ThemeMark
import io.legado.app.core.host.readingtheme.ThemePalette
import io.legado.app.core.host.readingtheme.ThemeStage
import io.legado.app.core.host.readingtheme.ThemeState

/**
 * 阅读主题状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，主题查表 / 滞回切换 /
 * 覆盖规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：纯 JVM 调度层，不碰平台类型，
 * 光感读数由事件入参携带）。
 *
 * 迁移要点（对应派单判据）：
 * - 判据①：五种主题各有写死内置调色板；查表落空防御性回落 DAY 并计 invalid；
 * - 判据②：自动夜间滞回——lux < 20 切 NIGHT，lux > 120 切回 DAY，中间区间不切换计 hysteresis；
 * - 判据③：[ReadingThemeEvent.Override] 只改颜色不改 kind；contrast < 4.5 计 lowContrast；
 * - 判据④：同 kind 重复 [ReadingThemeEvent.SetKind] 幂等，不计切换；
 * - 判据⑤：[ReadingThemeEvent.AutoNight] 关后，后续 [ReadingThemeEvent.LightLevel] 一律被忽略计 ignored；
 * - 判据⑥：Ready / Degraded(有 invalid 或 lowContrast) / Empty(未取光) / Failed。
 *
 * 时间口径：光感读数由事件入参携带，Host 内部不取系统时钟。
 */
class ReadingThemeHost {

    /** 当前主题快照（不可变，外部只读）。 */
    var state: ThemeState = ThemeState(
        kind = ThemeKind.DAY,
        palette = ReadingThemeModel.DayPalette,
        autoNight = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ThemeStage = ThemeStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ThemeMark = ThemeMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingThemeStats = ReadingThemeStats.Empty
        private set

    /** 是否取到过任意光感读数（Empty 口径）。 */
    private var lightSeen: Boolean = false

    /** 是否出现过非法种类 / 非法光感（Degraded 口径，落定后不被常规事件覆盖）。 */
    private var hasInvalid: Boolean = false

    /** 是否出现过低对比覆盖（Degraded 口径）。 */
    private var hasLowContrast: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingThemeEvent): ThemeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingThemeEvent.SetKind -> onSetKind(event.kind)
            is ReadingThemeEvent.AutoNight -> onAutoNight(event.on)
            is ReadingThemeEvent.LightLevel -> onLightLevel(event.lux)
            is ReadingThemeEvent.Override -> onOverride(event.palette)
            ReadingThemeEvent.Reset -> onReset()
        }
    }

    /** 判据④：同种类重复下发幂等；判据①：表外回落 DAY 计 invalid。 */
    private fun onSetKind(kind: ThemeKind): ThemeState {
        if (kind == state.kind) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ThemeMark.IDEMPOTENT
            lastHint = "idempotent-kind"
            return state
        }
        if (!ReadingThemeModel.hasBuiltin(kind)) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            hasInvalid = true
            state = ThemeState(
                kind = ThemeKind.DAY,
                palette = ReadingThemeModel.DayPalette,
                autoNight = state.autoNight,
            )
            lastMark = ThemeMark.INVALID
            lastHint = "unknown-kind-fallback-day"
            refreshStage()
            return state
        }
        val palette = ReadingThemeModel.paletteFor(kind)
        state = state.copy(kind = kind, palette = palette)
        stats = stats.copy(switchCount = stats.switchCount + 1)
        lastMark = ThemeMark.PLAIN
        lastHint = null
        refreshStage()
        return state
    }

    /** 判据⑤：关闭自动夜间后，光感事件进入忽略支路。 */
    private fun onAutoNight(on: Boolean): ThemeState {
        state = state.copy(autoNight = on)
        lastMark = ThemeMark.PLAIN
        lastHint = if (on) "auto-night-on" else "auto-night-off"
        refreshStage()
        return state
    }

    /** 判据②⑤：滞回区间不切换；关闭自动夜间一律忽略；负光感落 Failed。 */
    private fun onLightLevel(lux: Int): ThemeState {
        lightSeen = true
        if (!state.autoNight) {
            stats = stats.copy(ignoredCount = stats.ignoredCount + 1)
            lastMark = ThemeMark.IGNORED
            lastHint = "light-ignored"
            refreshStage()
            return state
        }
        if (lux < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            hasInvalid = true
            stage = ThemeStage.Failed
            reason = "negative lux: $lux"
            lastMark = ThemeMark.INVALID
            lastHint = "invalid-lux"
            return state
        }
        val target = when {
            lux < ReadingThemeModel.NIGHT_LUX -> ThemeKind.NIGHT
            lux > ReadingThemeModel.DAY_LUX -> ThemeKind.DAY
            else -> null
        }
        if (target == null) {
            // 滞回中间区间：保持当前种类不动。
            stats = stats.copy(hysteresisCount = stats.hysteresisCount + 1)
            lastMark = ThemeMark.HYSTERESIS
            lastHint = "hysteresis-band"
            refreshStage()
            return state
        }
        if (target == state.kind) {
            lastMark = ThemeMark.PLAIN
            lastHint = "light-no-switch"
            refreshStage()
            return state
        }
        state = state.copy(kind = target, palette = ReadingThemeModel.paletteFor(target))
        stats = stats.copy(switchCount = stats.switchCount + 1)
        lastMark = ThemeMark.PLAIN
        lastHint = null
        refreshStage()
        return state
    }

    /** 判据③：覆盖只改颜色不改 kind；对比度不足计 lowContrast；非有限（NaN/±Inf）对比度落 Failed。 */
    private fun onOverride(palette: ThemePalette): ThemeState {
        if (!palette.contrast.isFinite()) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            hasInvalid = true
            stage = ThemeStage.Failed
            reason = "override contrast is non-finite"
            lastMark = ThemeMark.INVALID
            lastHint = "invalid-contrast"
            return state
        }
        state = state.copy(palette = palette)
        if (palette.contrast < ReadingThemeModel.MIN_CONTRAST) {
            stats = stats.copy(lowContrastCount = stats.lowContrastCount + 1)
            hasLowContrast = true
            lastMark = ThemeMark.LOW_CONTRAST
            lastHint = "low-contrast"
        } else {
            lastMark = ThemeMark.PLAIN
            lastHint = null
        }
        refreshStage()
        return state
    }

    /** 复位到初始快照；累计统计不清零。 */
    private fun onReset(): ThemeState {
        state = ThemeState(
            kind = ThemeKind.DAY,
            palette = ReadingThemeModel.DayPalette,
            autoNight = false,
        )
        lightSeen = false
        hasInvalid = false
        hasLowContrast = false
        stage = ThemeStage.Empty
        reason = null
        lastMark = ThemeMark.PLAIN
        lastHint = null
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == ThemeStage.Failed) return
        stage = when {
            hasInvalid || hasLowContrast -> ThemeStage.Degraded
            !lightSeen -> ThemeStage.Empty
            else -> ThemeStage.Ready
        }
    }
}
