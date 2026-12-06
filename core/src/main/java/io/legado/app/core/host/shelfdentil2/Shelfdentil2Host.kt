package io.legado.app.core.host.shelfdentil2

/**
 * 檐齿状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，齿深 / 齿距钳制、
 * 节奏匀称度折算与节奏达成判定收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型、不做 IO / 日志 / 随机）。
 *
 * 迁移要点（对应派单判据）：
 * - ① toothDepth 钳到 [0, 1]，越界计 clamped。
 * - ② spacing 钳到 [1, 10]，越界计 clamped。
 * - ③ rhythm = min(1, 齿深×0.85 + 齿距×0.01)，钳到 [0, 1]。
 * - ④ Carve 后 teeth += 1；teeth > spacing 入 Rhythmical（判据④）。
 * - ⑤ 连续同参幂等，计 idempotent。
 * - ⑥ Blank / Marked / Rhythmical / Reset 四态穷尽。
 */
class Shelfdentil2Host(initial: DentilSpec) {

    private companion object {
        /** 齿深下限（判据①）。 */
        const val DEPTH_MIN = 0f

        /** 齿深上限（判据①）。 */
        const val DEPTH_MAX = 1f

        /** 齿距下限（判据②）。 */
        const val SPACING_MIN = 1

        /** 齿距上限（判据②）。 */
        const val SPACING_MAX = 10

        /** 齿深项权重（判据③）。 */
        const val DEPTH_WEIGHT = 0.85f

        /** 齿距项权重（判据③）。 */
        const val SPACING_WEIGHT = 0.01f

        /** 节奏匀称度上限（判据③）。 */
        const val RHYTHM_MAX = 1f
    }

    /** 构造初始规格，Reset 回此口径。 */
    private val seed: DentilSpec = clampSpec(initial)

    /** 当前齿深（已钳制）。 */
    private var depth: Float = seed.toothDepth

    /** 当前齿距（已钳制）。 */
    private var spacing: Int = seed.spacing

    /** 当前已落齿数（判据④回读）。 */
    private var teeth: Int = 0

    /** 当前节奏匀称度（快照回读）。 */
    private var rhythm: Float = computeRhythm(seed.toothDepth, seed.spacing)

    /** 上一条原始齿深；判据⑤幂等比对。 */
    private var rawDepth: Float? = null

    /** 上一条原始齿距；判据⑤幂等比对。 */
    private var rawSpacing: Int? = null

    /** 宿主显式状态：Blank / Marked / Rhythmical / Reset。 */
    var stage: DentilStage = DentilStage.Blank
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: DentilMark = DentilMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Shelfdentil2Stats = Shelfdentil2Stats.Empty
        private set

    /** 当前檐齿快照（不可变，外部只读）。 */
    val state: DentilState
        get() = snapshot()

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Shelfdentil2Event): DentilState {
        stats = stats.bump("eventTotal")
        return when (event) {
            is Shelfdentil2Event.SetDepth -> onSetDepth(event.d)
            is Shelfdentil2Event.SetSpacing -> onSetSpacing(event.s)
            Shelfdentil2Event.Carve -> onCarve()
            Shelfdentil2Event.Reset -> onReset()
        }
    }

    /** 当前快照显式出口：与 [dispatch] 回读同一不可变实例口径。 */
    fun snapshot(): DentilState = DentilState(
        spec = DentilSpec(toothDepth = depth, spacing = spacing),
        rhythm = rhythm,
        teeth = teeth,
    )

    private fun onSetDepth(d: Float): DentilState {
        if (!d.isFinite()) {
            return invalid()
        }
        // 判据⑤：连续同齿深幂等，早退不改状态，避免重复累计钳制计数。
        val idempotent = rawDepth != null && rawDepth == d
        if (idempotent) {
            stats = stats.bump("idempotentCount")
            lastMark = DentilMark.IDEMPOTENT
            return snapshot()
        }
        val clamped = d < DEPTH_MIN || d > DEPTH_MAX
        depth = d.coerceIn(DEPTH_MIN, DEPTH_MAX)
        rawDepth = d
        recomputeRhythm()
        if (clamped) {
            stats = stats.bump("clampedCount")
            lastMark = DentilMark.CLAMPED
        } else {
            lastMark = DentilMark.PLAIN
        }
        stats = stats.bump("successCount")
        refreshStageAfterParam()
        return snapshot()
    }

    private fun onSetSpacing(s: Int): DentilState {
        // 判据⑤：连续同齿距幂等，早退不改状态。
        val idempotent = rawSpacing != null && rawSpacing == s
        if (idempotent) {
            stats = stats.bump("idempotentCount")
            lastMark = DentilMark.IDEMPOTENT
            return snapshot()
        }
        val clamped = s < SPACING_MIN || s > SPACING_MAX
        spacing = s.coerceIn(SPACING_MIN, SPACING_MAX)
        rawSpacing = s
        recomputeRhythm()
        if (clamped) {
            stats = stats.bump("clampedCount")
            lastMark = DentilMark.CLAMPED
        } else {
            lastMark = DentilMark.PLAIN
        }
        stats = stats.bump("successCount")
        refreshStageAfterParam()
        return snapshot()
    }

    private fun onCarve(): DentilState {
        // 判据④：凿齿一次落一齿，teeth 超过齿距档即节奏匀称。
        teeth += 1
        if (teeth > spacing) {
            stage = DentilStage.Rhythmical
            lastMark = DentilMark.RHYTHMICAL
            stats = stats.bump("rhythmicalCount")
        } else {
            stage = DentilStage.Marked
            lastMark = DentilMark.PLAIN
        }
        stats = stats.bump("successCount")
        return snapshot()
    }

    private fun onReset(): DentilState {
        depth = seed.toothDepth
        spacing = seed.spacing
        teeth = 0
        rhythm = computeRhythm(depth, spacing)
        rawDepth = null
        rawSpacing = null
        stage = DentilStage.Reset
        lastMark = DentilMark.PLAIN
        return snapshot()
    }

    /** 判据③：rhythm = min(1, 齿深×0.85 + 齿距×0.01)。 */
    private fun recomputeRhythm() {
        rhythm = computeRhythm(depth, spacing)
    }

    /** 调参后回读状态：Rhythmical 为粘性态，未达节奏回落 Marked。 */
    private fun refreshStageAfterParam() {
        if (stage == DentilStage.Rhythmical) {
            return
        }
        stage = DentilStage.Marked
    }

    private fun invalid(): DentilState {
        // 非有限输入进 INVALID 收口，不计 rejectedCount；拒数只记空态 / 非法下被挡回的动作。
        lastMark = DentilMark.INVALID
        stats = stats.bump("invalidCount")
        return snapshot()
    }

    private fun clampSpec(spec: DentilSpec): DentilSpec = DentilSpec(
        toothDepth = spec.toothDepth.coerceIn(DEPTH_MIN, DEPTH_MAX),
        spacing = spec.spacing.coerceIn(SPACING_MIN, SPACING_MAX),
    )

    private fun computeRhythm(d: Float, s: Int): Float =
        minOf(RHYTHM_MAX, d * DEPTH_WEIGHT + s * SPACING_WEIGHT)
}
