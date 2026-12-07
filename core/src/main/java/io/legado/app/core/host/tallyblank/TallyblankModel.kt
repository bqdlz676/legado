package io.legado.app.core.host.tallyblank

/**
 * 空态兜底模型：六种病态输入各自成类，兜底结果的数据结构与状态口径在此固定。
 * 为什么区分三种恢复状态：回退默认、压回区间、原样保留的责任不同，
 * 上层可以按状态区分展示，而不是把所有坏输入混成同一个零对象。
 * 适用条件：任何分支都必须产出非空、有限的 BlankMeasure，不许留 null 或崩溃点。
 */

/** 六种病态输入：空尺寸、零锥角、负容量、全 NaN、极巨、极微。 */
enum class BlankKind {
    EMPTY_SIZE, // 长或宽为零/缺失
    ZERO_ANGLE, // 锥角为零或负，堆高算不出
    NEGATIVE_CAPACITY, // 容量为负，账实不符
    ALL_NAN, // 全部数值都是 NaN 或无穷
    EXTREME_HUGE, // 数值超过极巨阈值
    EXTREME_TINY // 数值小到低于极微阈值
}

/** 恢复状态：回退默认、压回安全区间、原样有效。 */
enum class BlankStatus {
    FALLBACK, // 取整套默认值重建
    CLAMPED, // 越界值压回安全区间
    RECOVERED // 入参本就有效，原样保留
}

/** 默认仓廒尺寸（米）：六米长四米宽，是兜底用的常规小廒。 */
const val DEFAULT_LENGTH = 6.0

/** 默认宽度（米），与默认长配套成面。 */
const val DEFAULT_WIDTH = 4.0

/** 默认锥角（度）：三十度是常见粮堆休止角中值。 */
const val DEFAULT_ANGLE = 30.0

/** 默认容量（千克）：约与默认尺寸的测算储量同量级。 */
const val DEFAULT_CAPACITY = 10000.0

/** 极巨阈值（米/千克）：超过即判极巨，压回安全上限。 */
const val HUGE_THRESHOLD = 1.0e12

/** 极微阈值（米/千克）：低于即判极微，抬到最小可用尺度。 */
const val TINY_THRESHOLD = 1.0e-9

/** 极巨压回的尺寸上限（米）。 */
const val HUGE_DIM = 100.0

/** 极巨压回的容量上限（千克）。 */
const val HUGE_CAPACITY = 100000.0

/** 极微抬升的最小尺寸（米）。 */
const val TINY_DIM = 0.01

/** 兜底输入：病态类别与原始数值，原始值允许是 NaN，由 Host 判别。 */
data class BlankInput(
    val kind: BlankKind,
    val lengthM: Double,
    val widthM: Double,
    val angleDeg: Double,
    val capacityKg: Double
)

/** 兜底结果：恢复后的尺寸、角度、容量与派生面积、堆高，附状态说明。 */
data class BlankMeasure(
    val kind: BlankKind,
    val status: BlankStatus,
    val lengthM: Double,
    val widthM: Double,
    val angleDeg: Double,
    val capacityKg: Double,
    val floorAreaM2: Double,
    val pileHeightM: Double,
    val note: String
)
