package io.legado.app.core.host.readingexhedra

import kotlin.math.min

/**
 * 外廊坐席状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，座数 / 廊深钳制、
 * 静读适宜度折算与喧杂判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① seats 钳到 [1, 10]，越界计 clamped。
 * - ② depthMm 钳到 [900, 4000]，越界计 clamped。
 * - ③ perSeatMm = 廊深 / 座数（整数除法）；quiet = min(1, 人均廊深 / 600)，再钳到 [0, 1]。
 * - ④ perSeatMm < 200 时 noisy=true，计 noisy。
 * - ⑤ 同座数同廊深幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / noisy）/ Empty（未设座数）/ Failed。
 *
 * 备注：本包两个字段恒为 Int，不存在 NaN / 无穷大入口；`fail()` / `INVALID` / `Failed`
 * 为对齐三包四态契约的预留收口，当前公共事件不可达，后续若接入浮点事件须先补有限值校验。
 */
class ReadingexhedraHost {

    private companion object {

        /** 座数下限（判据①）。 */
        const val SEAT_MIN = 1

        /** 座数上限（判据①）。 */
        const val SEAT_MAX = 10

        /** 廊深下限（毫米，判据②）。 */
        const val DEPTH_MIN = 900

        /** 廊深上限（毫米，判据②）。 */
        const val DEPTH_MAX = 4000

        /** 人均廊深折算基准：600 毫米时适宜度取满（判据③）。 */
        const val PERSEAT_NOMINAL = 600f

        /** 喧杂闸门：人均廊深严格小于 200 毫米才计入喧杂（判据④）。 */
        const val NOISY_GATE = 200

        /** 适宜度下限（判据③）。 */
        const val QUIET_MIN = 0f

        /** 适宜度上限（判据③）。 */
        const val QUIET_MAX = 1f
    }

    /** 当前坐席快照（不可变，外部只读）。 */
    var state: ExhedraState = ExhedraState(
        spec = ExhedraSpec(seats = SEAT_MIN, depthMm = DEPTH_MIN),
        quiet = 0f,
        noisy = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingexhedraStage = ReadingexhedraStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingexhedraMark = ReadingexhedraMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingexhedraStats = ReadingexhedraStats.Empty
        private set

    /** 当前座数（已钳制）。 */
    private var seats: Int = SEAT_MIN

    /** 当前廊深（已钳制）。 */
    private var depth: Int = DEPTH_MIN

    /** 是否已设座数（判据⑥ Empty 口径）。 */
    private var seatsKnown: Boolean = false

    /** 廊深是否已上报；喧杂判定需两维齐套（判据④）。 */
    private var depthKnown: Boolean = false

    /** 当前喧杂标记（快照回读）。 */
    private var noisy: Boolean = false

    /** 当前静读适宜度（快照回读）。 */
    private var quiet: Float = 0f

    /** 上一条原始座数；用于判据⑤幂等比对。 */
    private var rawSeats: Int? = null

    /** 上一条原始廊深；用于判据⑤幂等比对。 */
    private var rawDepth: Int? = null

    /** 降级置位：发生过 clamped / noisy 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingexhedraEvent): ExhedraState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingexhedraEvent.SetSeats -> onSetSeats(event.n)
            is ReadingexhedraEvent.SetDepth -> onSetDepth(event.mm)
            ReadingexhedraEvent.Reset -> onReset()
        }
    }

    private fun onSetSeats(n: Int): ExhedraState {
        if (stage == ReadingexhedraStage.Failed) {
            return reject()
        }
        seatsKnown = true

        // 判据⑤：连续同座数同廊深幂等，早退不改状态，避免重复累计喧杂 / 钳制计数。
        val idempotent = rawSeats != null && rawSeats == n && rawDepth != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingexhedraMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < SEAT_MIN || n > SEAT_MAX
        seats = n.coerceIn(SEAT_MIN, SEAT_MAX)
        rawSeats = n

        recomputeQuiet()
        // 判据④：次维未上报时不据默认零值判喧杂；齐套后按 false→true 跃迁落账一次。
        val wasNoisy = noisy
        val noisyNow = depthKnown && perSeat() < NOISY_GATE
        noisy = noisyNow

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingexhedraMark.CLAMPED
            }
            noisyNow -> {
                degraded = true
                if (!wasNoisy) {
                    stats = stats.copy(noisyCount = stats.noisyCount + 1)
                }
                lastMark = ReadingexhedraMark.NOISY
            }
            else -> lastMark = ReadingexhedraMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetDepth(mm: Int): ExhedraState {
        if (stage == ReadingexhedraStage.Failed) {
            return reject()
        }
        // 判据⑥：未设座数时廊深上报被拒，快照保持 Empty。
        if (!seatsKnown) {
            return reject()
        }

        // 判据⑤：连续同廊深同座数幂等，早退不改状态。
        val idempotent = rawSeats != null && rawDepth != null && rawDepth == mm
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingexhedraMark.IDEMPOTENT
            return publish()
        }

        val clamped = mm < DEPTH_MIN || mm > DEPTH_MAX
        depth = mm.coerceIn(DEPTH_MIN, DEPTH_MAX)
        rawDepth = mm
        depthKnown = true

        recomputeQuiet()
        val wasNoisy = noisy
        val noisyNow = perSeat() < NOISY_GATE
        noisy = noisyNow

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingexhedraMark.CLAMPED
            }
            noisyNow -> {
                degraded = true
                if (!wasNoisy) {
                    stats = stats.copy(noisyCount = stats.noisyCount + 1)
                }
                lastMark = ReadingexhedraMark.NOISY
            }
            else -> lastMark = ReadingexhedraMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 当前人均廊深（整数除法，判据③）。 */
    private fun perSeat(): Int = depth / seats

    /** 判据③：quiet = min(1, 人均廊深 / 600)，再钳到 [0, 1]。 */
    private fun recomputeQuiet() {
        val rawQuiet = perSeat().toFloat() / PERSEAT_NOMINAL
        quiet = min(QUIET_MAX, rawQuiet.coerceIn(QUIET_MIN, QUIET_MAX))
    }

    private fun onReset(): ExhedraState {
        seats = SEAT_MIN
        depth = DEPTH_MIN
        seatsKnown = false
        depthKnown = false
        noisy = false
        quiet = 0f
        rawSeats = null
        rawDepth = null
        degraded = false
        stage = ReadingexhedraStage.Empty
        reason = null
        lastMark = ReadingexhedraMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingexhedraStage.Failed) {
            return
        }
        stage = when {
            !seatsKnown -> ReadingexhedraStage.Empty
            degraded -> ReadingexhedraStage.Degraded
            else -> ReadingexhedraStage.Ready
        }
    }

    private fun reject(): ExhedraState {
        lastMark = ReadingexhedraMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 预留收口：Int 字段恒有限，当前无公共路径触发；激活前须先补有限值校验。
        reason = reasonText
        stage = ReadingexhedraStage.Failed
        lastMark = ReadingexhedraMark.INVALID
    }

    private fun publish(): ExhedraState {
        state = ExhedraState(
            spec = ExhedraSpec(seats = seats, depthMm = depth),
            quiet = quiet,
            noisy = noisy,
        )
        return state
    }
}
