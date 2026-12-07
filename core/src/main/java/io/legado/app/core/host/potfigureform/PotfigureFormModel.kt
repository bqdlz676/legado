package io.legado.app.core.host.potfigureform

/**
 * 俑体形制域模型：把俑高、肩宽、泥料量三类原始输入规整为可计算的制坯参数。
 * 为什么单独成层：Host 只做校验与编排，Model 只承载数据与口径常量，
 * 便于单测逐段核对数值，也避免推算公式散落在界面调用方。
 * 适用条件：仅服务小型陶俑作坊口径的坯件注记，不接窑器烧成、釉料配方等外部工序。
 */

/** 合法区间常量：取值参考常规陶俑坯件规模，越界即判非法而不继续推算。 */
object PotfigureBounds {
    const val HEIGHT_MIN = 3.0
    const val HEIGHT_MAX = 200.0
    const val SHOULDER_MIN = 1.0
    const val SHOULDER_MAX = 120.0
    const val CLAY_MIN = 0.1
    const val CLAY_MAX = 500.0

    // 以下工艺系数只在本包内使用，集中在此便于统一复核口径。
    const val BODY_FILL_RATIO = 0.62
    const val CLAY_DENSITY_KG_PER_L = 1.85
    const val TRIM_LOSS_FACTOR = 1.15
    const val LINEAR_SHRINKAGE_RATIO = 0.085
}

/** 错误码：0 为成功，其余按输入段区分，便于上游定位是哪一项越界。 */
object PotfigureCode {
    const val OK = 0
    const val ERR_HEIGHT = 101
    const val ERR_SHOULDER = 102
    const val ERR_CLAY = 103
    const val ERR_NON_FINITE = 104
}

/** 原始输入三元组；不做清洗，原样交给 Host 判定合法性。 */
data class PotfigureFormInput(
    val heightCm: Double,
    val shoulderCm: Double,
    val clayKg: Double
)

/** 推算结果：错误时数值字段回落为 0 与空说明，保证调用方拿到确定对象而非 null。 */
data class PotfigureFormResult(
    val errorCode: Int,
    val clayConsumptionKg: Double,
    val segmentModulus: Int,
    val shrinkageRatio: Double,
    val shrinkHeightCm: Double,
    val volumeProxyCm3: Double,
    val clayGapKg: Double,
    val sufficient: Boolean,
    val note: String
)

/** 用料档位描述：按耗泥量分级，便于备料时区分小件与大件，阈值固定不随批次波动。 */
enum class DemandBand(val upperKg: Double, val label: String) {
    LIGHT(2.0, "小件轻料"),
    MEDIUM(8.0, "中件常料"),
    HEAVY(Double.POSITIVE_INFINITY, "大件重料");
}

/**
 * 分段模数档位：按俑高区间决定泥塑可分几段堆塑。
 * 为什么按身高切档：俑体越高，重心与干燥收缩越难一体成型，必须分段接合，
 * 档距取自立塑受力经验；首档命中即返回，避免跨档重复计数。
 */
enum class SegmentTier(val upper: Double, val modulus: Int, val label: String) {
    MINI(15.0, 1, "单件直塑"),
    SMALL(30.0, 2, "上下两段"),
    MEDIUM(50.0, 3, "头身两段加座"),
    LARGE(80.0, 4, "胸腰胯三段加座"),
    GIANT(Double.POSITIVE_INFINITY, 5, "头躯干四肢分段");
}

/** 一组已成型制坯参数的快照，供 Stats 做批量汇总时保留上下文。 */
data class PotfigureFormSnapshot(
    val input: PotfigureFormInput,
    val result: PotfigureFormResult
)
