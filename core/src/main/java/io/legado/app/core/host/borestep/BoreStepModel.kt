package io.legado.app.core.host.borestep

/**
 * 掏膛分阶注记：按膛径目标尺寸把梭坯切进五道工序（选木/开料/掏膛/装筘/打磨）。
 * 为什么单独成包：分阶是工艺路线判定，与形制量度、排序、兜底解耦，包间互不 import。
 */

/** 分阶区间常量：四道边界把合法膛径切成五档，单位毫米。 */
object BoreStepBounds {
    const val MIN_BORE_MM = 0.5
    const val MAX_BORE_MM = 30.0

    /** 边界一：≥6.0 进入开料档，低于 6.0 仍在选木档。 */
    const val BOUNDARY_1 = 6.0
    /** 边界二：≥10.0 进入掏膛档。 */
    const val BOUNDARY_2 = 10.0
    /** 边界三：≥14.0 进入装筘档。 */
    const val BOUNDARY_3 = 14.0
    /** 边界四：≥18.0 进入打磨档。 */
    const val BOUNDARY_4 = 18.0
}

/** 五道工序：顺序即工艺先后，ordinal 可用于排产先后对照。 */
enum class BoreStage(val label: String) {
    SELECT_WOOD("选木"),
    CUT_BLANK("开料"),
    BORE_CAVITY("掏膛"),
    REED_SET("装筘"),
    POLISH("打磨")
}

/** 分阶错误码：非法入参走枚举码，不抛异常。 */
enum class StepErrorCode {
    OK,
    ERR_NAN,
    ERR_NOT_POSITIVE,
    ERR_UNDERSIZE,
    ERR_OVERSIZE
}

/** 分阶输入：只认目标膛径，其余形制量由 shuttleform 包负责，本包不重复。 */
data class BoreStepSpec(val boreMm: Double)

/** 分阶结果：落阶工序、区间上下沿、区间文案、是否恰好命中边界值及命中的边界。 */
data class BoreStepResult(
    val stage: BoreStage,
    val stageLabel: String,
    val bandLowMm: Double,
    val bandHighMm: Double,
    val bandText: String,
    val exactBoundary: Boolean,
    val boundaryValueMm: Double?
)

/** 边界四态：Ready 出落阶，Degraded 尺寸偏小可修复，Empty 未判定，Failed 带错误码。 */
sealed interface BoreStepState {
    data class Ready(val spec: BoreStepSpec, val result: BoreStepResult) : BoreStepState
    data class Degraded(val spec: BoreStepSpec, val reason: String) : BoreStepState
    object Empty : BoreStepState
    data class Failed(val code: StepErrorCode, val reason: String) : BoreStepState
}

/** 纯判定层：只做区间归阶，不碰宿主状态，便于边界值逐值对照。 */
object BoreStepMath {

    /** 四道边界值集合，用于判定是否恰好命中边界。 */
    private val boundaries = listOf(
        BoreStepBounds.BOUNDARY_1,
        BoreStepBounds.BOUNDARY_2,
        BoreStepBounds.BOUNDARY_3,
        BoreStepBounds.BOUNDARY_4
    )

    /**
     * 校验膛径：先有限性、再正数、再区间；任一不过返回对应错误码。
     * 适用条件：膛径是工艺目标尺寸，必须为有限正数且落在木梭常见膛径范围内。
     */
    fun check(boreMm: Double): StepErrorCode = when {
        !boreMm.isFinite() -> StepErrorCode.ERR_NAN
        boreMm <= 0.0 -> StepErrorCode.ERR_NOT_POSITIVE
        boreMm < BoreStepBounds.MIN_BORE_MM -> StepErrorCode.ERR_UNDERSIZE
        boreMm > BoreStepBounds.MAX_BORE_MM -> StepErrorCode.ERR_OVERSIZE
        else -> StepErrorCode.OK
    }

    /**
     * 落阶判定：区间为左闭右开，边界值归属高阶。
     * 为什么归高阶：边界尺寸已满足上一阶的开膛余量，归高阶可避免同一件在两阶之间反复返判；
     * 工艺上把"够上一阶"的料直接排进上一阶，减少选木与开料之间的来回倒手。
     */
    fun classify(boreMm: Double): BoreStepResult {
        val exact = boundaries.any { it == boreMm }
        val hit = if (exact) boreMm else null
        return when {
            boreMm < BoreStepBounds.BOUNDARY_1 -> BoreStepResult(
                stage = BoreStage.SELECT_WOOD,
                stageLabel = BoreStage.SELECT_WOOD.label,
                bandLowMm = BoreStepBounds.MIN_BORE_MM,
                bandHighMm = BoreStepBounds.BOUNDARY_1,
                bandText = "0.5 ≤ 膛径 < 6.0",
                exactBoundary = false,
                boundaryValueMm = null
            )
            boreMm < BoreStepBounds.BOUNDARY_2 -> BoreStepResult(
                stage = BoreStage.CUT_BLANK,
                stageLabel = BoreStage.CUT_BLANK.label,
                bandLowMm = BoreStepBounds.BOUNDARY_1,
                bandHighMm = BoreStepBounds.BOUNDARY_2,
                bandText = "6.0 ≤ 膛径 < 10.0",
                exactBoundary = exact,
                boundaryValueMm = hit
            )
            boreMm < BoreStepBounds.BOUNDARY_3 -> BoreStepResult(
                stage = BoreStage.BORE_CAVITY,
                stageLabel = BoreStage.BORE_CAVITY.label,
                bandLowMm = BoreStepBounds.BOUNDARY_2,
                bandHighMm = BoreStepBounds.BOUNDARY_3,
                bandText = "10.0 ≤ 膛径 < 14.0",
                exactBoundary = exact,
                boundaryValueMm = hit
            )
            boreMm < BoreStepBounds.BOUNDARY_4 -> BoreStepResult(
                stage = BoreStage.REED_SET,
                stageLabel = BoreStage.REED_SET.label,
                bandLowMm = BoreStepBounds.BOUNDARY_3,
                bandHighMm = BoreStepBounds.BOUNDARY_4,
                bandText = "14.0 ≤ 膛径 < 18.0",
                exactBoundary = exact,
                boundaryValueMm = hit
            )
            else -> BoreStepResult(
                stage = BoreStage.POLISH,
                stageLabel = BoreStage.POLISH.label,
                bandLowMm = BoreStepBounds.BOUNDARY_4,
                bandHighMm = BoreStepBounds.MAX_BORE_MM,
                bandText = "18.0 ≤ 膛径 ≤ 30.0",
                exactBoundary = exact,
                boundaryValueMm = hit
            )
        }
    }

    /** 失败原因文案：写进 Failed 态，便于工艺记录回溯是哪一类越界。 */
    fun describeFailure(code: StepErrorCode): String = when (code) {
        StepErrorCode.OK -> "参数合法"
        StepErrorCode.ERR_NAN -> "膛径为 NaN 或无穷，无法落阶"
        StepErrorCode.ERR_NOT_POSITIVE -> "膛径非正数，不能作为掏膛目标"
        StepErrorCode.ERR_UNDERSIZE -> "膛径低于最小档，先修坯再落阶"
        StepErrorCode.ERR_OVERSIZE -> "膛径超过最大档，超出木梭工艺范围"
    }

    /** 工序先后顺序：与枚举顺序一致，排产与前后道提示都按这份顺序走。 */
    fun stageOrder(): List<BoreStage> = BoreStage.values().toList()

    /** 上一道工序：选木之前为空；用于提示当前坯料从哪一道转来。 */
    fun previousStage(stage: BoreStage): BoreStage? {
        val idx = stage.ordinal
        return if (idx > 0) BoreStage.values()[idx - 1] else null
    }

    /** 下一道工序：打磨之后为空；用于提示还需流转到哪一道。 */
    fun nextStage(stage: BoreStage): BoreStage? {
        val idx = stage.ordinal
        return if (idx < BoreStage.values().size - 1) BoreStage.values()[idx + 1] else null
    }

    /** 四道边界原值清单：供界面刻度表与测试逐值对照。 */
    fun boundaries(): List<Double> = listOf(
        BoreStepBounds.BOUNDARY_1,
        BoreStepBounds.BOUNDARY_2,
        BoreStepBounds.BOUNDARY_3,
        BoreStepBounds.BOUNDARY_4
    )

    /** 落阶文案：工序名加区间描述，写进工艺注记时直接引用。 */
    fun describe(result: BoreStepResult): String = "${result.stageLabel}（${result.bandText}）"

    /** 全部工序标签：供工序表按工艺先后顺序渲染。 */
    fun stageLabels(): List<String> = stageOrder().map { it.label }

    /** 是否第一道工序：选木是流程起点，无前道。 */
    fun isFirstStage(stage: BoreStage): Boolean = stage.ordinal == 0

    /** 是否最后一道工序：打磨是流程终点，无后道。 */
    fun isLastStage(stage: BoreStage): Boolean =
        stage.ordinal == BoreStage.values().size - 1

    /** 工序总数：固定五道，供界面进度条分段对照。 */
    fun stageCount(): Int = BoreStage.values().size

    /** 边界总数：固定四道，把合法膛径切成五档。 */
    fun boundaryCount(): Int = boundaries().size

    /** 工序到标签的对照：供工序表按枚举直接查名。 */
    fun stageLabelMap(): Map<BoreStage, String> = stageOrder().associateWith { it.label }
}
