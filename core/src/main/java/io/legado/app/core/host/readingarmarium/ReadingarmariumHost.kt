package io.legado.app.core.host.readingarmarium

import kotlin.math.min

/**
 * 阅读藏书橱状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，格层与卷册
 * 钳制、检索可达折算与受潮判定收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① shelfCount 钳到 [1, 8]，越界计 clamped。
 * - ② volumeCount 钳到 [10, 600]，越界计 clamped。
 * - ③ retrievability = min(1, 格层/8×0.4 + 卷册/600×0.6)，钳到 [0, 1]。
 * - ④ 格层数 >= 7 时 damp = true，计 damp。
 * - ⑤ 同格层同卷册重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / damp）/ Empty（未设格层）/ Failed。
 *
 * 边界说明：本契约两个入参均为 Int，不存在非有限浮点输入；Failed 分支保留给
 * 内部不变量破裂（如归一结果出现 NaN），公开事件集当前不会进入 Failed。
 */
class ReadingarmariumHost {

    private companion object {
        /** 格层数下限（判据①）。 */
        const val SHELF_MIN = 1

        /** 格层数上限（判据①）。 */
        const val SHELF_MAX = 8

        /** 卷册数下限（判据②）。 */
        const val VOLUME_MIN = 10

        /** 卷册数上限（判据②）。 */
        const val VOLUME_MAX = 600

        /** 格层折算分母：满可达对应 8 层（判据③）。 */
        const val SHELF_BASE = 8f

        /** 格层权重（判据③）。 */
        const val SHELF_WEIGHT = 0.4f

        /** 卷册折算分母：满可达对应 600 卷（判据③）。 */
        const val VOLUME_BASE = 600f

        /** 卷册权重（判据③）。 */
        const val VOLUME_WEIGHT = 0.6f

        /** 检索可达归一上限（判据③）。 */
        const val RETRIEVABILITY_MAX = 1f

        /** 受潮阈值：格层数大于等于该值判受潮（判据④）。 */
        const val DAMP_GATE = 7
    }

    /** 当前藏书橱快照（不可变，外部只读）。 */
    var state: ArmariumState = ArmariumState(
        spec = ArmariumSpec(shelfCount = SHELF_MIN, volumeCount = VOLUME_MIN),
        retrievability = 0f,
        damp = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingarmariumStage = ReadingarmariumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingarmariumMark = ReadingarmariumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingarmariumStats = ReadingarmariumStats.Empty
        private set

    /** 当前格层数（已钳制）。 */
    private var shelves: Int = SHELF_MIN

    /** 当前卷册数（已钳制）。 */
    private var volumes: Int = VOLUME_MIN

    /** 是否已设格层（判据⑥ Empty 口径）。 */
    private var shelvesKnown: Boolean = false

    /** 当前受潮标记（快照回读）。 */
    private var damp: Boolean = false

    /** 当前检索可达（快照回读）。 */
    private var retrievability: Float = 0f

    /** 上一条原始格层；用于判据⑤幂等比对。 */
    private var rawShelves: Int? = null

    /** 上一条原始卷册；用于判据⑤幂等比对。 */
    private var rawVolumes: Int? = null

    /** 降级置位：发生过 clamped / damp 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingarmariumEvent): ArmariumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingarmariumEvent.SetShelves -> onSetShelves(event.n)
            is ReadingarmariumEvent.SetVolumes -> onSetVolumes(event.n)
            ReadingarmariumEvent.Reset -> onReset()
        }
    }

    private fun onSetShelves(n: Int): ArmariumState {
        if (stage == ReadingarmariumStage.Failed) {
            return reject()
        }

        val clamped = n < SHELF_MIN || n > SHELF_MAX
        shelves = n.coerceIn(SHELF_MIN, SHELF_MAX)
        val idempotent = rawShelves != null && rawVolumes != null && rawShelves == n && rawVolumes == volumes
        rawShelves = n
        shelvesKnown = true

        recompute()
        damp = isDamp()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingarmariumMark.CLAMPED
            }
            damp -> {
                degraded = true
                stats = stats.copy(dampCount = stats.dampCount + 1)
                lastMark = ReadingarmariumMark.DAMP
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ReadingarmariumMark.IDEMPOTENT
            }
            else -> lastMark = ReadingarmariumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetVolumes(n: Int): ArmariumState {
        if (stage == ReadingarmariumStage.Failed) {
            return reject()
        }
        // 判据⑥：未设格层时卷册上报被拒，快照保持 Empty。
        if (!shelvesKnown) {
            return reject()
        }

        val clamped = n < VOLUME_MIN || n > VOLUME_MAX
        volumes = n.coerceIn(VOLUME_MIN, VOLUME_MAX)
        val idempotent = rawShelves != null && rawVolumes != null && rawVolumes == n && rawShelves == shelves
        rawVolumes = n

        recompute()
        damp = isDamp()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingarmariumMark.CLAMPED
            }
            damp -> {
                // 受潮归属格层维度：卷册事件只回读标记，不重复累计 dampCount。
                degraded = true
                lastMark = ReadingarmariumMark.DAMP
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ReadingarmariumMark.IDEMPOTENT
            }
            else -> lastMark = ReadingarmariumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): ArmariumState {
        shelves = SHELF_MIN
        volumes = VOLUME_MIN
        shelvesKnown = false
        damp = false
        retrievability = 0f
        rawShelves = null
        rawVolumes = null
        degraded = false
        stage = ReadingarmariumStage.Empty
        reason = null
        lastMark = ReadingarmariumMark.PLAIN
        return publish()
    }

    /** 判据③：可达 = min(1, 格层/8×0.4 + 卷册/600×0.6)，再钳到 [0, 1]。 */
    private fun recompute() {
        val shelfTerm = shelves.toFloat() / SHELF_BASE * SHELF_WEIGHT
        val volumeTerm = volumes.toFloat() / VOLUME_BASE * VOLUME_WEIGHT
        retrievability = min(RETRIEVABILITY_MAX, (shelfTerm + volumeTerm).coerceIn(0f, RETRIEVABILITY_MAX))
    }

    /** 判据④：格层数大于等于 7 判受潮。 */
    private fun isDamp(): Boolean {
        return shelves >= DAMP_GATE
    }

    private fun refreshStage() {
        if (stage == ReadingarmariumStage.Failed) {
            return
        }
        stage = when {
            !shelvesKnown -> ReadingarmariumStage.Empty
            degraded -> ReadingarmariumStage.Degraded
            else -> ReadingarmariumStage.Ready
        }
    }

    private fun reject(): ArmariumState {
        lastMark = ReadingarmariumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingarmariumStage.Failed
        lastMark = ReadingarmariumMark.INVALID
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): ArmariumState {
        state = ArmariumState(
            spec = ArmariumSpec(shelfCount = shelves, volumeCount = volumes),
            retrievability = retrievability,
            damp = damp,
        )
        return state
    }
}
