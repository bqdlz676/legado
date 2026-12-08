package io.legado.app.core.host.creaseblank

/** 折痕空态包：纯 JVM 纯数据，本包独立声明记录、事件与四态，不引用其他 host 包。 */

/** 空态种类，取值固定，不许扩展成自由字符串。 */
enum class BlankKind {
    /** 画布上没有折痕。 */
    NONE_CREASE,

    /** 有条目但强度为 0。 */
    ZERO_STRENGTH,

    /** 画布尺寸过小，布不下折痕。 */
    TOO_SMALL,

    /** 有折痕且强度有效，不该显示空态。 */
    NONE_BLANK,
}

/**
 * 空态装配结果（全部整数与固定键，禁 null）。
 *
 * @property kind 空态种类。
 * @property textKey 文案键，壳层翻译为标题正文。
 * @property adviceKey 建议动作键，壳层翻译为下一步按钮。
 * @property retryable 是否允许用户退回重试。
 */
data class BlankReport(
    val kind: BlankKind,
    val textKey: String,
    val adviceKey: String,
    val retryable: Boolean,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [CreaseblankHost]。 */
sealed interface BlankEvent {
    /** 检查一次折痕空态；非法入参落 Failed。 */
    data class Inspect(
        val hasCrease: Boolean,
        val strength: Int,
        val width: Int,
        val height: Int,
    ) : BlankEvent

    /** 复位：清空装配结果（累计统计不清零）。 */
    data object Reset : BlankEvent
}

/** 本包内收口标记：BLANK_NONE 无折痕；BLANK_ZERO 强度为零；BLANK_SMALL 画布过小；INCONSISTENT 状态自相矛盾；READY 非空态；INVALID 参数非法。 */
enum class BlankMark {
    BLANK_NONE,
    BLANK_ZERO,
    BLANK_SMALL,
    INCONSISTENT,
    READY,
    INVALID,
}

/**
 * 宿主显式四态：[Ready] 装配出有效折痕；[Degraded] 输入自相矛盾；[Empty] 命中空态；[Failed] 入参非法。
 */
sealed interface BlankStage {

    data object Ready : BlankStage

    data object Degraded : BlankStage

    data object Empty : BlankStage

    data object Failed : BlankStage
}
