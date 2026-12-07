package io.legado.app.core.host.silverrule

/**
 * 烫银边线·版心排规输入（纯 JVM 整数，不持有平台类型）。
 *
 * 为什么这样做：线规只由「版心宽 × 线距」两个整数决定，
 * 时间戳由调用方带入，Host 不取系统时钟；本包与其他 host 子目录互不 import。
 *
 * @property pageWidth 版心宽度（宽度单位，非负整数）。
 * @property lineGap 相邻烫银线的线距（宽度单位，正整数；0 非法，触发除零保护）。
 * @property nowMs 调用方传入的毫秒时间戳，宿主不另取时钟。
 */
data class RuleInput(
    val pageWidth: Int,
    val lineGap: Int,
    val nowMs: Long,
)

/**
 * 线规排布快照（不可变，外部只读；全部为整数口径）。
 *
 * @property pageWidth 归一化之后的版心宽。
 * @property lineGap 归一化之后的线距。
 * @property lines 可排线条数 = 版心宽 / 线距（整数除法）。
 * @property remainder 排满线条后的余量 = 版心宽 % 线距。
 * @property headMargin 首线前边距 = 余量 / 2。
 * @property tailMargin 末线后边距 = 余量 - 首边距。
 * @property sideMargin 两侧边距的较小值，用于对照边距下限。
 * @property needShrinkGap 较小边距低于下限时为 true，需要缩线距让出边距。
 */
data class RuleSnapshot(
    val pageWidth: Int,
    val lineGap: Int,
    val lines: Int,
    val remainder: Int,
    val headMargin: Int,
    val tailMargin: Int,
    val sideMargin: Int,
    val needShrinkGap: Boolean,
)

/**
 * 线规诊断四态封闭集合：Ready / Degraded / Empty / Failed，禁 null 兜底。
 *
 * - Ready：输入合法且两侧边距均达到下限。
 * - Degraded：边距不足，壳层按建议键渲染「缩线距」动作。
 * - Empty：版心宽为 0，没有可排布的对象。
 * - Failed：宽或线距为负，或线距为 0（除零保护），携带错误码与文案键。
 */
sealed class RuleResult {

    /** 测算通过：边距达标，快照完整。 */
    data class Ready(
        val snapshot: RuleSnapshot,
        val nowMs: Long,
    ) : RuleResult()

    /** 降级：边距不足需缩线距，壳层按建议键渲染动作。 */
    data class Degraded(
        val reasonKey: String,
        val suggestionKey: String,
        val snapshot: RuleSnapshot,
        val nowMs: Long,
    ) : RuleResult()

    /** 空态：版心宽为 0，只回文案与建议。 */
    data class Empty(
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long,
    ) : RuleResult()

    /** 失败：负值或线距为 0，携带错误码，不产出快照。 */
    data class Failed(
        val code: Int,
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long,
    ) : RuleResult()
}
