package io.legado.app.core.host.readingscriptorium

import io.legado.app.core.host.readingscriptorium.ReadingscriptoriumEvent
import io.legado.app.core.host.readingscriptorium.ReadingscriptoriumMark
import io.legado.app.core.host.readingscriptorium.ReadingscriptoriumStage
import io.legado.app.core.host.readingscriptorium.ReadingscriptoriumStats
import io.legado.app.core.host.readingscriptorium.ScriptoriumSpec
import io.legado.app.core.host.readingscriptorium.ScriptoriumState
import kotlin.math.min

/**
 * 缮写室状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，抄手数 / 案台长钳制、
 * 产能折算与拥挤判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① scribeCount 钳到 [1, 24]，越界计 clamped。
 * - ② deskLengthMm 钳到 [600, 4000]，越界计 clamped。
 * - ③ throughput = min(1, 抄手/24×0.5 + 案台长/4000×0.5)，钳到 [0, 1]。
 * - ④ deskLengthMm / scribeCount < 800 时 crowded=true，计 crowded。
 * - ⑤ 同抄同案幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / crowded）/ Empty（未设抄手）/ Failed。
 */
class ReadingscriptoriumHost {

    private companion object {
        /** 抄手数下限（判据①）。 */
        const val SCRIBE_MIN = 1

        /** 抄手数上限（判据①）。 */
        const val SCRIBE_MAX = 24

        /** 抄手折算基准：24 人时抄手项为 1（判据③）。 */
        const val SCRIBE_BASE = 24

        /** 案台长下限（毫米，判据②）。 */
        const val DESK_MIN = 600f

        /** 案台长上限（毫米，判据②）。 */
        const val DESK_MAX = 4000f

        /** 案台折算基准：4000mm 时案台项为 1（判据③）。 */
        const val DESK_BASE = 4000f

        /** 抄手项权重（判据③）。 */
        const val SCRIBE_WEIGHT = 0.5f

        /** 案台项权重（判据③）。 */
        const val DESK_WEIGHT = 0.5f

        /** 产能下限（判据③）。 */
        const val THROUGH_MIN = 0f

        /** 产能上限（判据③）。 */
        const val THROUGH_MAX = 1f

        /** 拥挤闸门：人均案台长严格小于 800mm 才判拥挤（判据④）。 */
        const val CROWD_PER_SCRIBE = 800f
    }

    /** 当前缮写室快照（不可变，外部只读）。 */
    var state: ScriptoriumState = ScriptoriumState(
        spec = ScriptoriumSpec(scribeCount = SCRIBE_MIN, deskLengthMm = DESK_MIN),
        throughput = 0f,
        crowded = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingscriptoriumStage = ReadingscriptoriumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingscriptoriumMark = ReadingscriptoriumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingscriptoriumStats = ReadingscriptoriumStats.Empty
        private set

    /** 当前抄手数（已钳制）。 */
    private var scribe: Int = SCRIBE_MIN

    /** 当前案台长（已钳制）。 */
    private var desk: Float = DESK_MIN

    /** 是否已设抄手（判据⑥ Empty 口径）。 */
    private var scribeKnown: Boolean = false

    /** 是否已设案台；未设前不触发拥挤标记，避免空数据误报。 */
    private var deskKnown: Boolean = false

    /** 当前拥挤标记（快照回读）。 */
    private var crowded: Boolean = false

    /** 当前产能（快照回读）。 */
    private var throughput: Float = 0f

    /** 上一条原始抄手数；用于判据⑤幂等比对。 */
    private var rawScribe: Int? = null

    /** 上一条原始案台长；用于判据⑤幂等比对。 */
    private var rawDesk: Float? = null

    /** 降级置位：发生过 clamped / crowded 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingscriptoriumEvent): ScriptoriumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingscriptoriumEvent.SetScribes -> onSetScribes(event.n)
            is ReadingscriptoriumEvent.SetDesk -> onSetDesk(event.l)
            ReadingscriptoriumEvent.Reset -> onReset()
        }
    }

    private fun onSetScribes(n: Int): ScriptoriumState {
        if (stage == ReadingscriptoriumStage.Failed) {
            return reject()
        }
        scribeKnown = true

        // 判据⑤：连续同抄同案幂等，早退不改状态，避免重复累加拥挤 / 钳制计数。
        val idempotent = rawScribe != null && rawScribe == n && rawDesk != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingscriptoriumMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < SCRIBE_MIN || n > SCRIBE_MAX
        scribe = n.coerceIn(SCRIBE_MIN, SCRIBE_MAX)
        rawScribe = n

        recomputeThroughput()
        // 拥挤由案台人均长共同判定：抄手事件只回读快照标记，不重复累计拥挤计数，避免同态双计。
        crowded = deskKnown && desk / scribe.toFloat() < CROWD_PER_SCRIBE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadingscriptoriumMark.CLAMPED
        } else {
            lastMark = ReadingscriptoriumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetDesk(l: Float): ScriptoriumState {
        if (stage == ReadingscriptoriumStage.Failed) {
            return reject()
        }
        if (l.isNaN() || l.isInfinite()) {
            fail("案台长非有限值：$l")
            return state
        }
        // 判据⑥：未设抄手时案台上报被拒，快照保持 Empty。
        if (!scribeKnown) {
            return reject()
        }
        deskKnown = true

        // 判据⑤：连续同案同抄幂等，早退不改状态。
        val idempotent = rawScribe != null && rawDesk != null && rawDesk == l
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingscriptoriumMark.IDEMPOTENT
            return publish()
        }

        val clamped = l < DESK_MIN || l > DESK_MAX
        desk = l.coerceIn(DESK_MIN, DESK_MAX)
        rawDesk = l

        recomputeThroughput()
        crowded = desk / scribe.toFloat() < CROWD_PER_SCRIBE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingscriptoriumMark.CLAMPED
            }
            crowded -> {
                degraded = true
                stats = stats.copy(crowdedCount = stats.crowdedCount + 1)
                lastMark = ReadingscriptoriumMark.CROWDED
            }
            else -> lastMark = ReadingscriptoriumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：产能 = min(1, 抄手/24×0.5 + 案台长/4000×0.5)，再钳到 [0, 1]。 */
    private fun recomputeThroughput() {
        val scribePart = scribe.toFloat() / SCRIBE_BASE * SCRIBE_WEIGHT
        val deskPart = desk / DESK_BASE * DESK_WEIGHT
        val rawThrough = scribePart + deskPart
        throughput = min(THROUGH_MAX, rawThrough.coerceIn(THROUGH_MIN, THROUGH_MAX))
    }

    private fun onReset(): ScriptoriumState {
        scribe = SCRIBE_MIN
        desk = DESK_MIN
        scribeKnown = false
        deskKnown = false
        crowded = false
        throughput = 0f
        rawScribe = null
        rawDesk = null
        degraded = false
        stage = ReadingscriptoriumStage.Empty
        reason = null
        lastMark = ReadingscriptoriumMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingscriptoriumStage.Failed) {
            return
        }
        stage = when {
            !scribeKnown -> ReadingscriptoriumStage.Empty
            degraded -> ReadingscriptoriumStage.Degraded
            else -> ReadingscriptoriumStage.Ready
        }
    }

    private fun reject(): ScriptoriumState {
        lastMark = ReadingscriptoriumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ReadingscriptoriumStage.Failed
        lastMark = ReadingscriptoriumMark.INVALID
    }

    private fun publish(): ScriptoriumState {
        state = ScriptoriumState(
            spec = ScriptoriumSpec(scribeCount = scribe, deskLengthMm = desk),
            throughput = throughput,
            crowded = crowded,
        )
        return state
    }
}
