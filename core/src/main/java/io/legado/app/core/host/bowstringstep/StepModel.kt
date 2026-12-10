package io.legado.app.core.host.bowstringstep

/**
 * 射程分阶的数据契约（step 包）。
 * 口径：礼射射程切五阶——近、中、远、极、超；边界等值归属在 [StepSpec] 写死。
 */

/**
 * 阶名。INVALID 留给负数、NaN、无穷等无法落阶的输入，不混入五阶统计。
 * @param label 阶名汉文注记
 * @param lowerBoundM 该阶下界（米），含端点
 * @param upperBoundM 该阶上界（米），不含端点；超阶上界记无穷大占位
 */
enum class StepTier(
    val label: String,
    val lowerBoundM: Double,
    val upperBoundM: Double
) {
    /** 近阶：最近一档，0 起 */
    NEAR("近", 0.0, 30.0),

    /** 中阶：30 起 */
    MID("中", 30.0, 60.0),

    /** 远阶：60 起 */
    FAR("远", 60.0, 90.0),

    /** 极阶：90 起 */
    EXTREME("极", 90.0, 120.0),

    /** 超阶：120 起，上不封顶 */
    SUPER("超", 120.0, Double.POSITIVE_INFINITY),

    /** 非法输入兜底阶，不参与五阶分布，区间留空 */
    INVALID("无效", Double.NaN, Double.NaN);

    /** 五阶清单，统计分布时按此顺序列名补零 */
    companion object {
        /** 可落阶的五阶，不含 INVALID */
        val FIVE_TIERS: List<StepTier> = listOf(NEAR, MID, FAR, EXTREME, SUPER)
    }
}

/**
 * 分阶边界表。边界值采用「左闭右开、等值归上一阶」的固定口径：
 * 例如射程恰为 30.0 米，不留在近阶，落入中阶；其余边界同理。
 * 写死这条口径是为了统计复算时不会因浮点边界争议产生两套分布。
 */
object StepSpec {

    /** 各阶上界（米），依次为中、远、极、超的起点；近阶下界为 0 */
    val BOUNDARIES_M = doubleArrayOf(30.0, 60.0, 90.0, 120.0)

    /** 近阶下界（米）：小于 0 视为测距失真，落 INVALID */
    const val MIN_VALID_M = 0.0

    /** 边界判定容差：与边界相差不超过此值视为恰好命中边界，避免浮点尾数误判 */
    const val BOUNDARY_EPSILON = 1e-9

    /** 阶名注记模板：落阶结果出台账时用一句话描述区间 */
    const val RANGE_DESC_TEMPLATE = "%s阶（%.1f–%.1f 米）"
}

/**
 * 单条射程落阶结果。
 * @param rangeM 原始射程，单位米；非法输入原样保留便于溯源
 * @param tier 落阶结果，见 [StepTier]
 * @param boundaryHit 是否恰好命中某条边界；命中时按等值归上一阶
 * @param reason 落阶或兜底原因，供台账注记
 */
data class StepResult(
    val rangeM: Double,
    val tier: StepTier,
    val boundaryHit: Boolean,
    val reason: String
)

/**
 * 单条边界条目：上界与该边界之上的阶对应。
 * @param upperBoundM 边界值（米）
 * @param tier 跨过此边界后落入的阶
 */
data class StepBoundary(
    val upperBoundM: Double,
    val tier: StepTier
)

/**
 * 阶区间描述条目。供台账绘制阶界刻度与区间注记，不参与落阶判定。
 * @param tier 阶名
 * @param lowerBoundM 下界（含）
 * @param upperBoundM 上界（不含）
 * @param label 汉文阶名
 */
data class StepInterval(
    val tier: StepTier,
    val lowerBoundM: Double,
    val upperBoundM: Double,
    val label: String
)
