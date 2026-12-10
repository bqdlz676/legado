package io.legado.app.core.host.fillfragrance

/**
 * 装香分阶纯计算模型：按布料孔隙率把囊料判入五道工序（裁料/缝制/填香/封口/系绳）。
 *
 * 为什么用孔隙率落阶：道工序对布料透气度要求逐级抬高，孔隙率是可测量的单一依据，
 * 避免凭手感在工序间反复横跳；纯 JVM，无平台依赖，越界落错误码不抛异常。
 */

/** 五道工序枚举：CUT_MATERIAL 裁料；SEW 缝制；FILL 填香；SEAL 封口；TIE_CORD 系绳。 */
enum class FillStage(
    /** 工序顺序号：0 为最先道，便于按序排产与相邻阶比较。 */
    val order: Int,
    /** 工序文案键，供壳层取工序名。 */
    val labelKey: String,
    /** 该道工序当量工时（分钟）：按平缝香囊常见耗时给出，只做工序排程参考。 */
    val minutes: Int,
    /** 工序要领键，供壳层取本道注意事项。 */
    val guideKey: String,
) {
    CUT_MATERIAL(0, "fillfragrance.stage.cut", 6, "fillfragrance.guide.cut"),
    SEW(1, "fillfragrance.stage.sew", 12, "fillfragrance.guide.sew"),
    FILL(2, "fillfragrance.stage.fill", 8, "fillfragrance.guide.fill"),
    SEAL(3, "fillfragrance.stage.seal", 5, "fillfragrance.guide.seal"),
    TIE_CORD(4, "fillfragrance.stage.tie", 4, "fillfragrance.guide.tie"),
}

/** 分阶归因：READY 落阶成功；NAN_INPUT 含非数值；OUT_OF_RANGE 孔隙率越出 0–1。 */
enum class FillfragranceReason {
    READY,
    NAN_INPUT,
    OUT_OF_RANGE,
}

/** 四档孔隙率边界：把 0–1 切成五段；边界取值见下注释。 */
object FillfragranceBounds {
    /** 第一边界：低于此值只够裁料，织物太松不宜直接缝囊。 */
    const val B1 = 0.15
    /** 第二边界：达到此值可上缝纫机缝合袋身。 */
    const val B2 = 0.35
    /** 第三边界：达到此值袋身透气可容纳香粉不闷结。 */
    const val B3 = 0.55
    /** 第四边界：达到此值透气已足，可收口系绳不散香。 */
    const val B4 = 0.75
    /** 孔隙率合法下限。 */
    const val MIN_POROSITY = 0.0
    /** 孔隙率合法上限。 */
    const val MAX_POROSITY = 1.0
}

/**
 * 分阶结论（不可变；字段均有确定默认值，禁止 null 兜底）。
 *
 * @property reason 归因码；@property resolved 是否落阶成功；
 * @property stage 命中工序；@property boundaryHit 是否恰落在某条边界值上；
 * @property minutes 命中工序当量工时；@property guideKey 工序要领键；@property messageKey 提示文案键。
 */
data class FillfragranceResult(
    val reason: FillfragranceReason = FillfragranceReason.OUT_OF_RANGE,
    val resolved: Boolean = false,
    val stage: FillStage = FillStage.CUT_MATERIAL,
    val boundaryHit: Boolean = false,
    val minutes: Int = 0,
    val porosity: Double = 0.0,
    val guideKey: String = "",
    val messageKey: String = "",
)

/** 纯计算模型：无状态、不读钟、不做 IO。 */
object FillfragranceModel {

    /** 边界命中判定：等于 B1/B2/B3/B4 任一即记 boundaryHit，供排程标注临界料。 */
    fun isBoundary(porosity: Double): Boolean =
        porosity == FillfragranceBounds.B1 ||
            porosity == FillfragranceBounds.B2 ||
            porosity == FillfragranceBounds.B3 ||
            porosity == FillfragranceBounds.B4

    /**
     * 落阶判定（左闭右开，边界值归高阶）：
     * p < B1 → 裁料；B1 ≤ p < B2 → 缝制；B2 ≤ p < B3 → 填香；
     * B3 ≤ p < B4 → 封口；p ≥ B4 → 系绳。
     *
     * 为什么边界归高阶：孔隙率越高对应越靠后道工序，边界值视为「已达到该档透气要求」，
     * 归上一阶可避免临界样品在相邻两阶间反复横跳；这一归属在测试中按边界值逐条锁死。
     */
    fun stageOf(porosity: Double): FillStage = when {
        porosity < FillfragranceBounds.B1 -> FillStage.CUT_MATERIAL
        porosity < FillfragranceBounds.B2 -> FillStage.SEW
        porosity < FillfragranceBounds.B3 -> FillStage.FILL
        porosity < FillfragranceBounds.B4 -> FillStage.SEAL
        else -> FillStage.TIE_CORD
    }

    /** 上一道工序：首道裁料无前道，返回自身，避免排程出现空引用。 */
    fun previous(stage: FillStage): FillStage =
        FillStage.values().find { it.order == stage.order - 1 } ?: stage

    /** 下一道工序：末道系绳无后道，返回自身，避免排程越界。 */
    fun next(stage: FillStage): FillStage =
        FillStage.values().find { it.order == stage.order + 1 } ?: stage

    /** 相邻判定：两道工序顺序号相差 1 才算相邻，跨道不算衔接。 */
    fun isAdjacent(a: FillStage, b: FillStage): Boolean =
        kotlin.math.abs(a.order - b.order) == 1

    /** 工序要领：按枚举取对应 guideKey，壳层据此提示本道注意事项。 */
    fun guideFor(stage: FillStage): String = stage.guideKey

    /** 主判定：先收口 NaN 与区间越界，合法孔隙率再落阶；不抛异常。 */
    fun classify(porosity: Double): FillfragranceResult {
        if (porosity.isNaN()) {
            return FillfragranceResult(
                reason = FillfragranceReason.NAN_INPUT,
                messageKey = "fillfragrance.porosity.nan",
            )
        }
        if (porosity < FillfragranceBounds.MIN_POROSITY || porosity > FillfragranceBounds.MAX_POROSITY) {
            return FillfragranceResult(
                reason = FillfragranceReason.OUT_OF_RANGE,
                porosity = porosity,
                messageKey = "fillfragrance.porosity.range",
            )
        }
        val stage = stageOf(porosity)
        return FillfragranceResult(
            reason = FillfragranceReason.READY,
            resolved = true,
            stage = stage,
            boundaryHit = isBoundary(porosity),
            minutes = stage.minutes,
            porosity = porosity,
            guideKey = guideFor(stage),
            messageKey = stage.labelKey,
        )
    }

    /** 批量落阶：逐条独立收口，单条坏值不影响其余条目；顺序与入参保持一致。 */
    fun classifyAll(porosities: List<Double>): List<FillfragranceResult> =
        porosities.map { classify(it) }

    /** 一批料的工序分布计数：返回五道工序各自条数，供排程看产能分布。 */
    fun stageCounts(results: List<FillfragranceResult>): Map<FillStage, Int> = FillStage.values().associateWith { stage ->
        results.count { it.stage == stage }
    }

    /** 孔隙率合法性：有限且落在 0–1；NaN 与超界同判非法，主判定据此收口。 */
    fun isValidPorosity(porosity: Double): Boolean =
        !porosity.isNaN() && porosity >= FillfragranceBounds.MIN_POROSITY &&
            porosity <= FillfragranceBounds.MAX_POROSITY

    /** 工序链：按顺序号排出五道工序，供排程从头道向末道流转核对。 */
    fun guideChain(): List<FillStage> = FillStage.values().sortedBy { it.order }

    /** 一批料汇总：总条数、成功/非法/边界命中数、工时合计与工序分布，一次算全。 */
    fun summarize(results: List<FillfragranceResult>): BatchSummary {
        val valid = results.count { it.reason == FillfragranceReason.READY }
        val invalid = results.size - valid
        val boundary = results.count { it.boundaryHit }
        val minutes = results.filter { it.resolved }.sumOf { it.minutes }
        return BatchSummary(
            total = results.size,
            valid = valid,
            invalid = invalid,
            boundary = boundary,
            minutesTotal = minutes,
            byStage = stageCounts(results),
        )
    }

    /** 是否为首道工序：排程起点判定用，首道无前道可衔接。 */
    fun isFirst(stage: FillStage): Boolean = stage.order == FillStage.CUT_MATERIAL.order

    /** 是否为末道工序：排程终点判定用，末道无后道可衔接。 */
    fun isLast(stage: FillStage): Boolean = stage.order == FillStage.TIE_CORD.order

    /** 工序导览清单：逐道带上工时与文案键，供壳层一次性铺开工序说明。 */
    fun guides(): List<StageGuide> = FillStage.values().map { stage ->
        StageGuide(
            stage = stage,
            minutes = stage.minutes,
            labelKey = stage.labelKey,
            guideKey = stage.guideKey,
        )
    }

    /** 单道工序文案键：供壳层按工序取名，避免外部直接摸枚举字段。 */
    fun labelOf(stage: FillStage): String = stage.labelKey

    /** 单道工序要领键：与文案键分列，壳层可分别展示工序名与注意事项。 */
    fun guideOf(stage: FillStage): String = stage.guideKey

    /** 工序总数：恒为五道，供校验侧核对导览清单长度。 */
    fun stageCount(): Int = FillStage.values().size

    /** 归因文案键：按落阶归因取标签，供壳层标明本条料为何落该结论。 */
    fun reasonLabel(reason: FillfragranceReason): String = when (reason) {
        FillfragranceReason.READY -> "fillfragrance.reason.ready"
        FillfragranceReason.NAN_INPUT -> "fillfragrance.reason.nan"
        FillfragranceReason.OUT_OF_RANGE -> "fillfragrance.reason.range"
    }

    /** 工时最重工序：分布计数中最多的一道；空批默认回首道，不返回 null。 */
    fun busiestStage(counts: Map<FillStage, Int>): FillStage {
        if (counts.isEmpty()) return FillStage.CUT_MATERIAL
        return counts.maxByOrNull { it.value }?.key ?: FillStage.CUT_MATERIAL
    }

    /** 工时最轻工序：分布计数中最少的一道；空批默认回首道，保持兜底确定。 */
    fun lightestStage(counts: Map<FillStage, Int>): FillStage {
        if (counts.isEmpty()) return FillStage.CUT_MATERIAL
        return counts.minByOrNull { it.value }?.key ?: FillStage.CUT_MATERIAL
    }
}

/** 工序导览条目（不可变；供壳层展示单道工序的工时与文案键）。 */
data class StageGuide(
    val stage: FillStage,
    val minutes: Int,
    val labelKey: String,
    val guideKey: String,
)

/** 一批料分阶汇总（不可变；计数均为确定整数，禁止 null）。 */
data class BatchSummary(
    val total: Int = 0,
    val valid: Int = 0,
    val invalid: Int = 0,
    val boundary: Int = 0,
    val minutesTotal: Int = 0,
    val byStage: Map<FillStage, Int> = emptyMap(),
) {

    /** 非法占比：批数为零时回 0，避免除零；供壳层看料况合格率。 */
    fun invalidRatio(): Double = if (total == 0) 0.0 else invalid.toDouble() / total

    /** 成功占比：与 invalidRatio 互补，批数为零同样回 0。 */
    fun validRatio(): Double = if (total == 0) 0.0 else valid.toDouble() / total
}
