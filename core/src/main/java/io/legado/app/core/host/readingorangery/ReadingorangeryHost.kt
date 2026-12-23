package io.legado.app.core.host.readingorangery

import io.legado.app.core.host.readingorangery.OrangerySpec
import io.legado.app.core.host.readingorangery.OrangeryState
import io.legado.app.core.host.readingorangery.ReadingorangeryEvent
import io.legado.app.core.host.readingorangery.ReadingorangeryMark
import io.legado.app.core.host.readingorangery.ReadingorangeryStage
import io.legado.app.core.host.readingorangery.ReadingorangeryStats
import kotlin.math.min

/**
 * 橙园温室状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，格数 / 湿度钳制、
 * 冬日阅读光折算与返潮判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① glassPaneCount 钳到 [4, 40]，越界计 clamped。
 * - ② humidityRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ winterLight = min(1, 格数/40×0.6 + (1 − 湿度)×0.4)，钳到 [0, 1]。
 * - ④ humidityRatio > 0.8 时 damp=true，计 damp。
 * - ⑤ 同格同湿幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / damp）/ Empty（未设玻璃）/ Failed。
 */
class ReadingorangeryHost {

    private companion object {
        /** 玻璃格数下限（判据①）。 */
        const val PANE_MIN = 4

        /** 玻璃格数上限（判据①）。 */
        const val PANE_MAX = 40

        /** 格数折算基准：40 格时格数项为 1（判据③）。 */
        const val PANE_BASE = 40f

        /** 湿度下限（判据②）。 */
        const val HUM_MIN = 0f

        /** 湿度上限（判据②）。 */
        const val HUM_MAX = 1f

        /** 格数项权重（判据③）。 */
        const val PANE_WEIGHT = 0.6f

        /** 湿度项权重（判据③）。 */
        const val HUM_WEIGHT = 0.4f

        /** 阅读光下限（判据③）。 */
        const val LIGHT_MIN = 0f

        /** 阅读光上限（判据③）。 */
        const val LIGHT_MAX = 1f

        /** 返潮湿度闸门：湿度严格大于 0.8 才计入（判据④）。 */
        const val DAMP_GATE = 0.8f
    }

    /** 当前温室快照（不可变，外部只读）。 */
    var state: OrangeryState = OrangeryState(
        spec = OrangerySpec(glassPaneCount = PANE_MIN, humidityRatio = HUM_MIN),
        winterLight = 0f,
        damp = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingorangeryStage = ReadingorangeryStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingorangeryMark = ReadingorangeryMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingorangeryStats = ReadingorangeryStats.Empty
        private set

    /** 当前玻璃格数（已钳制）。 */
    private var panes: Int = PANE_MIN

    /** 当前湿度比（已钳制）。 */
    private var humidity: Float = HUM_MIN

    /** 是否已设玻璃（判据⑥ Empty 口径）。 */
    private var panesKnown: Boolean = false

    /** 当前返潮标记（快照回读）。 */
    private var damp: Boolean = false

    /** 当前冬日阅读光（快照回读）。 */
    private var winterLight: Float = 0f

    /** 上一条原始格数；用于判据⑤幂等比对。 */
    private var rawPanes: Int? = null

    /** 上一条原始湿度；用于判据⑤幂等比对。 */
    private var rawHumidity: Float? = null

    /** 降级置位：发生过 clamped / damp 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingorangeryEvent): OrangeryState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingorangeryEvent.SetPanes -> onSetPanes(event.n)
            is ReadingorangeryEvent.SetHumidity -> onSetHumidity(event.r)
            ReadingorangeryEvent.Reset -> onReset()
        }
    }

    private fun onSetPanes(n: Int): OrangeryState {
        if (stage == ReadingorangeryStage.Failed) {
            return reject()
        }
        panesKnown = true

        // 判据⑤：连续同格同湿幂等，早退不改状态，避免重复累加返潮 / 钳制计数。
        val idempotent = rawPanes != null && rawPanes == n && rawHumidity != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingorangeryMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < PANE_MIN || n > PANE_MAX
        panes = n.coerceIn(PANE_MIN, PANE_MAX)
        rawPanes = n

        recomputeLight()
        // 返潮只由湿度闸门决定：格数事件只回读快照标记，不重复累计返潮计数，避免同态双计。
        damp = humidity > DAMP_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadingorangeryMark.CLAMPED
        } else {
            lastMark = ReadingorangeryMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetHumidity(r: Float): OrangeryState {
        if (stage == ReadingorangeryStage.Failed) {
            return reject()
        }
        if (r.isNaN() || r.isInfinite()) {
            fail("湿度比非有限值：$r")
            return state
        }
        // 判据⑥：未设玻璃时湿度上报被拒，快照保持 Empty。
        if (!panesKnown) {
            return reject()
        }

        // 判据⑤：连续同湿同格幂等，早退不改状态。
        val idempotent = rawPanes != null && rawHumidity != null && rawHumidity == r
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingorangeryMark.IDEMPOTENT
            return publish()
        }

        val clamped = r < HUM_MIN || r > HUM_MAX
        humidity = r.coerceIn(HUM_MIN, HUM_MAX)
        rawHumidity = r

        recomputeLight()
        damp = humidity > DAMP_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingorangeryMark.CLAMPED
            }
            damp -> {
                degraded = true
                stats = stats.copy(dampCount = stats.dampCount + 1)
                lastMark = ReadingorangeryMark.DAMP
            }
            else -> lastMark = ReadingorangeryMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：阅读光 = min(1, 格数/40×0.6 + (1 − 湿度)×0.4)，再钳到 [0, 1]。 */
    private fun recomputeLight() {
        val panePart = panes.toFloat() / PANE_BASE * PANE_WEIGHT
        val humPart = (1 - humidity) * HUM_WEIGHT
        val rawLight = panePart + humPart
        winterLight = min(LIGHT_MAX, rawLight.coerceIn(LIGHT_MIN, LIGHT_MAX))
    }

    private fun onReset(): OrangeryState {
        panes = PANE_MIN
        humidity = HUM_MIN
        panesKnown = false
        damp = false
        winterLight = 0f
        rawPanes = null
        rawHumidity = null
        degraded = false
        stage = ReadingorangeryStage.Empty
        reason = null
        lastMark = ReadingorangeryMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingorangeryStage.Failed) {
            return
        }
        stage = when {
            !panesKnown -> ReadingorangeryStage.Empty
            degraded -> ReadingorangeryStage.Degraded
            else -> ReadingorangeryStage.Ready
        }
    }

    private fun reject(): OrangeryState {
        lastMark = ReadingorangeryMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ReadingorangeryStage.Failed
        lastMark = ReadingorangeryMark.INVALID
    }

    private fun publish(): OrangeryState {
        state = OrangeryState(
            spec = OrangerySpec(glassPaneCount = panes, humidityRatio = humidity),
            winterLight = winterLight,
            damp = damp,
        )
        return state
    }
}
