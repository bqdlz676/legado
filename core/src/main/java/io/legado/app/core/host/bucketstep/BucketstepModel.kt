package io.legado.app.core.host.bucketstep

/**
 * 水位五阶域模型：把水面占井深的比值切为涸/浅/中/深/涌五阶。
 * 纯 JVM 判定件：阶边界写死在宿主，模型只承载入参、结果与状态。
 */

/**
 * 判定入参。
 *
 * @param waterRatio 水面占井深的比值 r，取值域 [0,1]；用比值而非绝对米数，
 *                   以便不同井深之间横向比较，也免去深度归一的重复换算
 * @param wellDepthM 井深（米），可选；用于由比值折算现存水深，缺省按 10 米试算
 */
data class BucketstepSpec(
    val waterRatio: Double,
    val wellDepthM: Double = 10.0
)

/**
 * 归因码：越界归 Failed，不抛异常。
 */
enum class BucketstepCode {
    /** 比值在 [0,1] 界内，落阶成立 */
    Ok,

    /** 比值超出 [0,1] 闭区间 */
    RatioInvalid,

    /** 入参为 NaN 或无穷 */
    NaNInput
}

/**
 * 五阶枚举：label 为阶名单字，落阶结果直接回显。
 */
enum class BucketstepTier(val label: String) {
    /** 涸：见底近枯，可取水量最小 */
    Dry("涸"),

    /** 浅：水面低位，桶易碰底 */
    Shallow("浅"),

    /** 中：水面居中，常规取水 */
    Middle("中"),

    /** 深：水面低位偏深，起吊费力 */
    Deep("深"),

    /** 涌：满溢高位，水量最丰 */
    Surge("涌")
}

/**
 * 水量丰足度：与五阶一一对应，供上层按丰度安排取水优先级。
 */
enum class BucketstepAvailability {
    /** 枯竭：几乎无水可提 */
    Depleted,

    /** 偏低：可取水量有限 */
    Low,

    /** 适中：常规取用 */
    Moderate,

    /** 丰足：水量充裕 */
    Abundant,

    /** 满溢：接近满井 */
    Full
}

/**
 * 阶界记录：把阶位与上下界成对落账，供边界表查表与展示。
 *
 * @param tier 阶位
 * @param lowerBound 下界（含）
 * @param upperBound 上界（涌阶含，其余不含）
 * @param label 阶名单字
 */
data class BucketstepBound(
    val tier: BucketstepTier,
    val lowerBound: Double,
    val upperBound: Double,
    val label: String
)

/**
 * 落阶结果。
 *
 * @param tier 命中阶位
 * @param ratio 回显判定比值
 * @param lowerBound 本阶下界（含）
 * @param upperBound 本阶上界；涌阶上界含，其余四阶上界不含
 * @param boundsText 界区间文案，便于展示与断言等值归属
 * @param tierIndex 阶序编号：涸 0 至涌 4，供下游做连续加权
 * @param waterDepthM 现存水深（米）= 比值 × 井深；井深非有限时落零
 * @param availability 丰足度归类
 * @param adjacentText 相邻阶位文案，标注本阶上下邻阶
 * @param isBoundary 比值是否恰好落在分界上；等值归属由此可单独观测
 * @param midpoint 本阶区间中点，供展示刻度与偏置判断
 */
data class BucketstepResult(
    val tier: BucketstepTier,
    val ratio: Double,
    val lowerBound: Double,
    val upperBound: Double,
    val boundsText: String,
    val tierIndex: Int,
    val waterDepthM: Double,
    val availability: BucketstepAvailability,
    val adjacentText: String,
    val isBoundary: Boolean,
    val midpoint: Double
)

/**
 * 批量落阶汇总：多组比值一次性判定后的分档计数，供水位分布统计。
 *
 * @param judged 参与判定的条目数（含失败条目）
 * @param dry 涸阶命中数
 * @param shallow 浅阶命中数
 * @param middle 中阶命中数
 * @param deep 深阶命中数
 * @param surge 涌阶命中数
 * @param failed 校验失败条目数
 */
data class BucketstepTally(
    val judged: Int,
    val dry: Int,
    val shallow: Int,
    val middle: Int,
    val deep: Int,
    val surge: Int,
    val failed: Int
)

/**
 * 宿主状态：Empty 未入参，Ready 出落阶，Failed 带归因码，Degraded 占位对齐。
 */
sealed interface BucketstepState {

    /** 尚未接收入参的初始态 */
    data object Empty : BucketstepState

    /** 落阶成功态 */
    data class Ready(val result: BucketstepResult, val code: BucketstepCode) : BucketstepState

    /** 校验失败态 */
    data class Failed(val code: BucketstepCode, val reason: String) : BucketstepState

    /** 降级占位：本域无降级路径 */
    data object Degraded : BucketstepState
}
