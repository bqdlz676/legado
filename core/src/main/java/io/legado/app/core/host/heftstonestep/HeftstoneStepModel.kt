package io.legado.app.core.host.heftstonestep

/**
 * 磨石分阶纯计算模型：表面粗糙度（Ra 微米）→ 五道工序落阶（选石/开料/粗磨/细磨/抛光）。
 *
 * 为什么越界只落错误码：本层是只读工艺注记，不能因一条坏数据中断整批分阶；
 * 故非法入参在模型内收口为确定结论，不抛异常、不除零。
 * 适用条件：Ra 为非负实数，单位微米；纯 JVM，无平台依赖。
 */

/** 工序落阶枚举：SELECT_STONE 选石；ROUGH_CUT 开料；COARSE_GRIND 粗磨；
 *  FINE_GRIND 细磨；POLISH 抛光；UNKNOWN 未收口兜底。 */
enum class HeftstoneStage(val order: Int, val labelKey: String, val gritKey: String) {
    SELECT_STONE(1, "heftstone.stage.select", "heftstone.grit.select"),
    ROUGH_CUT(2, "heftstone.stage.cut", "heftstone.grit.cut"),
    COARSE_GRIND(3, "heftstone.stage.coarse", "heftstone.grit.coarse"),
    FINE_GRIND(4, "heftstone.stage.fine", "heftstone.grit.fine"),
    POLISH(5, "heftstone.stage.polish", "heftstone.grit.polish"),
    UNKNOWN(0, "heftstone.stage.unknown", "heftstone.grit.unknown"),
}

/** 分阶归因枚举：READY 落阶成立；NAN_INPUT 含非数值；NEGATIVE_RA 粗糙度为负；
 *  RANGE_INVALID 超出登记量程；INVALID 兜底非法。 */
enum class HeftstoneStepReason {
    READY,
    NAN_INPUT,
    NEGATIVE_RA,
    RANGE_INVALID,
    INVALID,
}

/** 分阶边界与量程常数：量程 0–500 微米；四道边界自粗至细 80 / 40 / 16 / 6 微米。 */
object HeftstoneStepBounds {
    /** 粗糙度量程下限：Ra 不可能为负，负值视为登记反号。 */
    const val MIN_RA = 0.0
    /** 粗糙度量程上限：超过此值视为毛胚未上磨盘，不在本批分阶口径内。 */
    const val MAX_RA = 500.0
    /** 选石与开料边界（微米）：80 及以上仍是带皮毛胚。 */
    const val EDGE_CUT = 80.0
    /** 开料与粗磨边界（微米）：40 及以上尚未打掉开料刀痕。 */
    const val EDGE_COARSE = 40.0
    /** 粗磨与细磨边界（微米）：16 及以上仍可见磨痕。 */
    const val EDGE_FINE = 16.0
    /** 细磨与抛光边界（微米）：6 及以上未到镜面细磨。 */
    const val EDGE_POLISH = 6.0
    /** 选石道建议去除余量（微米）：打掉表皮风化层与裂纹。 */
    const val ALLOWANCE_SELECT = 200.0
    /** 开料道建议去除余量（微米）：顺刀痕找平坯面。 */
    const val ALLOWANCE_CUT = 60.0
    /** 粗磨道建议去除余量（微米）：打掉开料深痕。 */
    const val ALLOWANCE_COARSE = 20.0
    /** 细磨道建议去除余量（微米）：收细磨痕方向。 */
    const val ALLOWANCE_FINE = 8.0
    /** 抛光道建议去除余量（微米）：仅去微痕，不做大切削。 */
    const val ALLOWANCE_POLISH = 2.0
    /** 工序总道数：五道工序固定，便于分档校验与进度注记。 */
    const val STAGE_COUNT = 5
}

/**
 * 分阶结论（不可变；数值字段均有确定默认值，禁止 null 兜底）。
 *
 * @property reason 归因码；@property resolved 是否落阶成功；
 * @property messageKey 提示文案键；@property adviceKey 处置建议键；
 * @property ra 录入粗糙度；@property stage 落阶工序；@property stageOrder 工序序号 1–5；
 * @property nextStage 下一工序；@property stageNameKey 工序名文案键；
 * @property targetLow 本阶目标粗糙度下限；@property targetHigh 本阶目标粗糙度上限；
 * @property allowanceUm 本道建议去除余量；@property gritKey 磨料目数文案键；
 * @property gapUm 距下一阶门槛的粗糙度差；@property readyForNext 是否达到晋级门槛。
 */
data class HeftstoneStepResult(
    val reason: HeftstoneStepReason = HeftstoneStepReason.INVALID,
    val resolved: Boolean = false,
    val messageKey: String = "",
    val adviceKey: String = "",
    val ra: Double = 0.0,
    val stage: HeftstoneStage = HeftstoneStage.UNKNOWN,
    val stageOrder: Int = 0,
    val nextStage: HeftstoneStage = HeftstoneStage.UNKNOWN,
    val stageNameKey: String = "",
    val targetLow: Double = 0.0,
    val targetHigh: Double = 0.0,
    val allowanceUm: Double = 0.0,
    val gritKey: String = "",
    val gapUm: Double = 0.0,
    val readyForNext: Boolean = false,
    val midpointRa: Double = 0.0,
    val isFinal: Boolean = false,
    val progressRatio: Double = 0.0,
    val roughStage: Boolean = false,
    val nextLabelKey: String = "",
)

/** 纯计算模型：无状态、不读系统钟、不做 IO，便于逐条对照单测。 */
object HeftstoneStepModel {

    /** 先判非数值：NaN 与任何区间比较恒假，必须最先收口，避免漏进后续判定。 */
    fun hasNaN(ra: Double): Boolean = ra.isNaN()

    /**
     * 落阶判定：四道边界把量程切成五段；边界值归粗侧（序号更小的工序）。
     * 理由：临界件先按上一道工序验收，未达下一道门槛不提前晋级，
     * 避免擦线抛光留下粗纹；故 80 归选石、40 归开料、16 归粗磨、6 归细磨。
     * 适用条件：入参已通过非负与量程校验；本函数只做分段。
     */
    fun stageOf(ra: Double): HeftstoneStage = when {
        ra >= HeftstoneStepBounds.EDGE_CUT -> HeftstoneStage.SELECT_STONE
        ra >= HeftstoneStepBounds.EDGE_COARSE -> HeftstoneStage.ROUGH_CUT
        ra >= HeftstoneStepBounds.EDGE_FINE -> HeftstoneStage.COARSE_GRIND
        ra >= HeftstoneStepBounds.EDGE_POLISH -> HeftstoneStage.FINE_GRIND
        else -> HeftstoneStage.POLISH
    }

    /** 下一工序：末道抛光之后不再晋级，返回抛光本身，避免空指向下一阶。 */
    fun nextOf(stage: HeftstoneStage): HeftstoneStage = when (stage) {
        HeftstoneStage.SELECT_STONE -> HeftstoneStage.ROUGH_CUT
        HeftstoneStage.ROUGH_CUT -> HeftstoneStage.COARSE_GRIND
        HeftstoneStage.COARSE_GRIND -> HeftstoneStage.FINE_GRIND
        HeftstoneStage.FINE_GRIND -> HeftstoneStage.POLISH
        else -> HeftstoneStage.POLISH
    }

    /** 本阶目标粗糙度区间：粗侧含边界、细侧不含边界，与落阶判定口径保持一致。 */
    fun stageRange(stage: HeftstoneStage): Pair<Double, Double> = when (stage) {
        HeftstoneStage.SELECT_STONE -> HeftstoneStepBounds.EDGE_CUT to HeftstoneStepBounds.MAX_RA
        HeftstoneStage.ROUGH_CUT -> HeftstoneStepBounds.EDGE_COARSE to HeftstoneStepBounds.EDGE_CUT
        HeftstoneStage.COARSE_GRIND -> HeftstoneStepBounds.EDGE_FINE to HeftstoneStepBounds.EDGE_COARSE
        HeftstoneStage.FINE_GRIND -> HeftstoneStepBounds.EDGE_POLISH to HeftstoneStepBounds.EDGE_FINE
        HeftstoneStage.POLISH -> HeftstoneStepBounds.MIN_RA to HeftstoneStepBounds.EDGE_POLISH
        HeftstoneStage.UNKNOWN -> 0.0 to 0.0
    }

    /** 本道建议去除余量：工序越粗余量越大；抛光只收微痕，避免过抛伤面。 */
    fun allowanceOf(stage: HeftstoneStage): Double = when (stage) {
        HeftstoneStage.SELECT_STONE -> HeftstoneStepBounds.ALLOWANCE_SELECT
        HeftstoneStage.ROUGH_CUT -> HeftstoneStepBounds.ALLOWANCE_CUT
        HeftstoneStage.COARSE_GRIND -> HeftstoneStepBounds.ALLOWANCE_COARSE
        HeftstoneStage.FINE_GRIND -> HeftstoneStepBounds.ALLOWANCE_FINE
        HeftstoneStage.POLISH -> HeftstoneStepBounds.ALLOWANCE_POLISH
        HeftstoneStage.UNKNOWN -> 0.0
    }

    /** 距下一阶门槛的粗糙度差：粗侧工序为现 Ra 减去下一边界；抛光已到末道，差值记零。 */
    fun gapToNext(ra: Double, stage: HeftstoneStage): Double = when (stage) {
        HeftstoneStage.SELECT_STONE -> ra - HeftstoneStepBounds.EDGE_CUT
        HeftstoneStage.ROUGH_CUT -> ra - HeftstoneStepBounds.EDGE_COARSE
        HeftstoneStage.COARSE_GRIND -> ra - HeftstoneStepBounds.EDGE_FINE
        HeftstoneStage.FINE_GRIND -> ra - HeftstoneStepBounds.EDGE_POLISH
        else -> 0.0
    }

    /** 是否达到晋级门槛：差值不大于零即已触及下一边界；末道抛光恒为否，不再设晋级。 */
    fun readyForNext(ra: Double, stage: HeftstoneStage): Boolean =
        stage != HeftstoneStage.POLISH && gapToNext(ra, stage) <= 0.0

    /** 本阶粗糙度区间中值：供工艺注记标注目标位，区间退化时中值取下限。 */
    fun midpointRa(stage: HeftstoneStage): Double {
        val range = stageRange(stage)
        return (range.first + range.second) / 2.0
    }

    /** 是否末道工序：抛光之后不再流转，Host 据此停止排下一工。 */
    fun isFinalStage(stage: HeftstoneStage): Boolean = stage == HeftstoneStage.POLISH

    /** 工序进度：道序号除以总道数；UNKNOWN 记零，避免未收口条目占进度。 */
    fun progressOf(stage: HeftstoneStage): Double =
        if (stage.order == 0) 0.0 else stage.order.toDouble() / HeftstoneStepBounds.STAGE_COUNT

    /** 是否粗加工段：前三道（选石/开料/粗磨）仍在去料，后两道为收光。 */
    fun isRoughStage(stage: HeftstoneStage): Boolean = stage.order in 1..3

    /** 下一工序名文案键：与 nextStage 同源，供注记直接取用，不再二次查表。 */
    fun nextLabelKey(stage: HeftstoneStage): String = nextOf(stage).labelKey

    /** 是否未收口工序：UNKNOWN 不参与工序分布统计，Host 据此跳过落档计数。 */
    fun isUnknown(stage: HeftstoneStage): Boolean = stage == HeftstoneStage.UNKNOWN

    /** 工序序号直取：UNKNOWN 回零，供进度注记与排序对照使用。 */
    fun orderOf(stage: HeftstoneStage): Int = stage.order

    /** 工序名文案键直取：与枚举 labelKey 同源，避免上层拼接字符串。 */
    fun labelOf(stage: HeftstoneStage): String = stage.labelKey

    /** 主判定：按 NaN → 负值 → 超量程 → 落阶 的顺序收口，首个非法即定码。 */
    fun compute(ra: Double): HeftstoneStepResult {
        if (hasNaN(ra)) {
            return HeftstoneStepResult(
                reason = HeftstoneStepReason.NAN_INPUT,
                messageKey = "heftstone.step.nan",
                adviceKey = "heftstone.step.advice.nan",
            )
        }
        if (ra < HeftstoneStepBounds.MIN_RA) {
            return HeftstoneStepResult(
                reason = HeftstoneStepReason.NEGATIVE_RA,
                ra = ra,
                messageKey = "heftstone.step.negative",
                adviceKey = "heftstone.step.advice.negative",
            )
        }
        if (ra > HeftstoneStepBounds.MAX_RA) {
            return HeftstoneStepResult(
                reason = HeftstoneStepReason.RANGE_INVALID,
                ra = ra,
                messageKey = "heftstone.step.range",
                adviceKey = "heftstone.step.advice.range",
            )
        }
        val stage = stageOf(ra)
        val range = stageRange(stage)
        return HeftstoneStepResult(
            reason = HeftstoneStepReason.READY,
            resolved = true,
            messageKey = "heftstone.step.ready",
            adviceKey = "heftstone.step.advice.ready",
            ra = ra,
            stage = stage,
            stageOrder = stage.order,
            nextStage = nextOf(stage),
            stageNameKey = stage.labelKey,
            targetLow = range.first,
            targetHigh = range.second,
            allowanceUm = allowanceOf(stage),
            gritKey = stage.gritKey,
            gapUm = gapToNext(ra, stage),
            readyForNext = readyForNext(ra, stage),
            midpointRa = midpointRa(stage),
            isFinal = isFinalStage(stage),
            progressRatio = progressOf(stage),
            roughStage = isRoughStage(stage),
            nextLabelKey = nextLabelKey(stage),
        )
    }
}
