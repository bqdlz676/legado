package io.legado.app.core.host.silkgap

import io.legado.app.core.host.silkgap.GapSpec
import io.legado.app.core.host.silkgap.GapState
import io.legado.app.core.host.silkgap.SilkGapEvent
import io.legado.app.core.host.silkgap.SilkGapMark
import io.legado.app.core.host.silkgap.SilkGapStage
import io.legado.app.core.host.silkgap.SilkGapStats
import kotlin.math.abs
import kotlin.math.min

/**
 * 疏密均衡状态机迁移器（纯 JVM 整数，可单测）。
 *
 * 迁移要点：
 * - ① 密度差 diff = |经线密度 − 纬线密度|，整数绝对值不取负。
 * - ② 变形度 deformation = diff × tension / 1000；张力先验区间再除，除数 1000 恒正。
 * - ③ 密度差 > 300 即 wrinkled，落 Degraded 并计入起皱数。
 * - ④ 建议张力 = 1000 − min(1000, diff × 2)，钳回 0–1000；差越大建议张力越低。
 * - ⑤ 密度为负或张力越界 0–1000 落 Failed；四态封闭收口，无 null 兜底。
 *
 * Host 不取系统时钟；nowMs 由事件入参带入。
 */
class SilkGapHost {

    private companion object {
        /** 张力上界；下界为 0。 */
        const val TENSION_MAX = 1000

        /** 起皱阈值：密度差 > 300 即起皱。 */
        const val WRINKLE_DIFF = 300

        /** 变形度标度分母。 */
        const val DEFORM_SCALE = 1000

        /** 建议张力随密度差回落的倍距。 */
        const val SUGGEST_DROP = 2
    }

    /** 当前均衡快照（不可变，外部只读）。 */
    var state: GapState = GapState(0, 0, 0, 0, false, 0)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: SilkGapStage = SilkGapStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: SilkGapMark = SilkGapMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: SilkGapStats = SilkGapStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: SilkGapEvent): GapState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is SilkGapEvent.SetBalance -> onSetBalance(event.spec, event.nowMs)
            is SilkGapEvent.Reset -> onReset(event.nowMs)
        }
    }

    private fun onSetBalance(raw: GapSpec, nowMs: Long): GapState {
        if (stage == SilkGapStage.Failed) {
            return reject(nowMs)
        }
        if (raw.warpDensity < 0 || raw.weftDensity < 0) {
            fail("经纬密度为负：warp=${raw.warpDensity}, weft=${raw.weftDensity}", nowMs)
            return state
        }
        if (raw.tension < 0 || raw.tension > TENSION_MAX) {
            fail("张力越界 0–1000：tension=${raw.tension}", nowMs)
            return state
        }

        val diff = abs(raw.warpDensity - raw.weftDensity)
        val deformation = diff * raw.tension / DEFORM_SCALE
        val wrinkled = diff > WRINKLE_DIFF
        val suggestedTension = TENSION_MAX - min(TENSION_MAX, diff * SUGGEST_DROP)

        state = GapState(raw.warpDensity, raw.weftDensity, diff, deformation, wrinkled, suggestedTension)
        if (wrinkled) {
            stats = stats.copy(wrinkledCount = stats.wrinkledCount + 1)
            stage = SilkGapStage.Degraded
        } else {
            stats = stats.copy(balancedCount = stats.balancedCount + 1)
            stage = SilkGapStage.Ready
        }
        lastMark = SilkGapMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1, lastEventMs = nowMs)
        return state
    }

    private fun onReset(nowMs: Long): GapState {
        state = GapState(0, 0, 0, 0, false, 0)
        stage = SilkGapStage.Empty
        reason = ""
        lastMark = SilkGapMark.PLAIN
        stats = stats.copy(lastEventMs = nowMs)
        return state
    }

    private fun reject(nowMs: Long): GapState {
        lastMark = SilkGapMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1, lastEventMs = nowMs)
        return state
    }

    private fun fail(reasonText: String, nowMs: Long) {
        reason = reasonText
        stage = SilkGapStage.Failed
        lastMark = SilkGapMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1, lastEventMs = nowMs)
    }
}
