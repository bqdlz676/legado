package io.legado.app.core.host.hmark

/**
 * 五种高亮参数纯数据模型（为什么这样做：划线 / 波浪 / 底色 / 包围 / 点线五类高亮的
 * 高度、覆盖上下偏移、点距必须在 core 侧有可计算的整数内核，壳层只读数落画笔；
 * 适用条件：纯 JVM 整数定点，不取平台类型、不读系统时钟，时间一律走 nowMs 入参，
 * 本包与 core/host 其他子包互不 import）。
 */

/**
 * 高亮选择输入。
 *
 * @property markType 高亮类型 0..4：0 划线 / 1 波浪 / 2 底色 / 3 包围 / 4 点线；非法落 Failed 不夹紧。
 * @property glyphHeightPx 字高 px；0 计 Empty，负值计 Failed。
 * @property strokeWidthPx 笔画宽 px；0 计 Empty，负值计 Failed。
 * @property nowMs 调用方传入的毫秒时间戳，宿主不取时钟，便于离线复算。
 */
data class MarkInput(
    val markType: Int,
    val glyphHeightPx: Int,
    val strokeWidthPx: Int,
    val nowMs: Long,
)

/**
 * 高亮参数结果四态，禁 null。
 * Ready 参数齐备；Degraded 笔画过粗仍出参数；Empty 字高或笔画宽缺参；
 * Failed 类型非法 / 尺寸负值 / 时刻非法，带错误码与原因键。
 */
sealed class MarkResult {

    /** 高亮参数齐备：高亮高度、覆盖上偏移、覆盖下偏移、点距（非点线类为 0）。 */
    data class Ready(
        val markType: Int,
        val markHeightPx: Int,
        val upperOffsetPx: Int,
        val lowerOffsetPx: Int,
        val dotGapPx: Int,
        val nowMs: Long,
    ) : MarkResult()

    /** 可降级处置：笔画过粗，参数照出，建议收细笔画。 */
    data class Degraded(
        val markType: Int,
        val markHeightPx: Int,
        val upperOffsetPx: Int,
        val lowerOffsetPx: Int,
        val dotGapPx: Int,
        val reasonKey: String,
        val nowMs: Long,
    ) : MarkResult()

    /** 空态：字高或笔画宽为零，各带原因键与建议键。 */
    data class Empty(
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long,
    ) : MarkResult()

    /** 拒入：类型非法 / 尺寸负值 / 时刻非法，带错误码与原因键。 */
    data class Failed(
        val code: Int,
        val reasonKey: String,
        val nowMs: Long,
    ) : MarkResult()
}

/** 本包内收口标记：常规接受 / 笔画过粗降级 / 缺参空态 / 非法拒入。 */
enum class MarkMark {
    PLAIN,
    THICK,
    MISSING,
    REJECTED,
}
