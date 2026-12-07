package io.legado.app.core.host.silkwarp

import io.legado.app.core.host.silkwarp.SilkWarpEvent
import io.legado.app.core.host.silkwarp.SilkWarpMark
import io.legado.app.core.host.silkwarp.SilkWarpStage
import io.legado.app.core.host.silkwarp.SilkWarpStats
import io.legado.app.core.host.silkwarp.WarpSpec
import io.legado.app.core.host.silkwarp.WarpState

/**
 * 经线密度状态机迁移器（纯 JVM 整数，可单测）。
 *
 * 迁移要点：
 * - ① 经线总根数 = density × width，整数相乘不丢根。
 * - ② 根距 spacing = width × 10 / total（先判 total > 0 再除）；末根余量 = 幅宽分距 − 总根数 × 根距。
 * - ③ 末根余量 ≥ 半根距即 needSupplement，计入补根数。
 * - ④ density / width 超过上限钳回，计 clamped，落 Degraded。
 * - ⑤ density 或 width 为零不入算，落 Empty 计 invalid；负值落 Failed。
 * - ⑥ 四态 Ready / Degraded / Empty / Failed 封闭收口，无 null 兜底。
 *
 * Host 不取系统时钟；nowMs 由事件入参带入。
 */
class SilkWarpHost {

    private companion object {
        /** 密度上限（根/寸），越界钳回。 */
        const val MAX_DENSITY = 9999

        /** 幅宽上限（寸），越界钳回。 */
        const val MAX_WIDTH = 9999

        /** 一寸折合的分距。 */
        const val FEN_PER_CUN = 10
    }

    /** 当前经线快照（不可变，外部只读）。 */
    var state: WarpState = WarpState(0, 0, 0, 0, 0, false)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: SilkWarpStage = SilkWarpStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: SilkWarpMark = SilkWarpMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: SilkWarpStats = SilkWarpStats.Empty
        private set

    /** 降级置位：发生过钳制即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: SilkWarpEvent): WarpState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is SilkWarpEvent.SetLoom -> onSetLoom(event.spec, event.nowMs)
            is SilkWarpEvent.Reset -> onReset(event.nowMs)
        }
    }

    private fun onSetLoom(raw: WarpSpec, nowMs: Long): WarpState {
        if (stage == SilkWarpStage.Failed) {
            return reject(nowMs)
        }
        if (raw.density < 0 || raw.width < 0) {
            fail("经线密度或幅宽为负：density=${raw.density}, width=${raw.width}", nowMs)
            return state
        }

        var clamped = false
        var density = raw.density
        var width = raw.width
        if (density > MAX_DENSITY) {
            density = MAX_DENSITY
            clamped = true
        }
        if (width > MAX_WIDTH) {
            width = MAX_WIDTH
            clamped = true
        }

        if (density == 0 || width == 0) {
            stage = SilkWarpStage.Empty
            lastMark = SilkWarpMark.INVALID
            stats = stats.copy(invalidCount = stats.invalidCount + 1, lastEventMs = nowMs)
            state = WarpState(density, width, 0, 0, 0, false)
            return state
        }

        val total = density * width
        val spacing = width * FEN_PER_CUN / total
        val tail = width * FEN_PER_CUN - total * spacing
        val needSupplement = tail * 2 >= spacing

        state = WarpState(density, width, total, spacing, tail, needSupplement)
        if (needSupplement) {
            stats = stats.copy(supplementCount = stats.supplementCount + 1)
        }
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) SilkWarpMark.CLAMPED else SilkWarpMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1, lastEventMs = nowMs)
        stage = if (degraded) SilkWarpStage.Degraded else SilkWarpStage.Ready
        return state
    }

    private fun onReset(nowMs: Long): WarpState {
        state = WarpState(0, 0, 0, 0, 0, false)
        stage = SilkWarpStage.Empty
        reason = ""
        lastMark = SilkWarpMark.PLAIN
        degraded = false
        stats = stats.copy(lastEventMs = nowMs)
        return state
    }

    private fun reject(nowMs: Long): WarpState {
        lastMark = SilkWarpMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1, lastEventMs = nowMs)
        return state
    }

    private fun fail(reasonText: String, nowMs: Long) {
        reason = reasonText
        stage = SilkWarpStage.Failed
        lastMark = SilkWarpMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1, lastEventMs = nowMs)
    }
}
