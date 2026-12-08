package io.legado.app.core.host.htheme

/**
 * 四主题参数纯数据模型（为什么这样做：横排策略定方向后，正文墨色阶、底色阶、
 * 行线透明度、暗底高对比开关必须在 core 侧有可计算的整数参数层，壳层只读数上色；
 * 适用条件：纯 JVM 整数定点，色阶口径 0..1000，不取平台类型、不读系统时钟，
 * 时间一律走 nowMs 入参，本包与 core/host 其他子包互不 import）。
 */

/**
 * 主题选择输入。
 *
 * @property themeIndex 主题序号 0..3：0 宣纸 / 1 绢帛 / 2 靛青 / 3 墨夜；越界落 Failed 不夹紧。
 * @property paperWidthPx 纸宽 px；0 计 Empty，负值计 Failed。
 * @property paperHeightPx 纸高 px；0 计 Empty，负值计 Failed。
 * @property nowMs 调用方传入的毫秒时间戳，宿主不取时钟，便于离线复算。
 */
data class ThemeInput(
    val themeIndex: Int,
    val paperWidthPx: Int,
    val paperHeightPx: Int,
    val nowMs: Long,
)

/**
 * 主题参数结果四态，禁 null。
 * Ready 主题参数齐备；Degraded 纸面过窄仍出参数并提示；
 * Empty 纸宽或纸高缺参；Failed 序号越界 / 尺寸负值 / 时刻非法，带错误码与原因键。
 */
sealed class ThemeResult {

    /** 主题参数齐备：正文色阶、底色阶、行线透明千分比、暗底高对比开关。 */
    data class Ready(
        val themeIndex: Int,
        val bodyLevel: Int,
        val paperLevel: Int,
        val lineAlphaPerMille: Int,
        val highContrast: Boolean,
        val paperWidthPx: Int,
        val paperHeightPx: Int,
        val nowMs: Long,
    ) : ThemeResult()

    /** 可降级处置：纸面过窄，参数照出，建议放宽纸面。 */
    data class Degraded(
        val themeIndex: Int,
        val bodyLevel: Int,
        val paperLevel: Int,
        val lineAlphaPerMille: Int,
        val highContrast: Boolean,
        val paperWidthPx: Int,
        val paperHeightPx: Int,
        val reasonKey: String,
        val nowMs: Long,
    ) : ThemeResult()

    /** 空态：纸宽或纸高为零，各带原因键与建议键。 */
    data class Empty(
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long,
    ) : ThemeResult()

    /** 拒入：序号越界 / 尺寸负值 / 时刻非法，带错误码与原因键。 */
    data class Failed(
        val code: Int,
        val reasonKey: String,
        val nowMs: Long,
    ) : ThemeResult()
}

/** 本包内收口标记：常规接受 / 纸面过窄降级 / 缺参空态 / 非法拒入。 */
enum class ThemeMark {
    PLAIN,
    NARROW,
    MISSING,
    REJECTED,
}
