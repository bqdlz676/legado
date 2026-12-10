package io.legado.app.core.host.hoopframeblank

/**
 * 绣地兜底模型：六种异常输入各返确定对象，禁 null、禁抛异常，纯 JVM 纯数值。
 *
 * 为什么单列兜底包：形制/分阶/排序三包在异常输入上只做拦截，壳层仍需要一份
 * 可直接落界面的安全默认值；本包把每类异常映射到一套夹紧后的安全参数，
 * 保证空态、断网、缺参等场景下界面不崩、不出脏数。
 */

/** 兜底归因：NORMAL 正常；EMPTY_GROUND 空绣地；ZERO_SPACING 零针距；NEGATIVE_THREAD 负线粗；
 *  ALL_NAN 参数全 NaN；EXTREME_LARGE 极巨超上限；EXTREME_SMALL 极微低于下限。 */
enum class BlankReason {
    NORMAL,
    EMPTY_GROUND,
    ZERO_SPACING,
    NEGATIVE_THREAD,
    ALL_NAN,
    EXTREME_LARGE,
    EXTREME_SMALL,
}

/**
 * 兜底结论（字段全部非空，禁 null 兜底）。
 *
 * @property reason 归因六分类之一；正常为 NORMAL。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property recovered 是否由异常输入夹紧到安全默认值。
 * @property caseLabel 兜底类别中文标注。
 * @property rawWidthMm 回显的原始绣面长（无法解析记 0）。
 * @property rawHeightMm 回显的原始绣面宽。
 * @property rawSpacingMm 回显的原始针距。
 * @property rawThreadMm 回显的原始线粗。
 * @property safeWidthMm 夹紧后的安全绣面长。
 * @property safeHeightMm 夹紧后的安全绣面宽。
 * @property safeSpacingMm 夹紧后的安全针距。
 * @property safeThreadMm 夹紧后的安全线粗。
 */
data class BlankResolution(
    val reason: BlankReason,
    val messageKey: String,
    val adviceKey: String,
    val recovered: Boolean,
    val caseLabel: String,
    val rawWidthMm: Double,
    val rawHeightMm: Double,
    val rawSpacingMm: Double,
    val rawThreadMm: Double,
    val safeWidthMm: Double,
    val safeHeightMm: Double,
    val safeSpacingMm: Double,
    val safeThreadMm: Double,
)

/** 事件封闭集合：壳层发动作，兜底规则收口在 [HoopframeblankHost]。 */
sealed interface BlankEvent {

    /** 按四类参数落兜底判定；任一异常都返确定对象。 */
    data class Inspect(
        val widthMm: Double,
        val heightMm: Double,
        val spacingMm: Double,
        val threadMm: Double,
        val nowMs: Long,
    ) : BlankEvent

    /** 复位：清空兜底结论（累计统计不清零）。 */
    data object Reset : BlankEvent
}

/** 收口标记与归因同构。 */
enum class BlankMark {
    NORMAL,
    EMPTY_GROUND,
    ZERO_SPACING,
    NEGATIVE_THREAD,
    ALL_NAN,
    EXTREME_LARGE,
    EXTREME_SMALL,
}

/** 宿主显式二态：Ready 参数可用；Degraded 已兜底到安全默认值。 */
sealed interface BlankStage {

    data object Ready : BlankStage

    data object Degraded : BlankStage
}
