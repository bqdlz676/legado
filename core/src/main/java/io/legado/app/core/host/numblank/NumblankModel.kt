package io.legado.app.core.host.numblank

/**
 * 编号空态模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的状态、事件与处置标记，不引用其他 host 包）。
 *
 * 口径：编号为空、位数为 0、字号非法三种空态分别给出文案键与处置建议；
 * 负数字数按非法拒收，不用 null 兜底，编号空缺用哨兵常量表达。
 */

/** 空态类别：无空态 / 编号为空 / 位数为 0 / 字号非法。 */
enum class BlankKind {

    None,
    NumberEmpty,
    DigitZero,
    SizeInvalid,
}

/**
 * 空态只读快照。
 *
 * @property numberRaw 入参原始编号；空缺时为 [EMPTY_NUMBER] 哨兵。
 * @property digitCount 入参原始位数。
 * @property fontSize 入参原始字号。
 * @property kind 命中的空态类别。
 * @property copyKey 文案键；无空态时为空串。
 * @property suggestion 处置建议；无空态时为空串。
 * @property reason 拦截原因；正常通过为空串。
 */
data class BlankState(
    val numberRaw: Int,
    val digitCount: Int,
    val fontSize: Int,
    val kind: BlankKind,
    val copyKey: String,
    val suggestion: String,
    val reason: String,
)

/** 处置标记：OK 无空态；NUMBER_EMPTY 编号为空；DIGIT_ZERO 位数为 0；SIZE_INVALID 字号非法；INVALID 字数负数非法。 */
enum class BlankMark {

    OK,
    NUMBER_EMPTY,
    DIGIT_ZERO,
    SIZE_INVALID,
    INVALID,
}

/**
 * 空态判定状态机输入事件封闭集合。
 *
 * 视觉层只把「待检编号落定 / 复位」翻译成这些事件；文案键与建议口径全部收口在
 * [NumblankHost]，外部不得就地拼文案。
 */
sealed interface BlankEvent {

    /** 检查一条编号登记；nowMs 为注入的当前时间戳，不读系统钟。 */
    data class Inspect(
        val number: Int,
        val digitCount: Int,
        val fontSize: Int,
        val nowMs: Long,
    ) : BlankEvent

    /** 复位：回到无判定初始态；累计统计不清零。 */
    data object Reset : BlankEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class BlankStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
