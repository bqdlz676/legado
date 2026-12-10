package io.legado.app.core.host.petalfoldstep

/**
 * 绢花攒瓣分阶注记——数据模型与口径常量（纯 JVM，无平台依赖、不做 IO）。
 *
 * 工艺背景：瓣片按瓣径大小走不同攒瓣工序，本包把瓣径切到五档工序阶：
 * 上浆 → 裁瓣 → 捏褶 → 攒心 → 装枝。边界值归属写死，判定不抛异常。
 * 口径只记绢花攒瓣工序，与刺绣、织锦、缫丝诸包不交叉。
 */

/**
 * 五道攒瓣工序阶。
 * 区间口径为下闭上开：瓣径达到本档下限即归入本档（见线进档），
 * 上一上限不含，临界值唯一归属，避免两档推诿。
 *
 * @param label 工序中文名
 * @param lowerMm 档下限（含）
 * @param upperMm 档上限（不含）；末档为正无穷
 * @param craftNote 本阶工艺要点注记
 */
enum class FoldStage(
    val label: String,
    val lowerMm: Double,
    val upperMm: Double,
    val craftNote: String,
) {
    /** 上浆：小瓣先上浆挺括，防裁后卷边。 */
    SIZING("上浆", StepSpec.MIN_DIAMETER_MM, 8.0, "薄浆浸透，阴干挺括后再裁"),

    /** 裁瓣：8 mm 起进裁瓣档，刀模下料。 */
    CUTTING("裁瓣", 8.0, 16.0, "按刀模裁片，留刀口余量"),

    /** 捏褶：16 mm 起进捏褶档，瓣根捏褶聚拢。 */
    PLEATING("捏褶", 16.0, 28.0, "瓣根三褶，褶向花心收拢"),

    /** 攒心：28 mm 起进攒心档，多瓣围心扎牢。 */
    CENTERING("攒心", 28.0, 45.0, "围心排瓣，线扎瓣根"),

    /** 装枝：45 mm 起进装枝档，花头接枝定型。 */
    STEMMING("装枝", 45.0, Double.POSITIVE_INFINITY, "花头套接花杆，缠线固定");

    /** 瓣径是否落在本档区间内；边界归属由下闭上开口径保证。 */
    fun contains(diameterMm: Double): Boolean =
        diameterMm >= lowerMm && diameterMm < upperMm
}

/**
 * 分阶结论码。
 * OK 为落阶成功；其余为入参越界标记，供上层退料或回浆处理。
 */
enum class StepCode {
    /** 落阶成功。 */
    OK,

    /** 瓣径为 NaN 或无穷大，无法比档。 */
    ERR_NON_FINITE,

    /** 瓣径低于工艺下限：过小不成瓣，退回备料。 */
    ERR_DIAMETER_LOW,

    /** 瓣径超出工艺上限：过大超出本注记口径。 */
    ERR_DIAMETER_HIGH,
}

/**
 * 单瓣落阶结论。
 * @param ok 是否成功落阶
 * @param code 结论码，对应 [StepCode]
 * @param stage 落入工序阶；失败时为 SIZING 零值占位，不返 null
 * @param diameterMm 原始瓣径
 * @param atBoundary 是否正落在某道边界值上
 * @param reason 归属说明，记录边界归属理由
 */
data class StepAssignment(
    val ok: Boolean,
    val code: StepCode,
    val stage: FoldStage,
    val diameterMm: Double,
    val atBoundary: Boolean,
    val reason: String,
) {
    /** 便捷判据：是否为可流转工序的有效落阶。 */
    val isAssigned: Boolean
        get() = ok && code == StepCode.OK
}

/** 分阶口径常量：边界值与允许区间集中处，调工艺只改这里。 */
object StepSpec {

    // 瓣径工艺下限 mm：低于此值裁不出整瓣。
    const val MIN_DIAMETER_MM = 1.0

    // 瓣径工艺上限 mm：高于此值已超出绢花注记口径。
    const val MAX_DIAMETER_MM = 300.0

    // 四道档边界 mm：8 / 16 / 28 / 45；下闭上开，边界归高阶。
    const val BOUNDARY_CUTTING = 8.0
    const val BOUNDARY_PLEATING = 16.0
    const val BOUNDARY_CENTERING = 28.0
    const val BOUNDARY_STEMMING = 45.0

    /** 全部边界值表，供临界判定与注释对照。 */
    val boundaries: List<Double> = listOf(
        BOUNDARY_CUTTING,
        BOUNDARY_PLEATING,
        BOUNDARY_CENTERING,
        BOUNDARY_STEMMING,
    )

    /** 瓣径是否为边界值；非有限值先交 Host 另一关处理。 */
    fun isBoundary(d: Double): Boolean =
        d.isFinite() && boundaries.any { Math.abs(it - d) <= 1e-9 }
}

/**
 * 单道工序的排产提示：瓣数参考与出片节奏，供车间派工对照。
 * @param stage 工序阶
 * @param countHint 该阶参考瓣数
 * @param yieldNote 出片节奏注记
 */
data class StageRule(
    val stage: FoldStage,
    val countHint: Int,
    val yieldNote: String,
)

/** 工序流转口径：顺序与边界对照集中处，Host 与统计都从这里取，避免两处各写一份。 */
object StepFlow {

    /** 五阶工序按先后排列，供流转校验与遍历展示。 */
    fun orderedStages(): List<FoldStage> = FoldStage.values().toList()

    /** 相邻阶边界对：档名加边界值，与枚举区间一一对应。 */
    fun boundaryPairs(): List<Pair<String, Double>> = listOf(
        "裁瓣下限" to StepSpec.BOUNDARY_CUTTING,
        "捏褶下限" to StepSpec.BOUNDARY_PLEATING,
        "攒心下限" to StepSpec.BOUNDARY_CENTERING,
        "装枝下限" to StepSpec.BOUNDARY_STEMMING,
    )

    /** 各阶瓣数参考：小瓣宜密排，大瓣宜疏排。 */
    fun rules(): List<StageRule> = listOf(
        StageRule(FoldStage.SIZING, 18, "上浆阴干，随浆随裁"),
        StageRule(FoldStage.CUTTING, 14, "刀模排料，先裁后检"),
        StageRule(FoldStage.PLEATING, 12, "瓣根捏褶，褶向一致"),
        StageRule(FoldStage.CENTERING, 10, "围心扎线，左右对称"),
        StageRule(FoldStage.STEMMING, 8, "套接花杆，缠线定型"),
    )
}

/**
 * 边界归属记录：一档一行，写明边界值与归属高阶的理由，供验收对照。
 * @param boundaryMm 边界瓣径
 * @param ownedStage 边界值归入的工序阶
 * @param reason 归属理由注记
 */
data class BoundaryRecord(
    val boundaryMm: Double,
    val ownedStage: FoldStage,
    val reason: String,
)

/** 边界归属对照表：与 Host 判定口径一致，单独成表便于审查。 */
object BoundaryTable {

    /** 四道边界逐行登记；下闭上开，边界归高阶。 */
    fun records(): List<BoundaryRecord> = listOf(
        BoundaryRecord(StepSpec.BOUNDARY_CUTTING, FoldStage.CUTTING, "见线进档，8 mm 即按裁瓣下料"),
        BoundaryRecord(StepSpec.BOUNDARY_PLEATING, FoldStage.PLEATING, "见线进档，16 mm 即按捏褶聚拢"),
        BoundaryRecord(StepSpec.BOUNDARY_CENTERING, FoldStage.CENTERING, "见线进档，28 mm 即按攒心围合"),
        BoundaryRecord(StepSpec.BOUNDARY_STEMMING, FoldStage.STEMMING, "见线进档，45 mm 即按装枝定型")
    )

    /** 某档的下限边界值；首档下限为工艺下限。 */
    fun lowerBoundOf(stage: FoldStage): Double = stage.lowerMm

    /** 某档的上限边界值；末档上限记为正无穷。 */
    fun upperBoundOf(stage: FoldStage): Double = stage.upperMm
}
