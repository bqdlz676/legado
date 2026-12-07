package io.legado.app.core.host.giltline

/**
 * 书口描线输入（纯 JVM 整数，不持有平台类型）。
 *
 * 为什么这样做：线条排布只由「书口宽 × 描线间距」两个整数决定，
 * 时间戳由调用方带入，Host 不取系统时钟；本包与其他 host 子目录互不 import。
 *
 * @property width 书口宽度（宽度单位，非负整数）。
 * @property spacing 相邻描线间距（宽度单位，正整数；0 非法）。
 * @property nowMs 调用方传入的毫秒时间戳，宿主不另取时钟。
 */
data class LineInput(
    val width: Int,
    val spacing: Int,
    val nowMs: Long,
)

/**
 * 描线排布快照（不可变，外部只读；全部为整数口径）。
 *
 * @property width 归一化之后的书口宽。
 * @property spacing 归一化之后的间距。
 * @property lines 线条数 = 宽度 / 间距（整数除法）。
 * @property remainder 首尾余量总和 = 宽度 % 间距。
 * @property headMargin 首条线前余量 = 余量总和 / 2。
 * @property tailMargin 末条线后余量 = 余量总和 - 首余量。
 * @property centerOffset 居中偏移量，等于首余量；余量为 0 时为 0。
 * @property needCenter 余量大于 0 时为 true，需要整体居中偏移。
 */
data class LineSnapshot(
    val width: Int,
    val spacing: Int,
    val lines: Int,
    val remainder: Int,
    val headMargin: Int,
    val tailMargin: Int,
    val centerOffset: Int,
    val needCenter: Boolean,
)

/**
 * 描线诊断四态封闭集合：Ready / Degraded / Empty / Failed，禁 null 兜底。
 *
 * - Ready：输入合法且排布对称可用。
 * - Degraded：间距越界被钳制，或存在首尾余量需要居中偏移。
 * - Empty：书口宽为 0，没有可排布的对象。
 * - Failed：宽或间距为负，或间距为 0（除零保护），携带错误码与文案键。
 */
sealed class LineResult {

    /** 测算通过：排布对称，快照完整。 */
    data class Ready(
        val snapshot: LineSnapshot,
        val nowMs: Long,
    ) : LineResult()

    /** 降级：越界钳制或需要居中，壳层按建议键渲染动作。 */
    data class Degraded(
        val reasonKey: String,
        val suggestionKey: String,
        val snapshot: LineSnapshot,
        val nowMs: Long,
    ) : LineResult()

    /** 空态：书口宽为 0，只回文案与建议。 */
    data class Empty(
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long,
    ) : LineResult()

    /** 失败：负值或间距为 0，携带错误码，不产出快照。 */
    data class Failed(
        val code: Int,
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long,
    ) : LineResult()
}
