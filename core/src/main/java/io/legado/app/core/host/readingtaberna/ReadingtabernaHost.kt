package io.legado.app.core.host.readingtaberna

import kotlin.math.min

/**
 * 阅读酒馆状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，柜台位钳制、
 * 热闹折算与嘈杂判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① counterSeats 钳到 [1, 12]，越界计 clamped。
 * - ② amphoraCount 钳到 [0, 60]，越界计 clamped。
 * - ③ liveliness = min(1, 位/12×0.5 + 坛/60×0.5)，钳到 [0, 1]。
 * - ④ counterSeats > 8 时 noisy=true，计 noisy。
 * - ⑤ 同位同坛数幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / noisy）/ Empty（未设柜台位）/ Failed。
 *
 * 预留口径：两字段恒为 Int，不存在 NaN / 无穷大入口，`fail()` / `INVALID` / `Failed`
 * 是对齐三包四态契约的预留收口，当前公共事件不可达；后续若接入浮点事件须先补有限值校验。
 */
class ReadingtabernaHost {

    private companion object {
        /** 柜台位下限（判据①）。 */
        const val SEATS_MIN = 1

        /** 柜台位上限（判据①）。 */
        const val SEATS_MAX = 12

        /** 酒坛数下限（判据②）。 */
        const val AMPH_MIN = 0

        /** 酒坛数上限（判据②）。 */
        const val AMPH_MAX = 60

        /** 柜台位折算分母：满热闹对应柜台位 12（判据③）。 */
        const val SEATS_BASE = 12f

        /** 酒坛数折算分母：满热闹对应酒坛 60（判据③）。 */
        const val AMPH_BASE = 60f

        /** 柜台位权重（判据③）。 */
        const val SEATS_WEIGHT = 0.5f

        /** 酒坛数权重（判据③）。 */
        const val AMPH_WEIGHT = 0.5f

        /** 热闹归一上限（判据③）。 */
        const val LIVELY_MAX = 1f

        /** 嘈杂阈值：柜台位严格大于该值判嘈杂（判据④）。 */
        const val NOISY_GATE = 8
    }

    /** 当前酒馆快照（不可变，外部只读）。 */
    var state: TabernaState = TabernaState(
        spec = TabernaSpec(counterSeats = 0, amphoraCount = 0),
        liveliness = 0f,
        noisy = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingtabernaStage = ReadingtabernaStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingtabernaMark = ReadingtabernaMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingtabernaStats = ReadingtabernaStats.Empty
        private set

    /** 当前柜台位（已钳制）。 */
    private var seats: Int = 0

    /** 当前酒坛数（已钳制）。 */
    private var amphorae: Int = 0

    /** 是否已设柜台位（判据⑥ Empty 口径）。 */
    private var seatsKnown: Boolean = false

    /** 当前嘈杂标记（快照回读）。 */
    private var noisy: Boolean = false

    /** 当前热闹（快照回读）。 */
    private var liveliness: Float = 0f

    /** 上一条原始柜台位；用于判据⑤幂等比对。 */
    private var rawSeats: Int? = null

    /** 上一条原始酒坛数；用于判据⑤幂等比对。 */
    private var rawAmphorae: Int? = null

    /** 降级置位：发生过 clamped / noisy 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingtabernaEvent): TabernaState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingtabernaEvent.SetSeats -> onSetSeats(event.n)
            is ReadingtabernaEvent.SetAmphorae -> onSetAmphorae(event.n)
            ReadingtabernaEvent.Reset -> onReset()
        }
    }

    private fun onSetSeats(n: Int): TabernaState {
        if (stage == ReadingtabernaStage.Failed) {
            return reject()
        }
        seatsKnown = true

        // 判据⑤：连续同位同坛数幂等，早退不改状态，避免重复累加嘈杂 / 钳制计数。
        val idempotent = rawSeats != null && rawSeats == n && rawAmphorae != null && rawAmphorae == amphorae
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingtabernaMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < SEATS_MIN || n > SEATS_MAX
        seats = n.coerceIn(SEATS_MIN, SEATS_MAX)
        rawSeats = n
        rawAmphorae = amphorae

        recomputeLiveliness()
        noisy = seats > NOISY_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingtabernaMark.CLAMPED
            }
            noisy -> {
                degraded = true
                stats = stats.copy(noisyCount = stats.noisyCount + 1)
                lastMark = ReadingtabernaMark.NOISY
            }
            else -> lastMark = ReadingtabernaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetAmphorae(n: Int): TabernaState {
        if (stage == ReadingtabernaStage.Failed) {
            return reject()
        }
        // 判据⑥：未设柜台位时酒坛数上报被拒，快照保持 Empty。
        if (!seatsKnown) {
            return reject()
        }

        // 判据⑤：连续同坛数同位幂等，早退不改状态。
        val idempotent = rawSeats != null && rawAmphorae != null && rawAmphorae == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingtabernaMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < AMPH_MIN || n > AMPH_MAX
        amphorae = n.coerceIn(AMPH_MIN, AMPH_MAX)
        rawAmphorae = n
        rawSeats = seats

        recomputeLiveliness()
        noisy = seats > NOISY_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingtabernaMark.CLAMPED
            }
            noisy -> {
                degraded = true
                stats = stats.copy(noisyCount = stats.noisyCount + 1)
                lastMark = ReadingtabernaMark.NOISY
            }
            else -> lastMark = ReadingtabernaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): TabernaState {
        seats = 0
        amphorae = 0
        seatsKnown = false
        noisy = false
        liveliness = 0f
        rawSeats = null
        rawAmphorae = null
        degraded = false
        stage = ReadingtabernaStage.Empty
        reason = null
        lastMark = ReadingtabernaMark.PLAIN
        return publish()
    }

    /** 判据③：热闹 = min(1, 位/12×0.5 + 坛/60×0.5)，再钳到 [0, 1]。 */
    private fun recomputeLiveliness() {
        val seatsRatio = seats / SEATS_BASE
        val amphRatio = amphorae / AMPH_BASE
        val raw = seatsRatio * SEATS_WEIGHT + amphRatio * AMPH_WEIGHT
        liveliness = min(LIVELY_MAX, raw.coerceIn(0f, LIVELY_MAX))
    }

    private fun refreshStage() {
        if (stage == ReadingtabernaStage.Failed) {
            return
        }
        stage = when {
            !seatsKnown -> ReadingtabernaStage.Empty
            degraded -> ReadingtabernaStage.Degraded
            else -> ReadingtabernaStage.Ready
        }
    }

    private fun reject(): TabernaState {
        lastMark = ReadingtabernaMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    /** 预留收口：本包字段恒为 Int，当前无公共输入可达；保留以对齐三包四态契约。 */
    @Suppress("unused")
    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingtabernaStage.Failed
        lastMark = ReadingtabernaMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): TabernaState {
        state = TabernaState(
            spec = TabernaSpec(counterSeats = seats, amphoraCount = amphorae),
            liveliness = liveliness,
            noisy = noisy,
        )
        return state
    }
}
