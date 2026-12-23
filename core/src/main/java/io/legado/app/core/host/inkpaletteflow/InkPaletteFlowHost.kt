package io.legado.app.core.host.inkpaletteflow

import io.legado.app.core.host.inkpaletteflow.InkPaletteFlowStats
import io.legado.app.core.host.inkpaletteflow.InkTone
import io.legado.app.core.host.inkpaletteflow.PaletteEvent
import io.legado.app.core.host.inkpaletteflow.PaletteMark
import io.legado.app.core.host.inkpaletteflow.PaletteStage
import io.legado.app.core.host.inkpaletteflow.PaletteState
import kotlin.math.max
import kotlin.math.min

/**
 * 墨色盘状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - ① recent 上限 4；重复墨色前置去重（只留一份、移到首位）；超限丢尾并计 `evicted`。
 * - ② 对比度按 WCAG 相对亮度自实现：底色亮度 + 前景亮度表求对比度；比值 < 4.5 标
 *   [PaletteMark.LOW_CONTRAST] 提示，但不阻断选择。
 * - ③ 非法墨色名回落 [InkTone.INK] 并计 `invalid`。
 * - ④ [PaletteEvent.Pick] 除 recent 顺序与当前墨色外，不改底色亮度等其他字段。
 * - ⑤ 前景亮度表五档见 [foregroundLuma]，取值与报告 §5 一致。
 * - ⑥ 四态 Ready / Degraded（低对比）/ Empty（未初始化）/ Failed（携带 reason）。
 *
 * Host 不取系统时钟、不碰平台类型；非有限浮点输入进 Failed，不产生 NaN 状态。
 */
class InkPaletteFlowHost {

    private companion object {
        /** recent 上限（判据①）。 */
        const val RECENT_LIMIT = 4

        /** WCAG 正文对比度阈值（判据②）。 */
        const val LOW_CONTRAST_AT = 4.5f

        /**
         * 前景墨色相对亮度表（判据⑤，五档自定）：
         * INK 0.06（近墨黑）/ CINNABAR 0.22（朱红）/ GOLD 0.62（泥金）/
         * INDIGO 0.18（黛蓝）/ SEPIA 0.45（赭石）。
         */
        val FOREGROUND_LUMA: Map<InkTone, Float> = mapOf(
            InkTone.INK to 0.06f,
            InkTone.CINNABAR to 0.22f,
            InkTone.GOLD to 0.62f,
            InkTone.INDIGO to 0.18f,
            InkTone.SEPIA to 0.45f,
        )
    }

    /** 当前色盘快照（不可变，外部只读）。 */
    var state: PaletteState = PaletteState(
        current = InkTone.INK,
        recent = emptyList(),
        backgroundLuma = 1f,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: PaletteStage = PaletteStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: PaletteMark = PaletteMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkPaletteFlowStats = InkPaletteFlowStats.Empty
        private set

    /** 是否已接过任何选墨；底色先到不改变空态判定。 */
    private var initialized: Boolean = false

    /** 底色亮度是否已上报；低对比判定需两维齐套（判据④）。 */
    private var backgroundSet: Boolean = false

    /** 前景墨色相对亮度表（五档，供观测与测试对账）。 */
    val foregroundLuma: Map<InkTone, Float> = FOREGROUND_LUMA

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: PaletteEvent): PaletteState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is PaletteEvent.Pick -> onPick(event.name)
            is PaletteEvent.SetBackground -> onSetBackground(event.luma)
            is PaletteEvent.Reset -> onReset()
        }
    }

    private fun onPick(name: String): PaletteState {
        val resolved = resolveTone(name)
        val fallback = resolved == null
        val tone = resolved ?: InkTone.INK

        val withoutExisting = state.recent.filterNot { it == tone }
        val afterAdd = listOf(tone) + withoutExisting
        var evicted = 0
        val recent = if (afterAdd.size > RECENT_LIMIT) {
            evicted = afterAdd.size - RECENT_LIMIT
            afterAdd.take(RECENT_LIMIT)
        } else {
            afterAdd
        }
        if (evicted > 0) {
            stats = stats.copy(evictedCount = stats.evictedCount + evicted)
        }

        // 判据④：Pick 只写 current 与 recent，底色亮度原样保留。
        // 首条选墨前 current 为占位默认，旧值按未选墨处理，避免拿默认墨色误判。
        val wasLow = initialized && isLowContrast()
        state = state.copy(current = tone, recent = recent)
        initialized = true

        // 底色未上报前不按默认亮度误判低对比；齐套后只在 false→true 跃迁落一次账。
        val lowNow = backgroundSet &&
            contrastRatio(FOREGROUND_LUMA.getValue(tone), state.backgroundLuma) < LOW_CONTRAST_AT
        if (lowNow) {
            stage = PaletteStage.Degraded
            lastMark = PaletteMark.LOW_CONTRAST
            if (!wasLow) {
                stats = stats.copy(lowContrastCount = stats.lowContrastCount + 1)
            }
        } else {
            stage = PaletteStage.Ready
            lastMark = if (fallback) PaletteMark.INVALID else PaletteMark.PLAIN
        }
        if (fallback) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        return state
    }

    private fun onSetBackground(luma: Float): PaletteState {
        if (!luma.isFinite()) {
            fail("底色亮度非有限值：$luma")
            return state
        }
        // 旧低对比状态须在底色变更前取；底色未上报前不参与旧值判定。
        val wasLow = backgroundSet && isLowContrast()
        val clamped = luma.coerceIn(0f, 1f)
        if (clamped != luma) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        state = state.copy(backgroundLuma = clamped)
        backgroundSet = true
        if (initialized) {
            reevaluateContrast(wasLow)
        }
        lastMark = PaletteMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        return state
    }

    private fun onReset(): PaletteState {
        initialized = false
        backgroundSet = false
        stage = PaletteStage.Empty
        reason = null
        lastMark = PaletteMark.PLAIN
        state = PaletteState(current = InkTone.INK, recent = emptyList(), backgroundLuma = 1f)
        return state
    }

    /** 底色变更后按当前墨色重算对比度，同步 Degraded / Ready；只在跃迁时落账。 */
    private fun reevaluateContrast(wasLow: Boolean) {
        val lowNow = contrastRatio(FOREGROUND_LUMA.getValue(state.current), state.backgroundLuma) < LOW_CONTRAST_AT
        if (lowNow) {
            stage = PaletteStage.Degraded
            if (!wasLow) {
                stats = stats.copy(lowContrastCount = stats.lowContrastCount + 1)
            }
        } else {
            stage = PaletteStage.Ready
        }
    }

    /** 当前快照是否处于低对比语境（供跃迁前回读旧值）。 */
    private fun isLowContrast(): Boolean =
        contrastRatio(FOREGROUND_LUMA.getValue(state.current), state.backgroundLuma) < LOW_CONTRAST_AT

    /** WCAG 对比度：(较亮 + 0.05) / (较暗 + 0.05)。 */
    private fun contrastRatio(foreground: Float, background: Float): Float {
        val lighter = max(foreground, background)
        val darker = min(foreground, background)
        return (lighter + 0.05f) / (darker + 0.05f)
    }

    private fun resolveTone(name: String): InkTone? =
        enumValues<InkTone>().firstOrNull { it.name.equals(name, ignoreCase = true) }

    private fun fail(reason: String) {
        this.reason = reason
        stage = PaletteStage.Failed
        lastMark = PaletteMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }
}
