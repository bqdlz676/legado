package io.legado.app.core.host.readingcoenaculum

/**
 * 晚读厅状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，层数 / 灯位钳制与
 * 眩目判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① tiers 钳到 [1, 6]，计 clamped。
 * - ② lamps 钳到 [1, 48]，计 clamped。
 * - ③ comfort = min(1f, tiers / 6f × 0.45f + lamps / 48f × 0.55f)，钳到 [0, 1]。
 * - ④ lamps > tiers × 12 时 glaring=true，计 glaring。
 * - ⑤ 同层数 + 同灯位重复下发计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / glaring）/ Empty（未设层数）/ Failed。
 */
class ReadingcoenaculumHost {

    private companion object {
        /** 层数下限（判据①）。 */
        const val TIERS_MIN = 1

        /** 层数上限（判据①）。 */
        const val TIERS_MAX = 6

        /** 灯位下限（判据②）。 */
        const val LAMPS_MIN = 1

        /** 灯位上限（判据②）。 */
        const val LAMPS_MAX = 48

        /** 舒适度下限（判据③）。 */
        const val COMFORT_MIN = 0f

        /** 舒适度上限（判据③）。 */
        const val COMFORT_MAX = 1f

        /** 层数满分（判据③）。 */
        const val TIERS_FULL = 6f

        /** 灯位满分（判据③）。 */
        const val LAMPS_FULL = 48f

        /** 层数权重（判据③）。 */
        const val WEIGHT_TIERS = 0.45f

        /** 灯位权重（判据③）。 */
        const val WEIGHT_LAMPS = 0.55f

        /** 每层容纳灯位阈值：灯位严格超过此倍数判眩目（判据④）。 */
        const val GLARE_PER_TIER = 12
    }

    /** 当前晚读厅快照（不可变，外部只读）；未设层数时规格为零值。 */
    var state: CoenaculumState = CoenaculumState(
        spec = CoenaculumSpec(tiers = 0, lamps = 0),
        comfort = COMFORT_MIN,
        glaring = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingcoenaculumStage = ReadingcoenaculumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingcoenaculumMark = ReadingcoenaculumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingcoenaculumStats = ReadingcoenaculumStats.Empty
        private set

    /** 当前席位层数；null 表示未设层数（Empty）。 */
    private var tiers: Int? = null

    /** 当前灯位数量（判据②）。 */
    private var lamps: Int = 0

    /** 是否已设过层数；未设落 Empty（判据⑥）。 */
    private var tiersSet: Boolean = false

    /** 上一次发布的有效层数；用于幂等比对（判据⑤）。 */
    private var prevTiers: Int? = null

    /** 上一次发布的有效灯位；用于幂等比对（判据⑤）。 */
    private var prevLamps: Int = 0

    /** 降级置位：发生过 clamped / glaring 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingcoenaculumEvent): CoenaculumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingcoenaculumEvent.SetTiers -> onSetTiers(event.n)
            is ReadingcoenaculumEvent.SetLamps -> onSetLamps(event.k)
            is ReadingcoenaculumEvent.Reset -> onReset()
        }
    }

    private fun onSetTiers(raw: Int): CoenaculumState {
        if (stage == ReadingcoenaculumStage.Failed) {
            return reject()
        }
        val clamped = raw < TIERS_MIN || raw > TIERS_MAX
        val newTiers = raw.coerceIn(TIERS_MIN, TIERS_MAX)
        val idempotent = prevTiers != null && prevTiers == newTiers && prevLamps == lamps
        tiers = newTiers
        tiersSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
        }
        prevTiers = newTiers
        prevLamps = lamps
        lastMark = if (clamped) ReadingcoenaculumMark.CLAMPED else ReadingcoenaculumMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetLamps(raw: Int): CoenaculumState {
        if (stage == ReadingcoenaculumStage.Failed) {
            return reject()
        }
        val clamped = raw < LAMPS_MIN || raw > LAMPS_MAX
        val newLamps = raw.coerceIn(LAMPS_MIN, LAMPS_MAX)
        val glaring = newLamps > glareCeiling()
        val idempotent = prevTiers != null && prevTiers == tiers && prevLamps == newLamps
        lamps = newLamps
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (glaring) {
            degraded = true
            stats = stats.copy(glaringCount = stats.glaringCount + 1)
        }
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
        }
        prevTiers = tiers
        prevLamps = newLamps
        lastMark = when {
            glaring -> ReadingcoenaculumMark.GLARING
            clamped -> ReadingcoenaculumMark.CLAMPED
            else -> ReadingcoenaculumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): CoenaculumState {
        tiers = null
        lamps = 0
        tiersSet = false
        prevTiers = null
        prevLamps = 0
        degraded = false
        reason = null
        stage = ReadingcoenaculumStage.Empty
        lastMark = ReadingcoenaculumMark.PLAIN
        return publish()
    }

    /** 久读舒适度：层数宽、灯位足则舒适，钳到 [0, 1]（判据③）。 */
    private fun comfortOf(): Float {
        val tiersPart = (tiers ?: 1) / TIERS_FULL * WEIGHT_TIERS
        val lampsPart = lamps / LAMPS_FULL * WEIGHT_LAMPS
        return minOf(COMFORT_MAX, tiersPart + lampsPart).coerceIn(COMFORT_MIN, COMFORT_MAX)
    }

    /** 眩目：灯位严格超过层数 × 12（判据④）。 */
    private fun glaringOf(): Boolean = lamps > glareCeiling()

    /** 每层灯位上限；层数未设时按一层计。 */
    private fun glareCeiling(): Int = (tiers ?: 1) * GLARE_PER_TIER

    private fun refreshStage() {
        if (stage == ReadingcoenaculumStage.Failed) {
            return
        }
        stage = when {
            !tiersSet -> ReadingcoenaculumStage.Empty
            degraded -> ReadingcoenaculumStage.Degraded
            else -> ReadingcoenaculumStage.Ready
        }
    }

    private fun reject(): CoenaculumState {
        lastMark = ReadingcoenaculumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): CoenaculumState {
        val spec = CoenaculumSpec(tiers = tiers ?: 0, lamps = lamps)
        state = if (tiers == null) {
            CoenaculumState(spec = spec, comfort = COMFORT_MIN, glaring = false)
        } else {
            CoenaculumState(spec = spec, comfort = comfortOf(), glaring = glaringOf())
        }
        return state
    }
}
