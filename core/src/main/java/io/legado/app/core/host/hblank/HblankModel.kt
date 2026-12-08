package io.legado.app.core.host.hblank

/**
 * 空态与非法态纯数据模型（为什么这样做：字号非法 / 页宽非法 / 主题越界三种空态
 * 必须各带独立文案键与建议键，合法时再出一份可读参数摘要，壳层只翻译 key 不就地
 * 判分支；适用条件：纯 JVM 整数定点，不取平台类型、不读系统时钟，时间一律走
 * nowMs 入参，本包与 core/host 其他子包互不 import）。
 */

/**
 * 空态诊断输入。
 *
 * @property fontSizePx 字号 px；0 计字号非法空态，负值计 Failed。
 * @property pageWidthPx 页宽 px；0 计页宽非法空态，负值计 Failed。
 * @property themeIndex 主题序号；合法闭区间 [0, 3]，越界计主题越界空态。
 * @property nowMs 调用方传入的毫秒时间戳，宿主不取时钟，便于离线复算。
 */
data class BlankInput(
    val fontSizePx: Int,
    val pageWidthPx: Int,
    val themeIndex: Int,
    val nowMs: Long,
)

/**
 * 空态诊断结果四态，禁 null。
 * Ready 合法并带参数摘要；Degraded 每行字数不足建议缩字号；
 * Empty 三种空态各带原因键与建议键；Failed 负值 / 时刻非法，带错误码与原因键。
 */
sealed class BlankResult {

    /** 合法摘要：字号、页宽、主题序号、每行字数与摘要键。 */
    data class Ready(
        val fontSizePx: Int,
        val pageWidthPx: Int,
        val themeIndex: Int,
        val charsPerLine: Int,
        val summaryKey: String,
        val nowMs: Long,
    ) : BlankResult()

    /** 可降级处置：版面字数偏挤，建议缩字号或放宽页宽。 */
    data class Degraded(
        val charsPerLine: Int,
        val reasonKey: String,
        val nowMs: Long,
    ) : BlankResult()

    /** 空态：字号非法 / 页宽非法 / 主题越界，各带原因键与建议键。 */
    data class Empty(
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long,
    ) : BlankResult()

    /** 拒入：负值或时刻非法，带错误码与原因键。 */
    data class Failed(
        val code: Int,
        val reasonKey: String,
        val nowMs: Long,
    ) : BlankResult()
}

/** 本包内收口标记：常规接受 / 字数偏挤降级 / 三种空态 / 非法拒入。 */
enum class BlankMark {
    PLAIN,
    NARROW,
    MISSING,
    REJECTED,
}
