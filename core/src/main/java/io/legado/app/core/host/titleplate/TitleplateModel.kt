package io.legado.app.core.host.titleplate

/**
 * 卷首题牌纯数据模型（为什么这样做：把竖排题签的标题、字距、分列与溢出判定收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，三包互不 import）。
 */

/**
 * 题牌规格（不可变，外部只读）。
 *
 * @property title 题签文字；空白时题牌不可用，计 rejected（判据①）。
 * @property charSpacing 字距，dp，钳到 [0, 8]，越界计 clamped（判据②）。
 */
data class PlateSpec(
    val title: String,
    val charSpacing: Float,
)

/**
 * 题牌状态快照（不可变，外部只读）。
 *
 * @property spec 当前题牌规格；无题时 title 为空串。
 * @property columns 分列数 = ceil(title.length / 8)，恒在 [1, 8]（判据③）。
 * @property overflow columns > 4 时为 true，版心放不下（判据④）。
 */
data class PlateState(
    val spec: PlateSpec,
    val columns: Int,
    val overflow: Boolean,
)

/** 事件封闭集合：题牌侧发动作，分列 / 溢出 / 字距钳制规则收口在 [TitleplateHost]。 */
sealed interface TitleplateEvent {

    /** 设标题；空白被拒计 rejected；改标题后字距保留计 kept（判据①⑤）。 */
    data class SetTitle(val title: String) : TitleplateEvent

    /** 设字距；钳到 [0, 8] dp，越界计 clamped（判据②）。 */
    data class SetSpacing(val spacing: Float) : TitleplateEvent

    /** 复位到无题态；累计统计不清零。 */
    data object Reset : TitleplateEvent
}

/** 本包内收口标记：常规接受 / 无题拒入 / 字距钳制 / 溢出 / 换题保字距。 */
enum class TitleplateMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 标题空白，题牌不可用，动作被拒。 */
    REJECTED,

    /** 字距越界被钳回 [0, 8]。 */
    CLAMPED,

    /** 分列超过 4，版心放不下。 */
    OVERFLOW,

    /** 换题后原字距保留。 */
    KEPT,
}

/** 宿主四态：Ready / Degraded（有 clamped / overflow）/ Empty（无题）/ Failed。 */
enum class TitleplateStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
