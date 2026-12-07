package io.legado.app.core.host.pondblank

/**
 * 兜底输入类别：NORMAL 正常；其余六类对应派单要求的六种病态输入。
 * 类别只作归因，真正的兜底由 Host 把每类输入折算成有限确定值。
 */
enum class BlankKind {
    NORMAL,
    EMPTY_SECTION,
    ZERO_SLOPE,
    NEGATIVE_WIDTH,
    ALL_NAN,
    HUGE_VALUE,
    TINY_VALUE,
}

/** 处置归因：READY 原值可用；RECOVERED 经符号/截断恢复；FALLBACK_APPLIED 落入哨兵默认值。 */
enum class BlankReason {
    READY,
    RECOVERED,
    FALLBACK_APPLIED,
}

/**
 * 待检断面输入；五个维度均可空，空表示该维度未填报。
 * 为什么用可空 Double 而不是包装 null：入参层允许缺报，出参层禁止 null，两侧口径分开。
 */
data class PondBlankInput(
    val width: Double?,
    val depth: Double?,
    val slope: Double?,
    val area: Double?,
    val leakage: Double?,
)

/**
 * 兜底结论；safe 系列字段全部有限非空，禁 null、禁 NaN、禁无穷出壳。
 *
 * @property kind 命中的病态类别（正常为 NORMAL）。
 * @property reason 处置归因。
 * @property resolved 是否可用于后续计算。
 * @property fallbackUsed 是否对任一维度动用了哨兵兜底。
 * @property safeWidth 折算后底宽（米）。
 * @property safeDepth 折算后水深（米）。
 * @property safeSlope 折算后纵坡（不小于最小坡哨兵）。
 * @property safeArea 折算后面积（平方米）。
 * @property safeLeakage 折算后渗漏率（0..1）。
 * @property messageKey 文案键。
 */
data class PondBlankOutcome(
    val kind: BlankKind,
    val reason: BlankReason,
    val resolved: Boolean,
    val fallbackUsed: Boolean,
    val safeWidth: Double,
    val safeDepth: Double,
    val safeSlope: Double,
    val safeArea: Double,
    val safeLeakage: Double,
    val messageKey: String,
)

/** 壳层事件封闭集合：检兜底走 Inspect，复位走 Reset。 */
sealed interface PondBlankEvent {

    /** 检查一组可空断面维度，返回确定结论。 */
    data class Inspect(
        val input: PondBlankInput,
        val nowMs: Long,
    ) : PondBlankEvent

    /** 复位：结论回空态，累计台账不清零。 */
    data object Reset : PondBlankEvent
}
