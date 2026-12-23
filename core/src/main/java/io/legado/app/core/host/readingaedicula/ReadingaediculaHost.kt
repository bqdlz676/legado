package io.legado.app.core.host.readingaedicula

/**
 * 神龛小室状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，龛宽 / 灯具钳制、每灯龛宽折算与溢光判定收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型，
 * 不做 IO / 日志 / 随机。
 *
 * 迁移要点（对应派单判据）：
 * - ① nicheWidthMm 钳到 [600, 3000]，越界计 clamped。
 * - ② lamps 钳到 [0, 6]，越界计 clamped。
 * - ③ perLamp = 龛宽 / max(灯具, 1)；focus = min(1, 每灯龛宽/700)，钳到 [0,1]。
 * - ④ perLamp < 300 时 spill = true，计 spill。
 * - ⑤ 同一 (龛宽, 灯具) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / spill）/ Empty（未设龛宽）/ Failed。
 */
class ReadingaediculaHost {

    private companion object {
        /** 龛宽下限 mm（判据①）。 */
        const val WIDTH_MIN = 600

        /** 龛宽上限 mm（判据①）。 */
        const val WIDTH_MAX = 3000

        /** 灯具数下限（判据②）。 */
        const val LAMPS_MIN = 0

        /** 灯具数上限（判据②）。 */
        const val LAMPS_MAX = 6

        /** 每灯专注度归一参照龛宽 mm（判据③）。 */
        const val FOCUS_PER_LAMP = 700f

        /** 专注度归一上限（判据③）。 */
        const val FOCUS_MAX = 1f

        /** 溢光闸门：每灯龛宽严格小于此值即溢光（判据④）。 */
        const val SPILL_BELOW = 300
    }

    /** 当前神龛小室快照（不可变，外部只读）。 */
    var state: AediculaState = AediculaState(
        spec = AediculaSpec(nicheWidthMm = 0, lamps = 0),
        focus = 0f,
        spill = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingaediculaStage = ReadingaediculaStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingaediculaMark = ReadingaediculaMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingaediculaStats = ReadingaediculaStats.Empty
        private set

    /** 龛宽是否已设置；未设置落 Empty（判据⑥）。 */
    private var widthSet: Boolean = false

    /** 当前归一后的龛宽（mm）。 */
    private var width: Int = 0

    /** 当前归一后的灯具数。 */
    private var lamps: Int = 0

    /** 灯具是否已设置；未设置前不触发每灯折算（边界守卫）。 */
    private var lampsSet: Boolean = false

    /** 当前每灯龛宽（整数除法，灯具至少按 1 计）。 */
    private var perLamp: Int = 0

    /** 当前独读专注度。 */
    private var focus: Float = 0f

    /** 当前是否溢光。 */
    private var spill: Boolean = false

    /** 降级置位：发生过 clamped / spill 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingaediculaEvent): AediculaState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingaediculaEvent.SetWidth -> onSetWidth(event.mm)
            is ReadingaediculaEvent.SetLamps -> onSetLamps(event.n)
            ReadingaediculaEvent.Reset -> onReset()
        }
    }

    private fun onSetWidth(mm: Int): AediculaState {
        if (stage == ReadingaediculaStage.Failed) {
            return reject()
        }
        val clamped = mm < WIDTH_MIN || mm > WIDTH_MAX
        val widthClamped = mm.coerceIn(WIDTH_MIN, WIDTH_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (widthSet && width == widthClamped && lamps == this.lamps) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingaediculaMark.IDEMPOTENT
            return publish()
        }
        width = widthClamped
        widthSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (spill) {
            degraded = true
            stats = stats.copy(spillCount = stats.spillCount + 1)
        }
        lastMark = when {
            spill -> ReadingaediculaMark.SPILL
            clamped -> ReadingaediculaMark.CLAMPED
            else -> ReadingaediculaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetLamps(n: Int): AediculaState {
        if (stage == ReadingaediculaStage.Failed) {
            return reject()
        }
        // 判据⑥：未设龛宽时灯具动作被拒，快照保持空态。
        if (!widthSet) {
            return reject()
        }
        val clamped = n < LAMPS_MIN || n > LAMPS_MAX
        val lampsClamped = n.coerceIn(LAMPS_MIN, LAMPS_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (lampsSet && lamps == lampsClamped && width == this.width) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingaediculaMark.IDEMPOTENT
            return publish()
        }
        lamps = lampsClamped
        lampsSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (spill) {
            degraded = true
            stats = stats.copy(spillCount = stats.spillCount + 1)
        }
        lastMark = when {
            spill -> ReadingaediculaMark.SPILL
            clamped -> ReadingaediculaMark.CLAMPED
            else -> ReadingaediculaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 每灯龛宽 = 龛宽 / max(灯具, 1)；专注度 = min(1, 每灯龛宽/700)；溢光 = 每灯龛宽 < 300（判据③④）。 */
    private fun recompute() {
        if (!widthSet || !lampsSet) {
            perLamp = 0
            focus = 0f
            spill = false
            return
        }
        perLamp = width / maxOf(lamps, 1)
        focus = minOf(1f, perLamp.toFloat() / FOCUS_PER_LAMP).coerceIn(0f, FOCUS_MAX)
        spill = perLamp < SPILL_BELOW
    }

    private fun onReset(): AediculaState {
        widthSet = false
        width = 0
        lamps = 0
        lampsSet = false
        perLamp = 0
        focus = 0f
        spill = false
        degraded = false
        stage = ReadingaediculaStage.Empty
        reason = null
        lastMark = ReadingaediculaMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingaediculaStage.Failed) {
            return
        }
        stage = when {
            !widthSet -> ReadingaediculaStage.Empty
            degraded -> ReadingaediculaStage.Degraded
            else -> ReadingaediculaStage.Ready
        }
    }

    private fun reject(): AediculaState {
        lastMark = ReadingaediculaMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): AediculaState {
        state = AediculaState(
            spec = AediculaSpec(nicheWidthMm = width, lamps = lamps),
            focus = focus,
            spill = spill,
        )
        return state
    }
}
