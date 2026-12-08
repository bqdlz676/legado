package io.legado.app.core.host.inkwashpan

import io.legado.app.core.host.inkwashpan.InkwashpanEvent
import io.legado.app.core.host.inkwashpan.InkwashpanMark
import io.legado.app.core.host.inkwashpan.InkwashpanStage
import io.legado.app.core.host.inkwashpan.InkwashpanStats
import io.legado.app.core.host.inkwashpan.WashSpec
import io.legado.app.core.host.inkwashpan.WashState
import kotlin.math.min

/**
 * 墨洗盆状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，浑浊度与换水
 * 规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① waterMl 钳到 [50, 1500]，越界计 clamped。
 * - ② brushCount 钳到 [0, 30]，越界计 clamped。
 * - ③ murkiness = min(1, brushCount × 60 / waterMl)，钳到 [0, 1]。
 * - ④ murkiness > 0.7 时 changeWater=true，计 changeWater。
 * - ⑤ 同 water+brush 重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / changeWater）/ Empty（未设水量）/ Failed。
 */
class InkwashpanHost {

    private companion object {
        /** 水量下限 ml（判据①）。 */
        const val WATER_MIN = 50f

        /** 水量上限 ml（判据①）。 */
        const val WATER_MAX = 1500f

        /** 笔数下限（判据②）。 */
        const val BRUSH_MIN = 0

        /** 笔数上限（判据②）。 */
        const val BRUSH_MAX = 30

        /** 每支笔折算浑浊度贡献（判据③）。 */
        const val MURK_BASE = 60f

        /** 浑浊度归一上限（判据③）。 */
        const val MURK_MAX = 1f

        /** 换水浑浊度阈值（判据④）。 */
        const val CHANGE_THRESHOLD = 0.7f
    }

    /** 当前水盆快照（不可变，外部只读）。 */
    var state: WashState = WashState(
        spec = WashSpec(waterMl = WATER_MIN, brushCount = 0),
        murkiness = 0f,
        changeWater = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkwashpanStage = InkwashpanStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkwashpanMark = InkwashpanMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkwashpanStats = InkwashpanStats.Empty
        private set

    /** 水量是否已设置；未设置落 Empty（判据⑥）。 */
    private var waterKnown: Boolean = false

    /** 当前水量（钳制后）。 */
    private var water: Float = WATER_MIN

    /** 当前笔数（钳制后）。 */
    private var brush: Int = 0

    /** 上一条原始水量；用于判据⑤幂等比对。 */
    private var lastRawWater: Float? = null

    /** 上一条原始笔数；用于判据⑤幂等比对。 */
    private var lastRawBrush: Int? = null

    /** 当前换水标记（快照回读）。 */
    private var changeWater: Boolean = false

    /** 上一帧换水状态：用于 false→true 边沿触发，避免同一记录被两个 setter 重复计次。 */
    private var wasChangeWater: Boolean = false

    /** 降级置位：发生过 clamped / changeWater 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkwashpanEvent): WashState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkwashpanEvent.SetWater -> onSetWater(event.ml)
            is InkwashpanEvent.DataReady -> onDataReady(event.n)
            InkwashpanEvent.Reset -> onReset()
        }
    }

    private fun onSetWater(ml: Float): WashState {
        if (stage == InkwashpanStage.Failed) {
            return reject()
        }
        if (ml.isNaN() || ml.isInfinite()) {
            fail("水量非有限值：$ml")
            return state
        }

        val clamped = ml < WATER_MIN || ml > WATER_MAX
        water = ml.coerceIn(WATER_MIN, WATER_MAX)
        waterKnown = true
        val idempotent = lastRawWater != null && lastRawBrush != null &&
            lastRawWater == ml && lastRawBrush == brush
        lastRawWater = ml
        lastRawBrush = brush

        refreshChangeWater()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkwashpanMark.CLAMPED
            }
            changeWater -> lastMark = InkwashpanMark.CHANGE_WATER
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkwashpanMark.IDEMPOTENT
            }
            else -> lastMark = InkwashpanMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onDataReady(n: Int): WashState {
        if (stage == InkwashpanStage.Failed) {
            return reject()
        }
        // 判据⑥：未设水量时笔数动作被拒，快照保持空态。
        if (!waterKnown) {
            return reject()
        }

        val clamped = n < BRUSH_MIN || n > BRUSH_MAX
        brush = if (clamped) n.coerceIn(BRUSH_MIN, BRUSH_MAX) else n
        val idempotent = lastRawWater != null && lastRawBrush != null &&
            lastRawWater == water && lastRawBrush == n
        lastRawWater = water
        lastRawBrush = n

        refreshChangeWater()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkwashpanMark.CLAMPED
            }
            changeWater -> lastMark = InkwashpanMark.CHANGE_WATER
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkwashpanMark.IDEMPOTENT
            }
            else -> lastMark = InkwashpanMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): WashState {
        water = WATER_MIN
        brush = 0
        waterKnown = false
        changeWater = false
        wasChangeWater = false
        lastRawWater = null
        lastRawBrush = null
        degraded = false
        stage = InkwashpanStage.Empty
        reason = null
        lastMark = InkwashpanMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkwashpanStage.Failed) {
            return
        }
        stage = when {
            !waterKnown -> InkwashpanStage.Empty
            degraded -> InkwashpanStage.Degraded
            else -> InkwashpanStage.Ready
        }
    }

    private fun reject(): WashState {
        lastMark = InkwashpanMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkwashpanStage.Failed
        lastMark = InkwashpanMark.INVALID
    }

    private fun publish(): WashState {
        val murkiness = computeMurkiness()
        state = WashState(
            spec = WashSpec(waterMl = water, brushCount = brush),
            murkiness = murkiness,
            changeWater = changeWater,
        )
        return state
    }

    /** 浑浊度 = min(1, 笔数 × 60 / 水量)，钳到 [0, 1]（判据③）。 */
    private fun computeMurkiness(): Float {
        val raw = brush.toFloat() * MURK_BASE / water
        return min(MURK_MAX, raw.coerceIn(0f, MURK_MAX))
    }

    /** 合取从属标记：只在 false→true 边沿累计，两个 setter 共用本段判定，同一条记录不双计。 */
    private fun refreshChangeWater() {
        val next = computeMurkiness() > CHANGE_THRESHOLD
        if (next && !wasChangeWater) {
            degraded = true
            stats = stats.copy(changeWaterCount = stats.changeWaterCount + 1)
        }
        wasChangeWater = next
        changeWater = next
    }
}
