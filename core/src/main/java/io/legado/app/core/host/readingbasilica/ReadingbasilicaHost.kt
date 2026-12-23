package io.legado.app.core.host.readingbasilica

import kotlin.math.min

/**
 * 大厅状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，开间 / 侧廊钳制、
 * 开阔度折算与局促判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖
 * 系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① naves 钳到 [1, 9]，越界计 clamped。
 * - ② aisles 钳到 [0, 8]，越界计 clamped。
 * - ③ spaciousness = min(1, 开间/9×0.5 + 侧廊/8×0.5)，钳到 [0, 1]。
 * - ④ aisles < 2 时 cramped=true，计 cramped。
 * - ⑤ 同开间同侧廊幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / cramped）/ Empty（未设开间）/ Failed。
 */
class ReadingbasilicaHost {

    private companion object {
        /** 开间数下限（判据①）。 */
        const val NAVES_MIN = 1

        /** 开间数上限（判据①）。 */
        const val NAVES_MAX = 9

        /** 开间折算基准：9 开间时开间项为 1（判据③）。 */
        const val NAVES_BASE = 9f

        /** 侧廊数下限（判据②）。 */
        const val AISLES_MIN = 0

        /** 侧廊数上限（判据②）。 */
        const val AISLES_MAX = 8

        /** 侧廊折算基准：8 侧廊时侧廊项为 1（判据③）。 */
        const val AISLES_BASE = 8f

        /** 开间项权重（判据③）。 */
        const val NAVES_WEIGHT = 0.5f

        /** 侧廊项权重（判据③）。 */
        const val AISLES_WEIGHT = 0.5f

        /** 开阔度下限（判据③）。 */
        const val SPACE_MIN = 0f

        /** 开阔度上限（判据③）。 */
        const val SPACE_MAX = 1f

        /** 局促闸门：侧廊严格少于 2 才计入（判据④）。 */
        const val CRAMP_GATE = 2
    }

    /** 当前大厅快照（不可变，外部只读）。 */
    var state: BasilicaState = BasilicaState(
        spec = BasilicaSpec(naves = NAVES_MIN, aisles = AISLES_MIN),
        spaciousness = 0f,
        cramped = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingbasilicaStage = ReadingbasilicaStage.Empty
        private set

    /** Failed 携带的原因；本包字段均为 Int，常规态恒为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingbasilicaMark = ReadingbasilicaMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingbasilicaStats = ReadingbasilicaStats.Empty
        private set

    /** 当前开间数（已钳制）。 */
    private var naves: Int = NAVES_MIN

    /** 当前侧廊数（已钳制）。 */
    private var aisles: Int = AISLES_MIN

    /** 是否已设开间数（判据⑥ Empty 口径）。 */
    private var navesKnown: Boolean = false

    /** 是否已设侧廊；未设前不触发局促标记，避免空数据误报。 */
    private var aislesKnown: Boolean = false

    /** 当前局促标记（快照回读）。 */
    private var cramped: Boolean = false

    /** 当前开阔度（快照回读）。 */
    private var spaciousness: Float = 0f

    /** 上一条原始开间；用于判据⑤幂等比对。 */
    private var rawNaves: Int? = null

    /** 上一条原始侧廊；用于判据⑤幂等比对。 */
    private var rawAisles: Int? = null

    /** 降级置位：发生过 clamped / cramped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingbasilicaEvent): BasilicaState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingbasilicaEvent.SetNaves -> onSetNaves(event.n)
            is ReadingbasilicaEvent.SetAisles -> onSetAisles(event.k)
            ReadingbasilicaEvent.Reset -> onReset()
        }
    }

    private fun onSetNaves(n: Int): BasilicaState {
        if (stage == ReadingbasilicaStage.Failed) {
            return reject()
        }
        navesKnown = true

        // 判据⑤：连续同开间同侧廊幂等，早退不改状态，避免重复累加局促 / 钳制计数。
        val idempotent = rawNaves != null && rawNaves == n && rawAisles != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingbasilicaMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < NAVES_MIN || n > NAVES_MAX
        naves = n.coerceIn(NAVES_MIN, NAVES_MAX)
        rawNaves = n

        recomputeSpace()
        // 局促由侧廊闸门判定：开间事件只回读快照标记，不重复累计局促计数，避免同态双计。
        cramped = aislesKnown && aisles < CRAMP_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadingbasilicaMark.CLAMPED
        } else {
            lastMark = ReadingbasilicaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetAisles(k: Int): BasilicaState {
        if (stage == ReadingbasilicaStage.Failed) {
            return reject()
        }
        // 判据⑥：未设开间数时侧廊上报被拒，快照保持 Empty。
        if (!navesKnown) {
            return reject()
        }
        aislesKnown = true

        // 判据⑤：连续同侧廊同开间幂等，早退不改状态。
        val idempotent = rawNaves != null && rawAisles != null && rawAisles == k
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingbasilicaMark.IDEMPOTENT
            return publish()
        }

        val clamped = k < AISLES_MIN || k > AISLES_MAX
        aisles = k.coerceIn(AISLES_MIN, AISLES_MAX)
        rawAisles = k

        // 判据④：只在 false→true 跃迁时落一次局促账，重复落定事件不重复累计。
        val wasCramped = cramped
        recomputeSpace()
        val crampedNow = aisles < CRAMP_GATE
        cramped = crampedNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingbasilicaMark.CLAMPED
            }
            crampedNow -> {
                degraded = true
                if (!wasCramped) {
                    stats = stats.copy(crampedCount = stats.crampedCount + 1)
                }
                lastMark = ReadingbasilicaMark.CRAMPED
            }
            else -> lastMark = ReadingbasilicaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：开阔度 = min(1, 开间/9×0.5 + 侧廊/8×0.5)，再钳到 [0, 1]。 */
    private fun recomputeSpace() {
        val navesPart = naves.toFloat() / NAVES_BASE * NAVES_WEIGHT
        val aislesPart = aisles.toFloat() / AISLES_BASE * AISLES_WEIGHT
        val rawSpace = navesPart + aislesPart
        spaciousness = min(SPACE_MAX, rawSpace.coerceIn(SPACE_MIN, SPACE_MAX))
    }

    private fun onReset(): BasilicaState {
        naves = NAVES_MIN
        aisles = AISLES_MIN
        navesKnown = false
        aislesKnown = false
        cramped = false
        spaciousness = 0f
        rawNaves = null
        rawAisles = null
        degraded = false
        stage = ReadingbasilicaStage.Empty
        reason = null
        lastMark = ReadingbasilicaMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingbasilicaStage.Failed) {
            return
        }
        stage = when {
            !navesKnown -> ReadingbasilicaStage.Empty
            degraded -> ReadingbasilicaStage.Degraded
            else -> ReadingbasilicaStage.Ready
        }
    }

    private fun reject(): BasilicaState {
        lastMark = ReadingbasilicaMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): BasilicaState {
        state = BasilicaState(
            spec = BasilicaSpec(naves = naves, aisles = aisles),
            spaciousness = spaciousness,
            cramped = cramped,
        )
        return state
    }
}
