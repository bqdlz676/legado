package io.legado.app.core.host.readingparlour

import io.legado.app.core.host.readingparlour.ParlourSpec
import io.legado.app.core.host.readingparlour.ParlourState
import io.legado.app.core.host.readingparlour.ReadingparlourEvent
import io.legado.app.core.host.readingparlour.ReadingparlourMark
import io.legado.app.core.host.readingparlour.ReadingparlourStage
import io.legado.app.core.host.readingparlour.ReadingparlourStats
import kotlin.math.min

/**
 * 会客室状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，座椅 / 茶叙钳制、
 * 谈兴折算与冷场判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① chairs 钳到 [2, 24]，越界计 clamped。
 * - ② teaHours 钳到 [0, 6]，越界计 clamped。
 * - ③ warmth = min(1, (24-椅)/22×0.4 + 茶/6×0.6)，钳到 [0, 1]。
 * - ④ teaHours < 1 时 chill=true，计 chill。
 * - ⑤ 同位同茶幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / chill）/ Empty（未设座椅）/ Failed。
 *
 * 预留收口：本包两字段恒为 Int，不存在 NaN / 无穷大入口，[fail] / INVALID / Failed
 * 当前公共事件不可达；后续若接入浮点事件，须先补有限值校验再激活该分支。
 */
class ReadingparlourHost {

    private companion object {
        /** 座椅数下限（判据①）。 */
        const val CHAIR_MIN = 2

        /** 座椅数上限（判据①）。 */
        const val CHAIR_MAX = 24

        /** 座椅跨度：上限减下限，供归一化（判据③）。 */
        const val CHAIR_SPAN = 22f

        /** 座椅项权重（判据③）。 */
        const val CHAIR_WEIGHT = 0.4f

        /** 茶叙时数下限（判据②）。 */
        const val TEA_MIN = 0

        /** 茶叙时数上限（判据②）。 */
        const val TEA_MAX = 6

        /** 茶叙折算基准：6 时时茶叙项为 1（判据③）。 */
        const val TEA_BASE = 6f

        /** 茶叙项权重（判据③）。 */
        const val TEA_WEIGHT = 0.6f

        /** 谈兴归一下限（判据③）。 */
        const val WARM_MIN = 0f

        /** 谈兴归一上限（判据③）。 */
        const val WARM_MAX = 1f

        /** 冷场闸门：茶叙小于 1 时判冷场（判据④）。 */
        const val CHILL_GATE = 1
    }

    /** 当前会客室快照（不可变，外部只读）。 */
    var state: ParlourState = ParlourState(
        spec = ParlourSpec(chairs = CHAIR_MIN, teaHours = TEA_MIN),
        warmth = 0f,
        chill = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingparlourStage = ReadingparlourStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingparlourMark = ReadingparlourMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingparlourStats = ReadingparlourStats.Empty
        private set

    /** 当前座椅数（已钳制）。 */
    private var chairs: Int = CHAIR_MIN

    /** 当前茶叙时数（已钳制）。 */
    private var tea: Int = TEA_MIN

    /** 是否已设座椅（判据⑥ Empty 口径）。 */
    private var chairsKnown: Boolean = false

    /** 是否已设茶叙；未设前不触发冷场标记，避免空数据误报。 */
    private var teaKnown: Boolean = false

    /** 当前冷场标记（快照回读）。 */
    private var chill: Boolean = false

    /** 当前谈兴度（快照回读）。 */
    private var warmth: Float = 0f

    /** 上一条原始座椅数；用于判据⑤幂等比对。 */
    private var rawChairs: Int? = null

    /** 上一条原始茶叙时数；用于判据⑤幂等比对。 */
    private var rawTea: Int? = null

    /** 降级置位：发生过 clamped / chill 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingparlourEvent): ParlourState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingparlourEvent.SetChairs -> onSetChairs(event.n)
            is ReadingparlourEvent.SetTea -> onSetTea(event.n)
            ReadingparlourEvent.Reset -> onReset()
        }
    }

    private fun onSetChairs(n: Int): ParlourState {
        if (stage == ReadingparlourStage.Failed) {
            return reject()
        }
        chairsKnown = true

        // 判据⑤：连续同位同茶幂等，早退不改状态，避免重复累计冷场 / 钳制计数。
        val idempotent = rawChairs != null && rawChairs == n && rawTea != null && rawTea == tea
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingparlourMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < CHAIR_MIN || n > CHAIR_MAX
        chairs = n.coerceIn(CHAIR_MIN, CHAIR_MAX)
        rawChairs = n
        // 茶叙尚未上报时不得用占位 0 充当原始茶叙，否则首条茶叙被误判幂等而漏计冷场。

        recomputeWarmth()
        // 冷场由茶叙闸门判定；座椅事件只回读快照标记，不重复累计冷场计数，避免同态双计。
        chill = teaKnown && tea < CHILL_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadingparlourMark.CLAMPED
        } else {
            lastMark = ReadingparlourMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTea(n: Int): ParlourState {
        if (stage == ReadingparlourStage.Failed) {
            return reject()
        }
        // 判据⑥：未设座椅时茶叙上报被拒，快照保持 Empty。
        if (!chairsKnown) {
            return reject()
        }
        teaKnown = true

        // 判据⑤：连续同茶同位幂等，早退不改状态。
        val idempotent = rawChairs != null && rawTea != null && rawTea == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingparlourMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < TEA_MIN || n > TEA_MAX
        tea = n.coerceIn(TEA_MIN, TEA_MAX)
        rawTea = n

        recomputeWarmth()
        chill = tea < CHILL_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingparlourMark.CLAMPED
            }
            chill -> {
                degraded = true
                stats = stats.copy(chillCount = stats.chillCount + 1)
                lastMark = ReadingparlourMark.CHILL
            }
            else -> lastMark = ReadingparlourMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：谈兴 = min(1, (24-椅)/22×0.4 + 茶/6×0.6)，再钳到 [0, 1]。 */
    private fun recomputeWarmth() {
        val chairPart = (CHAIR_MAX.toFloat() - chairs.toFloat()) / CHAIR_SPAN * CHAIR_WEIGHT
        val teaPart = tea.toFloat() / TEA_BASE * TEA_WEIGHT
        val rawWarmth = chairPart + teaPart
        warmth = min(WARM_MAX, rawWarmth.coerceIn(WARM_MIN, WARM_MAX))
    }

    private fun onReset(): ParlourState {
        chairs = CHAIR_MIN
        tea = TEA_MIN
        chairsKnown = false
        teaKnown = false
        chill = false
        warmth = 0f
        rawChairs = null
        rawTea = null
        degraded = false
        stage = ReadingparlourStage.Empty
        reason = null
        lastMark = ReadingparlourMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingparlourStage.Failed) {
            return
        }
        stage = when {
            !chairsKnown -> ReadingparlourStage.Empty
            degraded -> ReadingparlourStage.Degraded
            else -> ReadingparlourStage.Ready
        }
    }

    private fun reject(): ParlourState {
        lastMark = ReadingparlourMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 预留 INVALID 收口：当前 Int 字段无不可达输入；激活时不计 rejectedCount。
        reason = reasonText
        stage = ReadingparlourStage.Failed
        lastMark = ReadingparlourMark.INVALID
    }

    private fun publish(): ParlourState {
        state = ParlourState(
            spec = ParlourSpec(chairs = chairs, teaHours = tea),
            warmth = warmth,
            chill = chill,
        )
        return state
    }
}
