package io.legado.app.core.host.readingcalefactory

import io.legado.app.core.host.readingcalefactory.CalefactorySpec
import io.legado.app.core.host.readingcalefactory.CalefactoryState
import io.legado.app.core.host.readingcalefactory.ReadingcalefactoryEvent
import io.legado.app.core.host.readingcalefactory.ReadingcalefactoryMark
import io.legado.app.core.host.readingcalefactory.ReadingcalefactoryStage
import io.legado.app.core.host.readingcalefactory.ReadingcalefactoryStats
import kotlin.math.abs
import kotlin.math.min

/**
 * 取暖室状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，炉口 / 室温钳制、
 * 舒适折算与燥热判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① hearthCount 钳到 [0, 6]，越界计 clamped。
 * - ② roomTempC 钳到 [5, 40]，越界计 clamped。
 * - ③ comfort = min(1, (1-|22-温|/18)×0.6 + (6-口)/6×0.4)，钳到 [0, 1]。
 * - ④ roomTempC > 32 时 stuffy=true，计 stuffy。
 * - ⑤ 同口同温幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / stuffy）/ Empty（未设炉口）/ Failed。
 */
class ReadingcalefactoryHost {

    private companion object {
        /** 炉口数下限（判据①）。 */
        const val HEARTH_MIN = 0

        /** 炉口数上限（判据①）。 */
        const val HEARTH_MAX = 6

        /** 炉口折算基准：6 口时炉口项为 0（判据③）。 */
        const val HEARTH_BASE = 6f

        /** 炉口归一跨度：6 口到 0 口差 6（判据③）。 */
        const val HEARTH_SPAN = 6f

        /** 炉口项权重（判据③）。 */
        const val HEARTH_WEIGHT = 0.4f

        /** 室温下限（判据②）。 */
        const val TEMP_MIN = 5

        /** 室温上限（判据②）。 */
        const val TEMP_MAX = 40

        /** 室温折算基准：22 摄氏度为最适温（判据③）。 */
        const val TEMP_BASE = 22f

        /** 室温归一跨度：22 到 40 差 18（判据③）。 */
        const val TEMP_SPAN = 18f

        /** 室温项权重（判据③）。 */
        const val TEMP_WEIGHT = 0.6f

        /** 舒适归一下限（判据③）。 */
        const val COMFORT_MIN = 0f

        /** 舒适归一上限（判据③）。 */
        const val COMFORT_MAX = 1f

        /** 燥热闸门：室温严格大于 32 摄氏度才判燥热（判据④）。 */
        const val STUFFY_GATE = 32
    }

    /** 当前取暖室快照（不可变，外部只读）。 */
    var state: CalefactoryState = CalefactoryState(
        spec = CalefactorySpec(hearthCount = HEARTH_MIN, roomTempC = TEMP_MIN),
        comfort = 0f,
        stuffy = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingcalefactoryStage = ReadingcalefactoryStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingcalefactoryMark = ReadingcalefactoryMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingcalefactoryStats = ReadingcalefactoryStats.Empty
        private set

    /** 当前炉口数（已钳制）。 */
    private var hearth: Int = HEARTH_MIN

    /** 当前室温（已钳制）。 */
    private var temp: Int = TEMP_MIN

    /** 是否已设炉口（判据⑥ Empty 口径）。 */
    private var hearthKnown: Boolean = false

    /** 是否已设室温；未设前不触发燥热标记，避免空数据误报。 */
    private var tempKnown: Boolean = false

    /** 当前燥热标记（快照回读）。 */
    private var stuffy: Boolean = false

    /** 当前研读舒适度（快照回读）。 */
    private var comfort: Float = 0f

    /** 上一条原始炉口数；用于判据⑤幂等比对。 */
    private var rawHearth: Int? = null

    /** 上一条原始室温；用于判据⑤幂等比对。 */
    private var rawTemp: Int? = null

    /** 降级置位：发生过 clamped / stuffy 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingcalefactoryEvent): CalefactoryState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingcalefactoryEvent.SetHearths -> onSetHearths(event.n)
            is ReadingcalefactoryEvent.SetTemp -> onSetTemp(event.n)
            ReadingcalefactoryEvent.Reset -> onReset()
        }
    }

    private fun onSetHearths(n: Int): CalefactoryState {
        if (stage == ReadingcalefactoryStage.Failed) {
            return reject()
        }
        hearthKnown = true

        // 判据⑤：连续同口同温幂等，早退不改状态，避免重复累加燥热 / 钳制计数。
        val idempotent = rawHearth != null && rawHearth == n && rawTemp != null && rawTemp == temp
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingcalefactoryMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < HEARTH_MIN || n > HEARTH_MAX
        hearth = n.coerceIn(HEARTH_MIN, HEARTH_MAX)
        rawHearth = n
        rawTemp = temp

        recomputeComfort()
        // 燥热由室温闸门判定；炉口事件只回读快照标记，不重复累计燥热计数，避免同态双计。
        stuffy = tempKnown && temp > STUFFY_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadingcalefactoryMark.CLAMPED
        } else {
            lastMark = ReadingcalefactoryMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTemp(n: Int): CalefactoryState {
        if (stage == ReadingcalefactoryStage.Failed) {
            return reject()
        }
        // 判据⑥：未设炉口时室温上报被拒，快照保持 Empty。
        if (!hearthKnown) {
            return reject()
        }
        tempKnown = true

        // 判据⑤：连续同温同口幂等，早退不改状态。
        val idempotent = rawHearth != null && rawTemp != null && rawTemp == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingcalefactoryMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < TEMP_MIN || n > TEMP_MAX
        temp = n.coerceIn(TEMP_MIN, TEMP_MAX)
        rawTemp = n

        recomputeComfort()
        stuffy = temp > STUFFY_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingcalefactoryMark.CLAMPED
            }
            stuffy -> {
                degraded = true
                stats = stats.copy(stuffyCount = stats.stuffyCount + 1)
                lastMark = ReadingcalefactoryMark.STUFFY
            }
            else -> lastMark = ReadingcalefactoryMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：舒适 = min(1, (1-|22-温|/18)×0.6 + (6-口)/6×0.4)，再钳到 [0, 1]。 */
    private fun recomputeComfort() {
        val tempPart = (1f - abs(TEMP_BASE - temp.toFloat()) / TEMP_SPAN) * TEMP_WEIGHT
        val hearthPart = (HEARTH_BASE - hearth.toFloat()) / HEARTH_SPAN * HEARTH_WEIGHT
        val rawComfort = tempPart + hearthPart
        comfort = min(COMFORT_MAX, rawComfort.coerceIn(COMFORT_MIN, COMFORT_MAX))
    }

    private fun onReset(): CalefactoryState {
        hearth = HEARTH_MIN
        temp = TEMP_MIN
        hearthKnown = false
        tempKnown = false
        stuffy = false
        comfort = 0f
        rawHearth = null
        rawTemp = null
        degraded = false
        stage = ReadingcalefactoryStage.Empty
        reason = null
        lastMark = ReadingcalefactoryMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingcalefactoryStage.Failed) {
            return
        }
        stage = when {
            !hearthKnown -> ReadingcalefactoryStage.Empty
            degraded -> ReadingcalefactoryStage.Degraded
            else -> ReadingcalefactoryStage.Ready
        }
    }

    private fun reject(): CalefactoryState {
        lastMark = ReadingcalefactoryMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 预留收口：本包输入恒为 Int，无非法浮点可进；保留分支与 Failed 态以对齐三包四态契约。
        reason = reasonText
        stage = ReadingcalefactoryStage.Failed
        lastMark = ReadingcalefactoryMark.INVALID
    }

    private fun publish(): CalefactoryState {
        state = CalefactoryState(
            spec = CalefactorySpec(hearthCount = hearth, roomTempC = temp),
            comfort = comfort,
            stuffy = stuffy,
        )
        return state
    }
}
