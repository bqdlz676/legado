package io.legado.app.core.host.hpreset

/**
 * 横排预设纯数据模型（为什么这样做：策略层只定横 / 竖方向，版面容量参数——每行字数、
 * 每页行数、页内可用高、是否需缩字号——必须有一层可计算的整数内核收口；适用条件：
 * 纯 JVM 整数定点，不取平台度量、不读系统时钟，时间一律走 nowMs 入参，本包与
 * core/host 其他子包互不 import）。
 */

/**
 * 横排预设输入。
 *
 * @property fontSizePx 字号 px；0 计 Empty，负值计 Failed。
 * @property lineRatioPerMille 行距倍率千分比，1000 表示单倍行距；负值计 Failed，0 回落单倍。
 * @property segmentGapPx 段距 px；负值计 Failed。
 * @property pageWidthPx 版心宽 px；0 计 Empty，负值计 Failed。
 * @property nowMs 调用方传入的毫秒时间戳，宿主不取时钟，便于离线复算。
 */
data class PresetInput(
    val fontSizePx: Int,
    val lineRatioPerMille: Int,
    val segmentGapPx: Int,
    val pageWidthPx: Int,
    val nowMs: Long,
)

/**
 * 预设结果四态，禁 null。
 * Ready 容量齐备；Degraded 每行字数不足下限或版面过紧，仍带完整容量数；
 * Empty 缺字号或缺页宽；Failed 输入负值或时刻非法，带错误码与原因键。
 */
sealed class PresetResult {

    /** 容量齐备：每行字数、每页行数、页内可用高、是否需缩字号。 */
    data class Ready(
        val charsPerLine: Int,
        val linesPerPage: Int,
        val availableHeightPx: Int,
        val needsShrink: Boolean,
        val nowMs: Long,
    ) : PresetResult()

    /** 可降级处置：容量算得出但读起来偏挤，建议缩字号或放宽版心。 */
    data class Degraded(
        val charsPerLine: Int,
        val linesPerPage: Int,
        val availableHeightPx: Int,
        val needsShrink: Boolean,
        val reasonKey: String,
        val nowMs: Long,
    ) : PresetResult()

    /** 空态：字号或缺页宽，各带原因键与建议键。 */
    data class Empty(
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long,
    ) : PresetResult()

    /** 拒入：负值或时刻非法，带错误码与原因键。 */
    data class Failed(
        val code: Int,
        val reasonKey: String,
        val nowMs: Long,
    ) : PresetResult()
}

/** 本包内收口标记：常规接受 / 字数不足降级 / 缺参空态 / 非法拒入。 */
enum class PresetMark {
    PLAIN,
    SHRINK,
    MISSING,
    REJECTED,
}
