package io.legado.app.core.host.shortcuthint

/**
 * 快捷键提示文案模型。纯 JVM 纯数据，不持有平台类型；
 * 本包独立声明提示快照与事件封闭集合，不引用其他 host 包。
 *
 * 渲染口径：修饰位按 Ctrl → Alt → Shift → Meta 固定顺序展开，
 * 再接键名；段间用分隔符拼接；文案超出长度上限时按上限截断并加省略号。
 */

/**
 * 一次提示渲染的不可变快照（外部只读）。
 *
 * @property code 被渲染的稳定编码。
 * @property modifiers 从编码解出的修饰位掩码。
 * @property keyCode 从编码解出的键码。
 * @property text 拼接后的可读组合键文案。
 * @property segments 修饰位标签与键名的有序段列表。
 * @property truncated 文案是否因超长被截断。
 * @property maxLen 本次渲染允许的文案上限（字符数）。
 */
data class HintState(
    val code: Int,
    val modifiers: Int,
    val keyCode: Int,
    val text: String,
    val segments: List<String>,
    val truncated: Boolean,
    val maxLen: Int,
)

/** 事件封闭集合：壳层把编码换算成事件，迁移规则收口在 [ShortcuthintHost]。 */
sealed interface HintEvent {
    /** 渲染：编码 + 长度上限；nowMs 入参代替系统钟。 */
    data class Render(val code: Int, val maxLen: Int, val nowMs: Long) : HintEvent

    /** 配置段间分隔符；空白分隔符落非法态。 */
    data class Configure(val separator: String) : HintEvent

    /** 复位到初始快照（累计统计不清零）。 */
    data object Reset : HintEvent
}

/** 本包内收口标记：最近一条事件的处置结果。 */
enum class HintMark {
    /** 常规接受并改态。 */
    PLAIN,

    /** 文案被长度上限截断。 */
    TRUNCATED,

    /** 非法入参：负编码 / 上限不足 1 / 负时刻 / 空白分隔符。 */
    INVALID,
}

/**
 * 宿主显式状态。
 *
 * - [Ready] 完成一次未截断的渲染；
 * - [Degraded] 最近一次渲染被截断；
 * - [Empty] 尚无渲染样本；
 * - [Failed] 状态不变量被破坏（非法入参）。
 */
enum class HintStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
