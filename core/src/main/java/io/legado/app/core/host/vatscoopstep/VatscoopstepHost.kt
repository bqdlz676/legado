package io.legado.app.core.host.vatscoopstep

/**
 * 捣浆分阶状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：叩解度 0–100 合法，负值落 INVALID，超 100 落 OUT_OF_RANGE；
 * 五阶边界 10 / 25 / 40 / 55，边界值写死归高阶——叩解度是随捣打累积的上升量，
 * 达到档位下限即说明捣打程度已入该档，归高阶可避免临界料被低估一档；
 * 烂浆阶（≥55）按过捣落 Degraded，其余在制阶落 Ready。
 * nowMs 仅入参透传，不取系统时钟。
 */
class VatscoopstepHost {

    /** 当前分阶结论（不可变，外部只读）。 */
    var state: StepResolution = emptyResolution(0)
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: StepStage = StepStage.Empty
        private set

    /** 失败原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: StepMark = StepMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: VatscoopstepStats = VatscoopstepStats.Empty
        private set

    private var configured: Boolean = false

    /**
     * 事件入口。
     * 为什么事件收口在这一个分派：量程预检、分阶归属与烂浆降级只此一处改内部结论，
     * 外部不就地改阶位与原因码，保证 Ready/Degraded/Empty/Failed 四态迁移与分阶口径一致。
     */
    fun dispatch(event: StepEvent): StepResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is StepEvent.Inspect -> onInspect(event)
            StepEvent.Reset -> onReset()
        }
    }

    /** 对外暴露阶位边界表：壳层画刻度、做对照都读这一份，不另造口径。 */
    fun boundaries(): List<StepBoundary> = StepBoundaryTable.list

    private fun onInspect(e: StepEvent.Inspect): StepResolution {
        // 量程预检收口在 rangeCheck：1 负值，2 超量程，0 在量程内；先拦脏值再落阶。
        when (rangeCheck(e.degree)) {
            CODE_INVALID_INPUT -> {
                stats = stats.copy(invalidCount = stats.invalidCount + 1)
                lastMark = StepMark.INVALID
                lastHint = "vatscoopstep-invalid-input"
                reasonCode = CODE_INVALID_INPUT
                stage = StepStage.Failed
                return state
            }
            CODE_OUT_OF_RANGE -> {
                stats = stats.copy(outOfRangeCount = stats.outOfRangeCount + 1)
                lastMark = StepMark.OUT_OF_RANGE
                lastHint = "vatscoopstep-out-of-range"
                reasonCode = CODE_OUT_OF_RANGE
                stage = StepStage.Failed
                return state
            }
            else -> Unit
        }
        val band = bandOf(e.degree)
        val pulped = band.stage == BeatStage.PULPED
        if (pulped) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                pulpedCount = stats.pulpedCount + 1,
            )
        } else {
            stats = stats.copy(readyCount = stats.readyCount + 1)
            stats = bumpStageCount(stats, band.stage)
        }
        lastMark = StepMark.READY
        lastHint = ""
        reasonCode = 0
        state = StepResolution(
            reason = StepReason.READY,
            messageKey = band.messageKey,
            adviceKey = band.adviceKey,
            resolved = !pulped,
            degree = e.degree,
            stage = band.stage,
            stageLabel = band.label,
            lowerBound = band.lower,
            upperBound = band.upper,
            nextAdvice = band.nextAdvice,
            beatTurn = 0,
        )
        configured = true
        stage = if (pulped) StepStage.Degraded else StepStage.Ready
        return state
    }

    private fun onReset(): StepResolution {
        state = emptyResolution(0)
        configured = false
        stage = StepStage.Empty
        reasonCode = 0
        lastMark = StepMark.READY
        lastHint = ""
        return state
    }

    /** 量程预检：返回 0 在量程内，1 负值，2 超量程；码值与 companion 错误码对齐。 */
    private fun rangeCheck(degree: Int): Int = when {
        degree < DEG_MIN -> CODE_INVALID_INPUT
        degree > DEG_MAX -> CODE_OUT_OF_RANGE
        else -> 0
    }

    /** 分阶表：下界含、上界不含；烂浆阶上界取量程顶，闭合 55–100。 */
    private fun bandOf(degree: Int): Band = when {
        degree < BOUND_COARSE -> Band(
            stage = BeatStage.RAW,
            label = "生料",
            lower = DEG_MIN,
            upper = BOUND_COARSE,
            messageKey = "vatscoopstep-raw",
            adviceKey = "vatscoopstep-advice-coarse",
            nextAdvice = "转粗捣",
        )
        degree < BOUND_MEDIUM -> Band(
            stage = BeatStage.COARSE,
            label = "粗捣",
            lower = BOUND_COARSE,
            upper = BOUND_MEDIUM,
            messageKey = "vatscoopstep-coarse",
            adviceKey = "vatscoopstep-advice-medium",
            nextAdvice = "转中捣",
        )
        degree < BOUND_FINE -> Band(
            stage = BeatStage.MEDIUM,
            label = "中捣",
            lower = BOUND_MEDIUM,
            upper = BOUND_FINE,
            messageKey = "vatscoopstep-medium",
            adviceKey = "vatscoopstep-advice-fine",
            nextAdvice = "转细捣",
        )
        degree < BOUND_PULPED -> Band(
            stage = BeatStage.FINE,
            label = "细捣",
            lower = BOUND_FINE,
            upper = BOUND_PULPED,
            messageKey = "vatscoopstep-fine",
            adviceKey = "vatscoopstep-advice-check-pulped",
            nextAdvice = "盯防烂浆",
        )
        else -> Band(
            stage = BeatStage.PULPED,
            label = "烂浆",
            lower = BOUND_PULPED,
            upper = DEG_MAX,
            messageKey = "vatscoopstep-pulped",
            adviceKey = "vatscoopstep-advice-relax-beating",
            nextAdvice = "回松捣打",
        )
    }

    /** 分阶计数：在制阶分别累加，烂浆阶已在 degraded 分支单列，不重复进 ready。 */
    private fun bumpStageCount(s: VatscoopstepStats, stage: BeatStage): VatscoopstepStats = when (stage) {
        BeatStage.RAW -> s.copy(rawCount = s.rawCount + 1)
        BeatStage.COARSE -> s.copy(coarseCount = s.coarseCount + 1)
        BeatStage.MEDIUM -> s.copy(mediumCount = s.mediumCount + 1)
        BeatStage.FINE -> s.copy(fineCount = s.fineCount + 1)
        BeatStage.PULPED -> s.copy(pulpedCount = s.pulpedCount + 1)
    }

    /** 空态结论：阶名回落生料，边界归零，避免未投料吐出脏阶。 */
    private fun emptyResolution(degree: Int): StepResolution = StepResolution(
        reason = StepReason.READY,
        messageKey = "",
        adviceKey = "vatscoopstep-advice-feed",
        resolved = false,
        degree = degree,
        stage = BeatStage.RAW,
        stageLabel = "生料",
        lowerBound = DEG_MIN,
        upperBound = BOUND_COARSE,
        nextAdvice = "待投料",
        beatTurn = 0,
    )

    /** 内部分阶条目：边界、文案、建议一次带齐，供判定表与测试对照。 */
    private data class Band(
        val stage: BeatStage,
        val label: String,
        val lower: Int,
        val upper: Int,
        val messageKey: String,
        val adviceKey: String,
        val nextAdvice: String,
    )

    companion object {
        /** 有效量程：叩解度下限 0，上限 100。 */
        const val DEG_MIN = 0
        const val DEG_MAX = 100

        /** 四档边界：生料/粗捣界 10，粗捣/中捣界 25，中捣/细捣界 40，细捣/烂浆界 55。 */
        const val BOUND_COARSE = 10
        const val BOUND_MEDIUM = 25
        const val BOUND_FINE = 40
        const val BOUND_PULPED = 55

        const val CODE_INVALID_INPUT = 1
        const val CODE_OUT_OF_RANGE = 2
    }
}
