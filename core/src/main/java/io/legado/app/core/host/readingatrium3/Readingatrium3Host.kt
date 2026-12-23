package io.legado.app.core.host.readingatrium3

/**
 * 中庭状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，院宽 / 廊柱钳制、通透度折算与穿堂风判定收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型，
 * 不做 IO / 日志 / 随机。
 *
 * 迁移要点（对应派单判据）：
 * - ① courtMm 钳到 [1200, 8000]，越界计 clamped。
 * - ② porticoes 钳到 [0, 8]，越界计 clamped。
 * - ③ airiness = min(1, 院宽/8000×0.55 + 廊柱/8×0.45)，钳到 [0,1]。
 * - ④ courtMm > 6000 时 draughty = true，计 draughty；只在 false→true 跃迁时落一次账，
 *   重复落定事件不重复累计。
 * - ⑤ 同一 (院宽, 廊柱数) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / draughty）/ Empty（未设院宽）/ Failed。
 */
class Readingatrium3Host {

    private companion object {
        /** 院宽下限 mm（判据①）。 */
        const val COURT_MIN = 1200

        /** 院宽上限 mm（判据①）。 */
        const val COURT_MAX = 8000

        /** 廊柱数下限（判据②）。 */
        const val PORTICO_MIN = 0

        /** 廊柱数上限（判据②）。 */
        const val PORTICO_MAX = 8

        /** 院宽折算分母 mm（判据③）。 */
        const val COURT_DIVISOR = 8000f

        /** 廊柱数折算分母（判据③）。 */
        const val PORTICO_DIVISOR = 8f

        /** 院宽折合通透度权重（判据③）。 */
        const val WEIGHT_COURT = 0.55f

        /** 廊柱折合通透度权重（判据③）。 */
        const val WEIGHT_PORTICO = 0.45f

        /** 通透度归一上限（判据③）。 */
        const val AIRINESS_MAX = 1f

        /** 穿堂风闸门：院宽严格大于此值即穿堂风（判据④）。 */
        const val DRAUGHT_ABOVE = 6000
    }

    /** 当前中庭快照（不可变，外部只读）。 */
    var state: Atrium3State = Atrium3State(
        spec = Atrium3Spec(courtMm = 0, porticoes = 0),
        airiness = 0f,
        draughty = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Readingatrium3Stage = Readingatrium3Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Readingatrium3Mark = Readingatrium3Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Readingatrium3Stats = Readingatrium3Stats.Empty
        private set

    /** 院宽是否已设置；未设置落 Empty（判据⑥）。 */
    private var courtSet: Boolean = false

    /** 当前归一后的院宽（mm）。 */
    private var court: Int = 0

    /** 当前归一后的廊柱数。 */
    private var porticoes: Int = 0

    /** 廊柱是否已设置；未设置前不触发通透度折算（边界守卫）。 */
    private var porticoesSet: Boolean = false

    /** 当前空气通透度。 */
    private var airiness: Float = 0f

    /** 当前是否穿堂风。 */
    private var draughty: Boolean = false

    /** 降级置位：发生过 clamped / draughty 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Readingatrium3Event): Atrium3State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Readingatrium3Event.SetCourt -> onSetCourt(event.mm)
            is Readingatrium3Event.SetPorticoes -> onSetPorticoes(event.n)
            Readingatrium3Event.Reset -> onReset()
        }
    }

    private fun onSetCourt(mm: Int): Atrium3State {
        if (stage == Readingatrium3Stage.Failed) {
            return reject()
        }
        val clamped = mm < COURT_MIN || mm > COURT_MAX
        val courtClamped = mm.coerceIn(COURT_MIN, COURT_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (courtSet && court == courtClamped && porticoes == this.porticoes) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readingatrium3Mark.IDEMPOTENT
            return publish()
        }
        court = courtClamped
        courtSet = true
        val wasDraughty = draughty
        recompute()
        val draughtyNow = court > DRAUGHT_ABOVE
        draughty = draughtyNow
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (draughtyNow) {
            degraded = true
            if (!wasDraughty) {
                stats = stats.copy(draughtyCount = stats.draughtyCount + 1)
            }
        }
        lastMark = when {
            draughtyNow -> Readingatrium3Mark.DRAUGHTY
            clamped -> Readingatrium3Mark.CLAMPED
            else -> Readingatrium3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetPorticoes(n: Int): Atrium3State {
        if (stage == Readingatrium3Stage.Failed) {
            return reject()
        }
        // 判据⑥：未设院宽时廊柱动作被拒，快照保持空态。
        if (!courtSet) {
            return reject()
        }
        val clamped = n < PORTICO_MIN || n > PORTICO_MAX
        val porticoesClamped = n.coerceIn(PORTICO_MIN, PORTICO_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (porticoesSet && porticoes == porticoesClamped && court == this.court) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readingatrium3Mark.IDEMPOTENT
            return publish()
        }
        porticoes = porticoesClamped
        porticoesSet = true
        val wasDraughty = draughty
        recompute()
        val draughtyNow = court > DRAUGHT_ABOVE
        draughty = draughtyNow
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (draughtyNow) {
            degraded = true
            if (!wasDraughty) {
                stats = stats.copy(draughtyCount = stats.draughtyCount + 1)
            }
        }
        lastMark = when {
            draughtyNow -> Readingatrium3Mark.DRAUGHTY
            clamped -> Readingatrium3Mark.CLAMPED
            else -> Readingatrium3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 通透度 = min(1, 院宽/8000×0.55 + 廊柱/8×0.45)（判据③）；穿堂风判定在分发侧落账。 */
    private fun recompute() {
        if (!courtSet) {
            airiness = 0f
            return
        }
        if (!porticoesSet) {
            airiness = 0f
            return
        }
        val courtPart = court.toFloat() / COURT_DIVISOR * WEIGHT_COURT
        val porticoPart = porticoes.toFloat() / PORTICO_DIVISOR * WEIGHT_PORTICO
        val raw = courtPart + porticoPart
        airiness = minOf(1f, raw).coerceIn(0f, AIRINESS_MAX)
    }

    private fun onReset(): Atrium3State {
        courtSet = false
        court = 0
        porticoes = 0
        porticoesSet = false
        airiness = 0f
        draughty = false
        degraded = false
        stage = Readingatrium3Stage.Empty
        reason = null
        lastMark = Readingatrium3Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Readingatrium3Stage.Failed) {
            return
        }
        stage = when {
            !courtSet -> Readingatrium3Stage.Empty
            degraded -> Readingatrium3Stage.Degraded
            else -> Readingatrium3Stage.Ready
        }
    }

    private fun reject(): Atrium3State {
        lastMark = Readingatrium3Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): Atrium3State {
        state = Atrium3State(
            spec = Atrium3Spec(courtMm = court, porticoes = porticoes),
            airiness = airiness,
            draughty = draughty,
        )
        return state
    }
}
