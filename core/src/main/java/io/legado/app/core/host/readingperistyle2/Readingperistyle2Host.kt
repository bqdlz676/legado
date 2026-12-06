package io.legado.app.core.host.readingperistyle2

/**
 * 周柱廊状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，柱数 / 遮荫钳制、
 * 在廊人数封顶落地与满廊判定收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型、不做 IO / 日志 / 随机）。
 *
 * 迁移要点（对应派单判据）：
 * - ① columnCount 钳到 [2, 64]，构造入口一次钳定（事件集内无改柱数动作）。
 * - ② shadeLevel 钳到 [0, 1]，越界计 clamped。
 * - ③ walkers 封顶 columnCount、落地 0；Enter +1、Leave -1。
 * - ④ walkers >= columnCount 入 Crowded（判据④）。
 * - ⑤ 连续同参幂等，计 idempotent。
 * - ⑥ Open / Walking / Crowded / Closed 四态穷尽。
 */
class Readingperistyle2Host(initial: PeristyleSpec) {

    private companion object {
        /** 柱数下限（判据①）。 */
        const val COLUMN_MIN = 2

        /** 柱数上限（判据①）。 */
        const val COLUMN_MAX = 64

        /** 遮荫档下限（判据②）。 */
        const val SHADE_MIN = 0f

        /** 遮荫档上限（判据②）。 */
        const val SHADE_MAX = 1f
    }

    /** 构造初始规格，Reset 回此口径。 */
    private val seed: PeristyleSpec = clampSpec(initial)

    /** 当前廊柱数（已钳制）。 */
    private val columns: Int = seed.columnCount

    /** 当前遮荫档（已钳制）。 */
    private var shade: Float = seed.shadeLevel

    /** 当前在廊人数（判据③④回读）。 */
    private var walkers: Int = 0

    /** 上一条原始遮荫档；判据⑤幂等比对。 */
    private var rawShade: Float? = null

    /** 宿主显式状态：Open / Walking / Crowded / Closed。 */
    var stage: PeristyleStage = PeristyleStage.Open
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: PeristyleMark = PeristyleMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Readingperistyle2Stats = Readingperistyle2Stats.Empty
        private set

    /** 当前周柱廊快照（不可变，外部只读）。 */
    val state: PeristyleState
        get() = snapshot()

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Readingperistyle2Event): PeristyleState {
        stats = stats.bump("eventTotal")
        return when (event) {
            Readingperistyle2Event.Enter -> onEnter()
            Readingperistyle2Event.Leave -> onLeave()
            is Readingperistyle2Event.SetShade -> onSetShade(event.s)
            Readingperistyle2Event.Reset -> onReset()
        }
    }

    /** 当前快照显式出口：与 [dispatch] 回读同一不可变实例口径。 */
    fun snapshot(): PeristyleState = PeristyleState(
        spec = PeristyleSpec(columnCount = columns, shadeLevel = shade),
        walkers = walkers,
        shade = shade,
    )

    private fun onEnter(): PeristyleState {
        // 判据③：满廊再入廊挡回，不计成功；未达满廊 +1，封顶柱数。
        if (walkers >= columns) {
            stats = stats.bump("idempotentCount")
            lastMark = PeristyleMark.IDEMPOTENT
            return snapshot()
        }
        walkers = minOf(columns, walkers + 1)
        if (walkers >= columns) {
            stage = PeristyleStage.Crowded
            lastMark = PeristyleMark.CROWDED
            stats = stats.bump("crowdedCount")
        } else {
            stage = PeristyleStage.Walking
            lastMark = PeristyleMark.PLAIN
        }
        stats = stats.bump("successCount")
        return snapshot()
    }

    private fun onLeave(): PeristyleState {
        // 判据③：空廊再出廊挡回，不计成功；有人则 -1，落地 0。
        if (walkers == 0) {
            stats = stats.bump("idempotentCount")
            lastMark = PeristyleMark.IDEMPOTENT
            return snapshot()
        }
        walkers = maxOf(0, walkers - 1)
        stage = if (walkers == 0) PeristyleStage.Open else PeristyleStage.Walking
        lastMark = PeristyleMark.PLAIN
        stats = stats.bump("successCount")
        return snapshot()
    }

    private fun onSetShade(s: Float): PeristyleState {
        if (!s.isFinite()) {
            return invalid()
        }
        // 判据⑤：连续同遮荫档幂等，早退不改状态。
        val idempotent = rawShade != null && rawShade == s
        if (idempotent) {
            stats = stats.bump("idempotentCount")
            lastMark = PeristyleMark.IDEMPOTENT
            return snapshot()
        }
        val clamped = s < SHADE_MIN || s > SHADE_MAX
        shade = s.coerceIn(SHADE_MIN, SHADE_MAX)
        rawShade = s
        if (clamped) {
            stats = stats.bump("clampedCount")
            lastMark = PeristyleMark.CLAMPED
        } else {
            lastMark = PeristyleMark.PLAIN
        }
        stats = stats.bump("successCount")
        return snapshot()
    }

    private fun onReset(): PeristyleState {
        walkers = 0
        shade = seed.shadeLevel
        rawShade = null
        stage = PeristyleStage.Closed
        lastMark = PeristyleMark.PLAIN
        return snapshot()
    }

    private fun invalid(): PeristyleState {
        // 非有限输入进 INVALID 收口，不改快照、不计 rejectedCount；拒数只记空态 / 非法下被挡回的动作。
        lastMark = PeristyleMark.INVALID
        stats = stats.bump("invalidCount")
        return snapshot()
    }

    private fun clampSpec(spec: PeristyleSpec): PeristyleSpec = PeristyleSpec(
        columnCount = spec.columnCount.coerceIn(COLUMN_MIN, COLUMN_MAX),
        shadeLevel = spec.shadeLevel.coerceIn(SHADE_MIN, SHADE_MAX),
    )
}
