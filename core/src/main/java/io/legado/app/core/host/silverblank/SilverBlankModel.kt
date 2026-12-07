package io.legado.app.core.host.silverblank

/**
 * 烫银边线·空态分诊输入（纯 JVM 整数，不持有平台类型）。
 *
 * 为什么这样做：三种空态分别来自版心宽、线距、转折点数，
 * 时间戳由调用方带入，Host 不取系统时钟；本包与其他 host 子目录互不 import。
 *
 * @property pageWidth 版心宽度（宽度单位）。
 * @property lineGap 相邻烫银线的线距（宽度单位）。
 * @property turns 转折点数。
 * @property nowMs 调用方传入的毫秒时间戳，宿主不另取时钟。
 */
data class BlankInput(
    val pageWidth: Int,
    val lineGap: Int,
    val turns: Int,
    val nowMs: Long,
)

/**
 * 分诊通过后的快照（不可变，外部只读；全部为整数口径）。
 *
 * @property pageWidth 归一化之后的版心宽。
 * @property lineGap 归一化之后的线距。
 * @property turns 归一化之后的转折点数。
 * @property valid 三项输入均落在合法区间时为 true。
 */
data class BlankSnapshot(
    val pageWidth: Int,
    val lineGap: Int,
    val turns: Int,
    val valid: Boolean,
)

/**
 * 空态分诊四态封闭集合：Ready / Degraded / Empty / Failed，禁 null 兜底。
 *
 * - Ready：三项输入均合法且达到可用下限。
 * - Degraded：版心偏窄，仍可渲染但需提示。
 * - Empty：版心为 0、线距非法或转折为 0，各带文案键与建议键。
 * - Failed：任一项为负，携带错误码与文案键。
 */
sealed class BlankResult {

    /** 分诊通过：快照完整。 */
    data class Ready(
        val snapshot: BlankSnapshot,
        val nowMs: Long,
    ) : BlankResult()

    /** 降级：版心偏窄，壳层按建议键渲染提示。 */
    data class Degraded(
        val reasonKey: String,
        val suggestionKey: String,
        val snapshot: BlankSnapshot,
        val nowMs: Long,
    ) : BlankResult()

    /** 空态：三种空态之一，只回文案键与建议键。 */
    data class Empty(
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long,
    ) : BlankResult()

    /** 失败：负值，携带错误码，不产出快照。 */
    data class Failed(
        val code: Int,
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long,
    ) : BlankResult()
}
