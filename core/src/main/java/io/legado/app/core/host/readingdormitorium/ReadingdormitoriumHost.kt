package io.legado.app.core.host.readingdormitorium

import io.legado.app.core.host.readingdormitorium.DormitoriumSpec
import io.legado.app.core.host.readingdormitorium.DormitoriumState
import io.legado.app.core.host.readingdormitorium.ReadingdormitoriumEvent
import io.legado.app.core.host.readingdormitorium.ReadingdormitoriumMark
import io.legado.app.core.host.readingdormitorium.ReadingdormitoriumStage
import io.legado.app.core.host.readingdormitorium.ReadingdormitoriumStats
import kotlin.math.min

/**
 * 寝阁状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，铺位 / 熄灯钳制、
 * 安睡折算与辗转判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① cotCount 钳到 [1, 40]，越界计 clamped。
 * - ② darkHours 钳到 [0, 12]，越界计 clamped。
 * - ③ rest = min(1, (40-铺)/39×0.45 + 灭/12×0.55)，钳到 [0, 1]。
 * - ④ darkHours < 5 时 restless=true，计 restless。
 * - ⑤ 同位同灭幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / restless）/ Empty（未设铺位）/ Failed。
 */
class ReadingdormitoriumHost {

    private companion object {
        /** 铺位数下限（判据①）。 */
        const val COT_MIN = 1

        /** 铺位数上限（判据①）。 */
        const val COT_MAX = 40

        /** 铺位折算基准：40 铺时铺位项为 0（判据③）。 */
        const val COT_BASE = 40f

        /** 铺位归一跨度：40 到 1 差 39（判据③）。 */
        const val COT_SPAN = 39f

        /** 铺位项权重（判据③）。 */
        const val COT_WEIGHT = 0.45f

        /** 熄灯时数下限（判据②）。 */
        const val DARK_MIN = 0

        /** 熄灯时数上限（判据②）。 */
        const val DARK_MAX = 12

        /** 熄灯折算基准：12 小时熄灯项为 1（判据③）。 */
        const val DARK_BASE = 12f

        /** 熄灯项权重（判据③）。 */
        const val DARK_WEIGHT = 0.55f

        /** 安睡归一下限（判据③）。 */
        const val REST_MIN = 0f

        /** 安睡归一上限（判据③）。 */
        const val REST_MAX = 1f

        /** 辗转闸门：熄灯时数严格小于 5 小时才判辗转（判据④）。 */
        const val RESTLESS_GATE = 5
    }

    /** 当前寝阁快照（不可变，外部只读）。 */
    var state: DormitoriumState = DormitoriumState(
        spec = DormitoriumSpec(cotCount = COT_MIN, darkHours = DARK_MIN),
        rest = 0f,
        restless = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingdormitoriumStage = ReadingdormitoriumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingdormitoriumMark = ReadingdormitoriumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingdormitoriumStats = ReadingdormitoriumStats.Empty
        private set

    /** 当前铺位数（已钳制）。 */
    private var cots: Int = COT_MIN

    /** 当前熄灯时数（已钳制）。 */
    private var dark: Int = DARK_MIN

    /** 是否已设铺位（判据⑥ Empty 口径）。 */
    private var cotsKnown: Boolean = false

    /** 是否已设熄灯；未设前不触发辗转标记，避免空数据误报。 */
    private var darkKnown: Boolean = false

    /** 当前辗转标记（快照回读）。 */
    private var restless: Boolean = false

    /** 当前安睡度（快照回读）。 */
    private var rest: Float = 0f

    /** 上一条原始铺位数；用于判据⑤幂等比对。 */
    private var rawCots: Int? = null

    /** 上一条原始熄灯时数；用于判据⑤幂等比对。 */
    private var rawDark: Int? = null

    /** 降级置位：发生过 clamped / restless 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingdormitoriumEvent): DormitoriumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingdormitoriumEvent.SetCots -> onSetCots(event.n)
            is ReadingdormitoriumEvent.SetDark -> onSetDark(event.h)
            ReadingdormitoriumEvent.Reset -> onReset()
        }
    }

    private fun onSetCots(n: Int): DormitoriumState {
        if (stage == ReadingdormitoriumStage.Failed) {
            return reject()
        }
        cotsKnown = true

        // 判据⑤：连续同位同灭幂等，早退不改状态，避免重复累加辗转 / 钳制计数。
        val idempotent = rawCots != null && rawCots == n && rawDark != null && rawDark == dark
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingdormitoriumMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < COT_MIN || n > COT_MAX
        cots = n.coerceIn(COT_MIN, COT_MAX)
        rawCots = n
        rawDark = dark

        recomputeRest()
        // 辗转由熄灯闸门判定；铺位事件只回读快照标记，不重复累计辗转计数，避免同态双计。
        restless = cotsKnown && dark < RESTLESS_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadingdormitoriumMark.CLAMPED
        } else {
            lastMark = ReadingdormitoriumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetDark(h: Int): DormitoriumState {
        if (stage == ReadingdormitoriumStage.Failed) {
            return reject()
        }
        // 判据⑥：未设铺位时熄灯上报被拒，快照保持 Empty。
        if (!cotsKnown) {
            return reject()
        }
        darkKnown = true

        // 判据⑤：连续同灭同位幂等，早退不改状态。
        val idempotent = rawCots != null && rawDark != null && rawDark == h
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingdormitoriumMark.IDEMPOTENT
            return publish()
        }

        val clamped = h < DARK_MIN || h > DARK_MAX
        dark = h.coerceIn(DARK_MIN, DARK_MAX)
        rawDark = h

        recomputeRest()
        restless = dark < RESTLESS_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingdormitoriumMark.CLAMPED
            }
            restless -> {
                degraded = true
                stats = stats.copy(restlessCount = stats.restlessCount + 1)
                lastMark = ReadingdormitoriumMark.RESTLESS
            }
            else -> lastMark = ReadingdormitoriumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：安睡 = min(1, (40-铺)/39×0.45 + 灭/12×0.55)，再钳到 [0, 1]。 */
    private fun recomputeRest() {
        val cotPart = (COT_BASE - cots.toFloat()) / COT_SPAN * COT_WEIGHT
        val darkPart = dark.toFloat() / DARK_BASE * DARK_WEIGHT
        val rawRest = cotPart + darkPart
        rest = min(REST_MAX, rawRest.coerceIn(REST_MIN, REST_MAX))
    }

    private fun onReset(): DormitoriumState {
        cots = COT_MIN
        dark = DARK_MIN
        cotsKnown = false
        darkKnown = false
        restless = false
        rest = 0f
        rawCots = null
        rawDark = null
        degraded = false
        stage = ReadingdormitoriumStage.Empty
        reason = null
        lastMark = ReadingdormitoriumMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingdormitoriumStage.Failed) {
            return
        }
        stage = when {
            !cotsKnown -> ReadingdormitoriumStage.Empty
            degraded -> ReadingdormitoriumStage.Degraded
            else -> ReadingdormitoriumStage.Ready
        }
    }

    private fun reject(): DormitoriumState {
        lastMark = ReadingdormitoriumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 预留收口：本包输入恒为 Int，无非法浮点可进；保留分支与 Failed 态以对齐三包四态契约。
        reason = reasonText
        stage = ReadingdormitoriumStage.Failed
        lastMark = ReadingdormitoriumMark.INVALID
    }

    private fun publish(): DormitoriumState {
        state = DormitoriumState(
            spec = DormitoriumSpec(cotCount = cots, darkHours = dark),
            rest = rest,
            restless = restless,
        )
        return state
    }
}
