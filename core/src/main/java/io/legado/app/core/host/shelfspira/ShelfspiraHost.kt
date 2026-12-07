package io.legado.app.core.host.shelfspira

import io.legado.app.core.host.shelfspira.SpiraEvent
import io.legado.app.core.host.shelfspira.SpiraMark
import io.legado.app.core.host.shelfspira.SpiraStage
import io.legado.app.core.host.shelfspira.ShelfspiraStats
import io.legado.app.core.host.shelfspira.SpiraSpec
import io.legado.app.core.host.shelfspira.SpiraState

/**
 * 螺旋状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，圈数 / 螺距钳制与
 * 松弛判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① turns 钳到 [1, 24]，越界计 clamped。
 * - ② pitchMm 钳到 [4, 40]，越界计 clamped。
 * - ③ tension = min(1, 圈数/24×0.55 + (40−螺距)/36×0.45)，再钳到 [0,1]。
 * - ④ pitchMm > 32 时 slack=true，计 slack。
 * - ⑤ 同圈数 / 螺距重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped/slack）/ Empty（未设圈数）/ Failed。
 */
class ShelfspiraHost {

    private companion object {
        /** 圈数下限（判据①）。 */
        const val TURNS_MIN = 1

        /** 圈数上限（判据①）。 */
        const val TURNS_MAX = 24

        /** 螺距下限（判据②）。 */
        const val PITCH_MIN = 4

        /** 螺距上限（判据②）。 */
        const val PITCH_MAX = 40

        /** 松弛阈值：螺距严格大于此值判 slack（判据④）。 */
        const val SLACK_ABOVE = 32

        /** 圈数折合张紧度权重（判据③）。 */
        const val WEIGHT_TURNS = 0.55f

        /** 螺距折合张紧度权重（判据③）。 */
        const val WEIGHT_PITCH = 0.45f
    }

    /** 当前螺旋快照（不可变，外部只读）；未设圈数时规格为零值。 */
    var state: SpiraState = SpiraState(
        spec = SpiraSpec(turns = 0, pitchMm = 0),
        tension = 0f,
        slack = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: SpiraStage = SpiraStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: SpiraMark = SpiraMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfspiraStats = ShelfspiraStats.Empty
        private set

    /** 当前圈数；null 表示未设圈数（Empty）。 */
    private var turns: Int? = null

    /** 当前螺距（判据②）。 */
    private var pitch: Int = 0

    /** 是否已设过圈数；未设落 Empty（判据⑥）。 */
    private var turnsSet: Boolean = false

    /** 螺距是否已设过；用于区分首次下发与同值幂等。 */
    private var pitchSet: Boolean = false

    /** 降级置位：发生过 clamped / slack 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: SpiraEvent): SpiraState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is SpiraEvent.SetTurns -> onSetTurns(event.n)
            is SpiraEvent.SetPitch -> onSetPitch(event.mm)
            is SpiraEvent.Reset -> onReset()
        }
    }

    private fun onSetTurns(raw: Int): SpiraState {
        if (stage == SpiraStage.Failed) {
            return reject()
        }
        val stored = turns
        if (turnsSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = SpiraMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < TURNS_MIN || raw > TURNS_MAX
        turns = raw.coerceIn(TURNS_MIN, TURNS_MAX)
        turnsSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) SpiraMark.CLAMPED else SpiraMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetPitch(raw: Int): SpiraState {
        if (stage == SpiraStage.Failed) {
            return reject()
        }
        if (!turnsSet) {
            return reject()
        }
        if (pitchSet && raw == pitch) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = SpiraMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < PITCH_MIN || raw > PITCH_MAX
        pitch = raw.coerceIn(PITCH_MIN, PITCH_MAX)
        pitchSet = true
        val slack = pitch > SLACK_ABOVE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (slack) {
            degraded = true
            stats = stats.copy(slackCount = stats.slackCount + 1)
        }
        lastMark = when {
            slack -> SpiraMark.SLACK
            clamped -> SpiraMark.CLAMPED
            else -> SpiraMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): SpiraState {
        turns = null
        pitch = 0
        turnsSet = false
        pitchSet = false
        degraded = false
        reason = null
        stage = SpiraStage.Empty
        lastMark = SpiraMark.PLAIN
        return publish()
    }

    /** 张紧度：圈数/24×0.55 + (40−螺距)/36×0.45，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun tensionOf(): Float {
        val turnsPart = (turns ?: 0) / 24f * WEIGHT_TURNS
        val pitchPart = (PITCH_MAX - pitch).toFloat() / 36f * WEIGHT_PITCH
        val raw = minOf(1f, turnsPart + pitchPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 松弛：螺距严格大于 32（判据④）。 */
    private fun slackOf(): Boolean = pitch > SLACK_ABOVE

    private fun refreshStage() {
        if (stage == SpiraStage.Failed) {
            return
        }
        stage = when {
            !turnsSet -> SpiraStage.Empty
            degraded -> SpiraStage.Degraded
            else -> SpiraStage.Ready
        }
    }

    private fun reject(): SpiraState {
        lastMark = SpiraMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = SpiraStage.Failed
        lastMark = SpiraMark.INVALID
    }

    private fun publish(): SpiraState {
        val spec = SpiraSpec(turns = turns ?: 0, pitchMm = pitch)
        state = SpiraState(spec = spec, tension = tensionOf(), slack = slackOf())
        return state
    }
}
