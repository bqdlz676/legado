package io.legado.app.core.host.silkweft

import io.legado.app.core.host.silkweft.SilkWeftEvent
import io.legado.app.core.host.silkweft.SilkWeftMark
import io.legado.app.core.host.silkweft.SilkWeftStage
import io.legado.app.core.host.silkweft.SilkWeftStats
import io.legado.app.core.host.silkweft.WeftSpec
import io.legado.app.core.host.silkweft.WeftState

/**
 * 纬线密度状态机迁移器（纯 JVM 整数，可单测）。
 *
 * 迁移要点：
 * - ① 纬线总根数 = density × length，整数相乘不丢根。
 * - ② 每厘根数 perLi = density / 100（先判 density > 0 再除），余数落 perLiRemainder。
 * - ③ 总根数低于加边下限或每厘无纬线即 needSelvage，计入加边数。
 * - ④ density / length 超过上限钳回，计 clamped，落 Degraded。
 * - ⑤ density 或 length 为零不入算，落 Empty 计 invalid；负值落 Failed。
 * - ⑥ 四态 Ready / Degraded / Empty / Failed 封闭收口，无 null 兜底。
 *
 * Host 不取系统时钟；nowMs 由事件入参带入。
 */
class SilkWeftHost {

    private companion object {
        /** 密度上限（根/尺），越界钳回。 */
        const val MAX_DENSITY = 9999

        /** 幅长上限（尺），越界钳回。 */
        const val MAX_LENGTH = 9999

        /** 一尺折合的厘数。 */
        const val LI_PER_CHI = 100

        /** 加边下限：总根数低于此值即需加边。 */
        const val SELVAGE_MIN = 20
    }

    /** 当前纬线快照（不可变，外部只读）。 */
    var state: WeftState = WeftState(0, 0, 0, 0, 0, false)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: SilkWeftStage = SilkWeftStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: SilkWeftMark = SilkWeftMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: SilkWeftStats = SilkWeftStats.Empty
        private set

    /** 降级置位：发生过钳制即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: SilkWeftEvent): WeftState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is SilkWeftEvent.SetLoom -> onSetLoom(event.spec, event.nowMs)
            is SilkWeftEvent.Reset -> onReset(event.nowMs)
        }
    }

    private fun onSetLoom(raw: WeftSpec, nowMs: Long): WeftState {
        if (stage == SilkWeftStage.Failed) {
            return reject(nowMs)
        }
        if (raw.density < 0 || raw.length < 0) {
            fail("纬线密度或幅长为负：density=${raw.density}, length=${raw.length}", nowMs)
            return state
        }

        var clamped = false
        var density = raw.density
        var length = raw.length
        if (density > MAX_DENSITY) {
            density = MAX_DENSITY
            clamped = true
        }
        if (length > MAX_LENGTH) {
            length = MAX_LENGTH
            clamped = true
        }

        if (density == 0 || length == 0) {
            stage = SilkWeftStage.Empty
            lastMark = SilkWeftMark.INVALID
            stats = stats.copy(invalidCount = stats.invalidCount + 1, lastEventMs = nowMs)
            state = WeftState(density, length, 0, 0, 0, false)
            return state
        }

        val total = density * length
        val perLi = density / LI_PER_CHI
        val perLiRemainder = density % LI_PER_CHI
        val needSelvage = total < SELVAGE_MIN || perLi == 0

        state = WeftState(density, length, total, perLi, perLiRemainder, needSelvage)
        if (needSelvage) {
            stats = stats.copy(selvageCount = stats.selvageCount + 1)
        }
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) SilkWeftMark.CLAMPED else SilkWeftMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1, lastEventMs = nowMs)
        stage = if (degraded) SilkWeftStage.Degraded else SilkWeftStage.Ready
        return state
    }

    private fun onReset(nowMs: Long): WeftState {
        state = WeftState(0, 0, 0, 0, 0, false)
        stage = SilkWeftStage.Empty
        reason = ""
        lastMark = SilkWeftMark.PLAIN
        degraded = false
        stats = stats.copy(lastEventMs = nowMs)
        return state
    }

    private fun reject(nowMs: Long): WeftState {
        lastMark = SilkWeftMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1, lastEventMs = nowMs)
        return state
    }

    private fun fail(reasonText: String, nowMs: Long) {
        reason = reasonText
        stage = SilkWeftStage.Failed
        lastMark = SilkWeftMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1, lastEventMs = nowMs)
    }
}
