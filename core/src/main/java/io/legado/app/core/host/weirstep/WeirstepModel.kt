package io.legado.app.core.host.weirstep

/**
 * 水位归级归因码：READY 落阶成功；其余码对应水位或分界边界不合法。
 * 边界不合法时整次归级拒绝，不猜一个阶位，避免壳层把错误边界当整编结论。
 */
enum class WeirStepReason {
    READY,
    LEVEL_NAN,
    LEVEL_INFINITE,
    BOUNDS_COUNT,
    BOUNDS_NAN,
    BOUNDS_NOT_SORTED,
    BOUNDS_DUP,
}

/**
 * 水位五阶结论；全部字段非空，失败态 tierIndex 取 -1 哨兵，禁 null 出壳。
 *
 * @property reason 归因码。
 * @property resolved 是否成功落阶。
 * @property level 水位原值（米）。
 * @property tierIndex 阶序 0 枯 / 1 低 / 2 常 / 3 高 / 4 汛；失败为 -1。
 * @property tierName 阶名。
 * @property lowerBound 本阶下界（米）；枯阶下界为负无穷哨兵 [Double.NEGATIVE_INFINITY]。
 * @property upperBound 本阶上界（米）；汛阶上界为正无穷哨兵 [Double.POSITIVE_INFINITY]。
 * @property attribution 等值归属口径说明，写死供壳层与测试核对。
 * @property bounds 本次使用的四条分界（升序）。
 * @property messageKey 文案键。
 */
data class WeirStepResolution(
    val reason: WeirStepReason,
    val resolved: Boolean,
    val level: Double,
    val tierIndex: Int,
    val tierName: String,
    val lowerBound: Double,
    val upperBound: Double,
    val attribution: String,
    val bounds: List<Double>,
    val messageKey: String,
)

/**
 * 壳层事件封闭集合：归级走 Inspect，复位走 Reset。
 * 五阶由四条分界切出，分界外两侧分别归入枯阶与汛阶。
 */
sealed interface WeirStepEvent {

    /** 按水位与四条分界归级；bounds 长度必须为 4 且严格升序。 */
    data class Inspect(
        val level: Double,
        val bounds: List<Double>,
        val nowMs: Long,
    ) : WeirStepEvent

    /** 复位：结论回空态，累计台账不清零。 */
    data object Reset : WeirStepEvent
}
