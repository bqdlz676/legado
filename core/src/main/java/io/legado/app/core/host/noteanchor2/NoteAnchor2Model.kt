package io.legado.app.core.host.noteanchor2

/**
 * 批注锚点区间校验模型（纯 JVM 纯数据，不持有 UI / 平台类型；本包独立声明事件与状态，
 * 不引用其他 host 包）。
 *
 * 消歧说明：目录为 `noteanchor2`（`2` 后缀系同名避撞约定），与既有
 * `core/reading/notes/NoteAnchor`、`core/text/layout/noteref/NoteJump` 中的
 * `NoteAnchor` 数据类分属两层，互不 import；本包领域符号为 `Anchor2*`。
 *
 * 主题：起止偏移反了要纠正、越界要钳位、空区间给 Empty。
 */

/**
 * 校验后的归一区间（不可变，外部只读）。
 *
 * @property start 归一后起始偏移（含）。
 * @property end 归一后结束偏移（含）。
 */
data class Anchor2Span(
    val start: Int,
    val end: Int,
)

/** 宿主显式四态：Ready 常规；Degraded 有纠正或钳位；Empty 空区间；Failed 入参非法或装载失败。 */
enum class Anchor2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/** 最近一次事件处置标记：PLAIN 通过；INVALID 非法支路；DEGRADED 有纠正或钳位收口。 */
enum class Anchor2Mark {
    PLAIN,
    INVALID,
    DEGRADED,
}

/** 锚点校验快照封闭集合（不可变）。 */
sealed interface Anchor2State {

    /** 区间合法且无需纠正、钳位。 */
    data class Ready(
        val span: Anchor2Span,
        val length: Int,
    ) : Anchor2State

    /** 区间被纠正（起止倒置）或钳位（越界），结果仍可用。 */
    data class Degraded(
        val span: Anchor2Span,
        val length: Int,
        val corrected: Boolean,
        val clamped: Boolean,
        val issue: String,
    ) : Anchor2State

    /** 归一后为空区间，携带原因码。 */
    data class Empty(
        val reason: String,
    ) : Anchor2State

    /** 入参非法或装载失败，携带可读原因。 */
    data class Failed(
        val reason: String,
    ) : Anchor2State
}

/** 事件封闭集合：动作只经此进入 [NoteAnchor2Host]。 */
sealed interface Anchor2Event {

    /**
     * 校验一条区间。
     *
     * @param start 原始起始偏移。
     * @param end 原始结束偏移。
     * @param length 正文长度（合法区间上界）。
     * @param nowMs 调用时刻毫秒时间戳，由外部注入，Host 不读系统钟。
     */
    data class Validate(
        val start: Int,
        val end: Int,
        val length: Int,
        val nowMs: Long,
    ) : Anchor2Event

    /** 锚点源缺失 / 无法装载，落 Failed。 */
    data class DataMissing(val reason: String) : Anchor2Event

    /** 复位：清空当前区间，回 Empty。 */
    data object Reset : Anchor2Event
}
