package io.legado.app.core.host.needlestitchstep

/**
 * 运针分阶状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：针距先过非数闸门；负值落 INVALID；其余按四道边界逐级阶梯落阶。
 * 边界归属写死：边界值归低一阶所在档（区间左开右闭，等号并入当前档）。
 * 理由：边界针距是两档工艺的交接点，按疏朗程度更贴近当前档典型走针；
 * 等号只归一处，相邻阶不会在同一点重复落阶，观测计数不重不漏。
 * nowMs 仅入参透传，不取系统时钟。
 */
class NeedlestitchstepHost {

    /** 当前分阶结论（不可变，外部只读）。 */
    var state: StepResolution = blankResolution()
        private set

    /** 宿主显式二态：Ready / Failed。 */
    var stage: StepStage = StepStage.Failed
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
    var stats: NeedlestitchstepStats = NeedlestitchstepStats.Empty
        private set

    private var configured: Boolean = false

    /**
     * 事件入口。
     * 为什么非数闸门、负值拦截与阶梯落阶收口在本入口：边界归属与阶位计数只随本入口推进，
     * 外部不就地改阶位结论，同一针距重复判定阶位一致，复位只清结论而累计台账不清零。
     */
    fun dispatch(event: StepEvent): StepResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is StepEvent.Classify -> onClassify(event)
            StepEvent.Reset -> onReset()
        }
    }

    private fun onClassify(e: StepEvent.Classify): StepResolution {
        // 第一道闸门：NaN 或无穷无法比较大小，先整体拦下，不进阶梯判定。
        if (e.spacingMm.isNaN() || e.spacingMm.isInfinite()) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1, nanCount = stats.nanCount + 1)
            lastMark = StepMark.NAN_INPUT
            lastHint = "needlestitchstep-nan-input"
            reasonCode = CODE_NAN_INPUT
            stage = StepStage.Failed
            state = blankResolution(spacingMm = e.spacingMm, reason = StepReason.NAN_INPUT)
            configured = true
            return state
        }
        // 第二道闸门：负针距在物理上不存在，归失败态；零针距归入最密阶，不在此拦截。
        if (e.spacingMm < 0.0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = StepMark.INVALID
            lastHint = "needlestitchstep-invalid"
            reasonCode = CODE_INVALID_INPUT
            stage = StepStage.Failed
            state = blankResolution(
                spacingMm = e.spacingMm,
                reason = StepReason.INVALID,
                messageKey = "needlestitchstep-invalid",
                adviceKey = "needlestitchstep-advice-set-spacing",
            )
            configured = true
            return state
        }
        val index = classifyIndex(e.spacingMm)
        val hit = isBoundary(e.spacingMm)
        val boundaryLabel = if (hit) {
            "needlestitchstep-boundary-${BOUNDARIES[index].toString()}"
        } else {
            ""
        }
        val stageCount = perStageCounter(index)
        stats = stats.copy(
            readyCount = stats.readyCount + 1,
            boundaryHitCount = stats.boundaryHitCount + if (hit) 1 else 0,
            stage0Count = stageCount.first,
            stage1Count = stageCount.second,
            stage2Count = stageCount.third,
            stage3Count = stageCount.fourth,
            stage4Count = stageCount.fifth,
        )
        lastMark = StepMark.READY
        lastHint = ""
        reasonCode = 0
        state = StepResolution(
            reason = StepReason.READY,
            messageKey = "needlestitchstep-ready",
            adviceKey = "needlestitchstep-advice-none",
            resolved = true,
            spacingMm = e.spacingMm,
            stageIndex = index,
            stageName = STAGE_NAMES[index],
            boundaryHit = hit,
            boundaryLabel = boundaryLabel,
        )
        configured = true
        stage = StepStage.Ready
        return state
    }

    private fun onReset(): StepResolution {
        state = blankResolution()
        configured = false
        stage = StepStage.Failed
        reasonCode = 0
        lastMark = StepMark.READY
        lastHint = ""
        return state
    }

    /** 取阶位元信息；序号越界回退到上绷档，不抛异常、不返 null。 */
    fun metaOf(index: Int): StageMeta {
        if (index < 0 || index >= STAGE_META.size) return STAGE_META[0]
        return STAGE_META[index]
    }

    /** 按序号取阶位中文名；越界回退空串，供观测侧安全打点。 */
    fun stageNameOf(index: Int): String = metaOf(index).name

    /**
     * 批量落阶汇总：返回 阶位序号 → 次数；非法针距不计入任何阶。
     * 适用条件：批量预览场景，不写宿主状态、不累计统计；入参列表可为空。
     */
    fun summarize(spacings: List<Double>): Map<Int, Int> {
        val counts = mutableMapOf<Int, Int>()
        for (spacing in spacings) {
            val index = pureIndex(spacing)
            if (index < 0) continue
            counts[index] = (counts[index] ?: 0) + 1
        }
        return counts
    }

    /** 纯判定：不写状态、不累计统计，供批量汇总复用；非法返回 -1。 */
    private fun pureIndex(spacing: Double): Int {
        if (spacing.isNaN() || spacing.isInfinite() || spacing < 0.0) return -1
        return classifyIndex(spacing)
    }

    /** 回退五阶元信息表的拷贝；外部拿不到内部可变引用，表结构不会被篡改。 */
    fun stageMetaTable(): List<StageMeta> = STAGE_META.toList()

    /** 取第 index 道边界值；越界回 0，供壳层画标尺时安全取值。 */
    fun boundaryValue(index: Int): Double {
        if (index < 0 || index >= BOUNDARIES.size) return 0.0
        return BOUNDARIES[index]
    }

    /** 判断针距是否落在边界上；纯判定，不写状态、不累计统计。 */
    fun isBoundarySpacing(spacing: Double): Boolean =
        pureIndex(spacing) >= 0 && isBoundary(spacing)

    /** 阶位总数：恒为五阶，供壳层画分段标尺时取刻度数。 */
    fun stageCount(): Int = STAGE_META.size

    /** 边界道数：恒为四道，与五阶区间一一对应。 */
    fun boundaryCount(): Int = BOUNDARIES.size

    /** 四档边界文案：与 BOUNDARIES 同序，供壳层标尺逐道标注。 */
    fun boundaryLabels(): List<String> = BOUNDARIES.map { it.toString() }

    /** 阶位区间文案：下界~上界；收针上界无穷大，渲染成「以上」而不暴露无穷值。 */
    fun rangeLabel(index: Int): String {
        val meta = metaOf(index)
        if (meta.upperBoundMm.isInfinite()) return "${meta.lowerBoundMm} 以上"
        return "${meta.lowerBoundMm}–${meta.upperBoundMm}"
    }

    /**
     * 阶梯落阶：自上而下比较，命中第一道上界即归该档；等号随当前档（归低阶）。
     * 适用条件：针距已判非负、非数；返回序号恒在 0..4。
     */
    private fun classifyIndex(spacing: Double): Int = when {
        spacing <= BOUNDARIES[0] -> 0
        spacing <= BOUNDARIES[1] -> 1
        spacing <= BOUNDARIES[2] -> 2
        spacing <= BOUNDARIES[3] -> 3
        else -> 4
    }

    /** 边界命中判定：四个边界常量都是二进制可精确表示的分数，直接等值比较。 */
    private fun isBoundary(spacing: Double): Boolean =
        spacing == BOUNDARIES[0] || spacing == BOUNDARIES[1] ||
            spacing == BOUNDARIES[2] || spacing == BOUNDARIES[3]

    /** 按阶位取对应计数器，自增后回传五元组，避免宿主里写五段重复 if。 */
    private fun perStageCounter(index: Int): Quintet {
        return when (index) {
            0 -> Quintet(stats.stage0Count + 1, stats.stage1Count, stats.stage2Count, stats.stage3Count, stats.stage4Count)
            1 -> Quintet(stats.stage0Count, stats.stage1Count + 1, stats.stage2Count, stats.stage3Count, stats.stage4Count)
            2 -> Quintet(stats.stage0Count, stats.stage1Count, stats.stage2Count + 1, stats.stage3Count, stats.stage4Count)
            3 -> Quintet(stats.stage0Count, stats.stage1Count, stats.stage2Count, stats.stage3Count + 1, stats.stage4Count)
            else -> Quintet(stats.stage0Count, stats.stage1Count, stats.stage2Count, stats.stage3Count, stats.stage4Count + 1)
        }
    }

    /** 空结论工厂：非法入参也回显原值便于排查，阶位记 -1，不抛异常。 */
    private fun blankResolution(
        spacingMm: Double = 0.0,
        reason: StepReason = StepReason.INVALID,
        messageKey: String = "",
        adviceKey: String = "",
    ): StepResolution = StepResolution(
        reason = reason,
        messageKey = messageKey,
        adviceKey = adviceKey,
        resolved = false,
        spacingMm = spacingMm,
        stageIndex = -1,
        stageName = "",
        boundaryHit = false,
        boundaryLabel = "",
    )

    private data class Quintet(
        val first: Int,
        val second: Int,
        val third: Int,
        val fourth: Int,
        val fifth: Int,
    )

    companion object {
        /** 负值失败码。 */
        const val CODE_INVALID_INPUT = 1

        /** 非数失败码。 */
        const val CODE_NAN_INPUT = 2

        /** 四道针距边界（毫米）：1.0 / 2.0 / 3.5 / 5.0；等号归低阶档。 */
        val BOUNDARIES: DoubleArray = doubleArrayOf(1.0, 2.0, 3.5, 5.0)

        /** 五阶中文名，序号与分阶结论 stageIndex 对齐。 */
        val STAGE_NAMES: List<String> = listOf("上绷", "起针", "平针", "盘金", "收针")

        /**
         * 五阶元信息表：区间边界与 BOUNDARIES 对齐；收针上界记无穷大，
         * 表示超过第四道边界后不再设疏朗上限。注记只描述典型走针，不作工艺评级。
         */
        val STAGE_META: List<StageMeta> = listOf(
            StageMeta(0, "上绷", 0.0, BOUNDARIES[0], "绷紧绣地，落针极密，为后续走针定基准"),
            StageMeta(1, "起针", BOUNDARIES[0], BOUNDARIES[1], "起针定线，针距收窄，纹样轮廓初步落位"),
            StageMeta(2, "平针", BOUNDARIES[1], BOUNDARIES[2], "平针铺底，针距均匀，填充纹样主体"),
            StageMeta(3, "盘金", BOUNDARIES[2], BOUNDARIES[3], "金线盘绕，针距放宽，沿轮廓钉线成形"),
            StageMeta(4, "收针", BOUNDARIES[3], Double.POSITIVE_INFINITY, "收针藏线，针距最疏，收尾固定绣地"),
        )
    }
}
