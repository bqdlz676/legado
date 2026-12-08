package io.legado.app.core.host.readingcollegium

import kotlin.math.min

/**
 * 阅读学人共读厅状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，座圈钳制、
 * 讨论热度折算与喧闹判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① seatRingCount 钳到 [1, 12]，越界计 clamped。
 * - ② topicVolumeCount 钳到 [1, 60]，越界计 clamped。
 * - ③ liveliness = min(1, 座圈/12×0.5 + 册数/60×0.5)，钳到 [0, 1]。
 * - ④ liveliness > 0.9 时 noisy=true，计 noisy。
 * - ⑤ 同座圈同册数幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / noisy）/ Empty（未设座圈）/ Failed（保留终态）。
 *
 * 边界说明：本包两个输入均为 Int，不存在非有限通道；Failed 终态与 INVALID 标记按兄弟包
 * 对称保留，供后续接入异常输入时收口，当前事件集不会主动进入 Failed。
 */
class ReadingcollegiumHost {

    private companion object {
        /** 座圈下限（判据①）。 */
        const val SEAT_MIN = 1

        /** 座圈上限（判据①）。 */
        const val SEAT_MAX = 12

        /** 座圈折算基准：满热度对应座圈 12（判据③）。 */
        const val SEAT_BASE = 12f

        /** 册数下限（判据②）。 */
        const val VOLUME_MIN = 1

        /** 册数上限（判据②）。 */
        const val VOLUME_MAX = 60

        /** 册数折算基准：满热度对应册数 60（判据③）。 */
        const val VOLUME_BASE = 60f

        /** 座圈项权重（判据③）。 */
        const val SEAT_WEIGHT = 0.5f

        /** 册数项权重（判据③）。 */
        const val VOLUME_WEIGHT = 0.5f

        /** 热度归一上限（判据③）。 */
        const val LIVE_MAX = 1f

        /** 喧闹闸门：热度严格大于该值判喧闹（判据④）。 */
        const val NOISY_GATE = 0.9f
    }

    /** 当前共读厅快照（不可变，外部只读）。 */
    var state: CollegiumState = CollegiumState(
        spec = CollegiumSpec(seatRingCount = 0, topicVolumeCount = 0),
        liveliness = 0f,
        noisy = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingcollegiumStage = ReadingcollegiumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingcollegiumMark = ReadingcollegiumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingcollegiumStats = ReadingcollegiumStats.Empty
        private set

    /** 当前座圈数（已钳制）。 */
    private var seats: Int = 0

    /** 当前册数（已钳制）。 */
    private var volumes: Int = 0

    /** 是否已设座圈（判据⑥ Empty 口径）。 */
    private var seatsKnown: Boolean = false

    /** 是否已设册数；未设前不触发喧闹标记，避免空数据误报。 */
    private var volumesKnown: Boolean = false

    /** 当前喧闹标记（快照回读）。 */
    private var noisy: Boolean = false

    /** 当前讨论热度（快照回读）。 */
    private var liveliness: Float = 0f

    /** 上一条原始座圈；用于判据⑤幂等比对。 */
    private var rawSeats: Int? = null

    /** 上一条原始册数；用于判据⑤幂等比对。 */
    private var rawVolumes: Int? = null

    /** 降级置位：发生过 clamped / noisy 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingcollegiumEvent): CollegiumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingcollegiumEvent.SetSeats -> onSetSeats(event.n)
            is ReadingcollegiumEvent.SetVolumes -> onSetVolumes(event.v)
            ReadingcollegiumEvent.Reset -> onReset()
        }
    }

    private fun onSetSeats(n: Int): CollegiumState {
        if (stage == ReadingcollegiumStage.Failed) {
            return reject()
        }
        seatsKnown = true

        // 判据⑤：连续同座圈同册数幂等，早退不改状态，避免重复累加喧闹 / 钳制计数。
        val idempotent = rawSeats != null && rawSeats == n && rawVolumes != null && rawVolumes == volumes
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingcollegiumMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < SEAT_MIN || n > SEAT_MAX
        seats = n.coerceIn(SEAT_MIN, SEAT_MAX)
        rawSeats = n
        // 卷数尚未上报时不得用占位 0 充当原始卷数，否则首条卷数被误判幂等而漏计钳制。

        recomputeLiveliness()
        // 喧闹由热度闸门判定：座圈事件只回读快照标记，不重复累计喧闹计数，避免同态双计。
        noisy = volumesKnown && liveliness > NOISY_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadingcollegiumMark.CLAMPED
        } else {
            lastMark = ReadingcollegiumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetVolumes(v: Int): CollegiumState {
        if (stage == ReadingcollegiumStage.Failed) {
            return reject()
        }
        // 判据⑥：未设座圈时册数上报被拒，快照保持 Empty。
        if (!seatsKnown) {
            return reject()
        }
        volumesKnown = true

        // 判据⑤：连续同册数同座圈幂等，早退不改状态。
        val idempotent = rawSeats != null && rawVolumes != null && rawVolumes == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingcollegiumMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < VOLUME_MIN || v > VOLUME_MAX
        volumes = v.coerceIn(VOLUME_MIN, VOLUME_MAX)
        rawVolumes = v

        recomputeLiveliness()
        noisy = liveliness > NOISY_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingcollegiumMark.CLAMPED
            }
            noisy -> {
                degraded = true
                stats = stats.copy(noisyCount = stats.noisyCount + 1)
                lastMark = ReadingcollegiumMark.NOISY
            }
            else -> lastMark = ReadingcollegiumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：热度 = min(1, 座圈/12×0.5 + 册数/60×0.5)，再钳到 [0, 1]。 */
    private fun recomputeLiveliness() {
        val seatPart = seats.toFloat() / SEAT_BASE * SEAT_WEIGHT
        val volumePart = volumes.toFloat() / VOLUME_BASE * VOLUME_WEIGHT
        val rawLiveliness = seatPart + volumePart
        liveliness = min(LIVE_MAX, rawLiveliness.coerceIn(0f, LIVE_MAX))
    }

    private fun onReset(): CollegiumState {
        seats = 0
        volumes = 0
        seatsKnown = false
        volumesKnown = false
        noisy = false
        liveliness = 0f
        rawSeats = null
        rawVolumes = null
        degraded = false
        stage = ReadingcollegiumStage.Empty
        reason = null
        lastMark = ReadingcollegiumMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingcollegiumStage.Failed) {
            return
        }
        stage = when {
            !seatsKnown -> ReadingcollegiumStage.Empty
            degraded -> ReadingcollegiumStage.Degraded
            else -> ReadingcollegiumStage.Ready
        }
    }

    private fun reject(): CollegiumState {
        lastMark = ReadingcollegiumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 终态保留收口：当前 Int 事件集不触发，留待后续接入异常输入时置 Failed 并给原因。
        reason = reasonText
        stage = ReadingcollegiumStage.Failed
        lastMark = ReadingcollegiumMark.INVALID
    }

    private fun publish(): CollegiumState {
        state = CollegiumState(
            spec = CollegiumSpec(seatRingCount = seats, topicVolumeCount = volumes),
            liveliness = liveliness,
            noisy = noisy,
        )
        return state
    }
}
