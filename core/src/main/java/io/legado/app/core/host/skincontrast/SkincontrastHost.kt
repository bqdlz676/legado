package io.legado.app.core.host.skincontrast

import io.legado.app.core.host.skincontrast.ContrastEntry
import io.legado.app.core.host.skincontrast.ContrastEvent
import io.legado.app.core.host.skincontrast.ContrastMark
import io.legado.app.core.host.skincontrast.ContrastSpec
import io.legado.app.core.host.skincontrast.ContrastStage
import io.legado.app.core.host.skincontrast.ContrastState
import io.legado.app.core.host.skincontrast.SkincontrastStats
import io.legado.app.core.host.skincontrast.Suggestion
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * 皮肤可读性状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，相对亮度、
 * 对比比与方向建议收口在本类，接线侧只能发事件不能就地改状态；适用条件：不取系统
 * 时钟、不依赖平台类型，时间一律走 nowMs 入参）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 按 WCAG 相对亮度公式逐通道线性化再加权。
 * - ② 对比比 =（亮者亮度 + 0.05）/（暗者亮度 + 0.05），区间 [1, 21]。
 * - ③ 对比比达到门槛记 passes，未达标给出加深 / 提亮建议。
 * - ④ 门槛越界钳回 [1, 21]，计 thresholdClamped。
 * - ⑤ 亮于背景的未达标前景建议加深，暗于背景的建议提亮。
 * - ⑥ 四态 Ready / Degraded（门槛钳制过）/ Empty（尚无评估）/ Failed。
 */
class SkincontrastHost {

    private companion object {

        /** 合法打包色值上界：0xFFFFFF。 */
        const val COLOR_MASK = 0xFFFFFF

        /** 对比比下界。 */
        const val RATIO_MIN = 1.0f

        /** 对比比上界。 */
        const val RATIO_MAX = 21.0f

        /** WCAG 线性化分段阈值。 */
        const val LINEAR_STOP = 0.03928f
    }

    /** 当前评估快照（不可变，外部只读）。 */
    var state: ContrastState = ContrastState(entries = emptyList(), evaluated = 0)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ContrastStage = ContrastStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ContrastMark = ContrastMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: SkincontrastStats = SkincontrastStats.Empty
        private set

    /** 已接受的评估结果序列。 */
    private var entries: List<ContrastEntry> = emptyList()

    /** 降级置位：门槛钳制过即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ContrastEvent): ContrastState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ContrastEvent.Evaluate -> onEvaluate(event.fg, event.bg, event.threshold, event.nowMs)
            is ContrastEvent.Reset -> onReset()
        }
    }

    private fun onEvaluate(fg: Int, bg: Int, threshold: Float, nowMs: Long): ContrastState {
        if (stage == ContrastStage.Failed) {
            return reject("已处于 Failed 态，事件拒入")
        }
        if (!threshold.isFinite()) {
            stage = ContrastStage.Failed
            reason = "对比门槛为非有限（NaN 或 ±∞），无法参与评估"
            lastMark = ContrastMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return publish()
        }
        if (!isPackedColor(fg) || !isPackedColor(bg)) {
            return reject("打包色值越界，须落在 [0, 0xFFFFFF]")
        }

        val spec = ContrastSpec(fg = fg, bg = bg, threshold = threshold, nowMs = nowMs)
        val thresholdClamped = spec.threshold < RATIO_MIN || spec.threshold > RATIO_MAX
        val safeThreshold = spec.threshold.coerceIn(RATIO_MIN, RATIO_MAX)

        val fgLuminance = luminance(fg)
        val bgLuminance = luminance(bg)
        val light = max(fgLuminance, bgLuminance)
        val dark = min(fgLuminance, bgLuminance)
        val ratio = ((light + 0.05f) / (dark + 0.05f)).coerceIn(RATIO_MIN, RATIO_MAX)
        val passes = ratio >= safeThreshold
        val suggestion = when {
            passes -> Suggestion.NONE
            fgLuminance < bgLuminance -> Suggestion.LIGHTEN
            else -> Suggestion.DEEPEN
        }

        val entry = ContrastEntry(
            ratio = ratio,
            passes = passes,
            suggestion = suggestion,
            fgLuminance = fgLuminance,
            bgLuminance = bgLuminance,
        )
        entries = entries + entry
        lastMark = if (thresholdClamped) ContrastMark.THRESHOLD_CLAMPED else ContrastMark.PLAIN

        if (thresholdClamped) {
            degraded = true
            stats = stats.copy(thresholdClampedCount = stats.thresholdClampedCount + 1)
        }
        stats = if (passes) {
            stats.copy(passCount = stats.passCount + 1)
        } else {
            stats.copy(failCount = stats.failCount + 1)
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): ContrastState {
        entries = emptyList()
        degraded = false
        stage = ContrastStage.Empty
        reason = ""
        lastMark = ContrastMark.PLAIN
        return publish()
    }

    private fun luminance(packed: Int): Float {
        val channels = decode(packed)
        val red = linearize(channels[0])
        val green = linearize(channels[1])
        val blue = linearize(channels[2])
        return 0.2126f * red + 0.7152f * green + 0.0722f * blue
    }

    private fun linearize(channel: Int): Float {
        val s = channel.toFloat() / 255f
        return if (s <= LINEAR_STOP) {
            s / 12.92f
        } else {
            ((s + 0.055f) / 1.055f).pow(2.4f)
        }
    }

    private fun decode(packed: Int): IntArray {
        val red = (packed ushr 16) and 0xFF
        val green = (packed ushr 8) and 0xFF
        val blue = packed and 0xFF
        return intArrayOf(red, green, blue)
    }

    private fun isPackedColor(packed: Int): Boolean = packed in 0..COLOR_MASK

    private fun refreshStage() {
        if (stage == ContrastStage.Failed) {
            return
        }
        stage = when {
            entries.isEmpty() -> ContrastStage.Empty
            degraded -> ContrastStage.Degraded
            else -> ContrastStage.Ready
        }
    }

    private fun reject(message: String): ContrastState {
        reason = message
        lastMark = ContrastMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        refreshStage()
        return publish()
    }

    private fun publish(): ContrastState {
        state = ContrastState(entries = entries, evaluated = entries.size)
        return state
    }
}
