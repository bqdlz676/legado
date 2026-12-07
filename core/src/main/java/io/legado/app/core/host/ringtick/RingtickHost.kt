package io.legado.app.core.host.ringtick

import io.legado.app.core.host.ringtick.RingtickEvent
import io.legado.app.core.host.ringtick.RingtickMark
import io.legado.app.core.host.ringtick.RingtickStage
import io.legado.app.core.host.ringtick.RingtickStats
import io.legado.app.core.host.ringtick.TickSlot
import io.legado.app.core.host.ringtick.TickState
import kotlin.math.max

/**
 * 刻度分布状态机迁移器（纯 JVM，可单测；不读系统钟、不持平台类型）。
 *
 * 迁移要点：
 * - 章数 <=0 落 Empty 并记 INVALID；章数为正才均分 360°；
 * - 主刻度间隔 = ceil(章数 / 5)，其余为次刻度；
 * - 像素间距 = 周长 × 角距 / 360；周长 <=0 时间距退化 0，落 Degraded；
 * - 角位 = 下标 × 360 / 章数，整数除法，全部角位落在 [0, 359]。
 */
class RingtickHost {

    /** 当前刻度分布快照（不可变，外部只读）。 */
    var state: TickState = emptyState()
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: RingtickStage = RingtickStage.Empty
        private set

    /** Failed / Degraded 携带的原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: RingtickMark = RingtickMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: RingtickStats = RingtickStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: RingtickEvent): TickState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is RingtickEvent.SetSpec -> onSetSpec(event.chapterCount, event.perimeterPx)
            RingtickEvent.Reset -> onReset()
            is RingtickEvent.DataMissing -> onDataMissing(event.reason)
        }
    }

    private fun onSetSpec(chapterCount: Int, perimeterPx: Int): TickState {
        if (chapterCount <= 0) {
            lastMark = RingtickMark.INVALID
            reason = "chapter count missing"
            stage = RingtickStage.Empty
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            return state
        }
        val majorEvery = max(1, (chapterCount + 4) / 5)
        val spacingDegrees = DEG_FULL / chapterCount
        val spacingPx = if (perimeterPx > 0) {
            perimeterPx * spacingDegrees / DEG_FULL
        } else {
            0
        }
        val slots = List(chapterCount) { index ->
            TickSlot(
                index = index,
                angleDeg = index * DEG_FULL / chapterCount,
                major = index % majorEvery == 0,
            )
        }
        val majorEmitted = slots.count { it.major }
        val perimeterMissing = perimeterPx <= 0
        state = TickState(
            slots = slots,
            spacingDegrees = spacingDegrees,
            spacingPx = spacingPx,
            majorEvery = majorEvery,
        )
        reason = ""
        stage = if (perimeterMissing) RingtickStage.Degraded else RingtickStage.Ready
        lastMark = if (perimeterMissing) RingtickMark.DEGRADED_PERIMETER else RingtickMark.PLAIN
        stats = stats.copy(
            successCount = stats.successCount + 1,
            majorCount = stats.majorCount + majorEmitted,
            degradedCount = if (perimeterMissing) stats.degradedCount + 1 else stats.degradedCount,
        )
        return state
    }

    private fun onReset(): TickState {
        state = emptyState()
        stage = RingtickStage.Empty
        reason = ""
        lastMark = RingtickMark.PLAIN
        return state
    }

    private fun onDataMissing(reason: String): TickState {
        this.reason = reason
        stage = RingtickStage.Failed
        lastMark = RingtickMark.INVALID
        return state
    }

    companion object {
        /** 整圆角度。 */
        const val DEG_FULL: Int = 360

        private fun emptyState(): TickState = TickState(
            slots = emptyList(),
            spacingDegrees = 0,
            spacingPx = 0,
            majorEvery = 1,
        )
    }
}
