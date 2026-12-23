package io.legado.app.core.host.bookcovermosaic

/**
 * 封面马赛克状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；
 * 本包独立声明自己的格子、快照、事件、标记与三态枚举，不引用另外两个宿主包。
 */

/**
 * 单枚封面格子（不可变）。
 *
 * @property id 格子稳定标识，同权重排序时按字典序兜底，保证输出确定性。
 * @property coverPath 封面图路径；null 或空白表示缺封面，外层渲染占位块，格子仍占位不塌陷。
 * @property weight 展示权重；≤0 由 Host 归一为 1.0 并记 invalid。
 */
data class CoverCell(
    val id: String,
    val coverPath: String?,
    val weight: Float,
)

/**
 * 马赛克当前快照（不可变，外部只读）。
 *
 * @property cells 已排定的格子序列：weight 降序，同 weight 按 id 字典序；缺封面格子仍在列。
 * @property columns 当前有效列数，合法区间 [2, 6]，非法输入回落默认 3。
 * @property gapDp 格子间距（dp），钳制在 [0, 16]。
 */
data class MosaicState(
    val cells: List<CoverCell>,
    val columns: Int,
    val gapDp: Float,
)

/** 马赛克链封闭事件集合：视觉侧发动作，收口规则落在 [BookCoverMosaicHost]。 */
sealed interface MosaicEvent {

    /** 下发一批格子；逐条归一权重、标记占位块后稳定排序。 */
    data class DataReady(val cells: List<CoverCell>) : MosaicEvent

    /** 目录封面数据整体缺失；进入 Failed 态，reason 供外层展示兜底文案。 */
    data class DataMissing(val reason: String) : MosaicEvent

    /** 设置列数；只接受 2..6，其余回落 3 计 invalid。 */
    data class SetColumns(val n: Int) : MosaicEvent

    /** 设置间距；钳到 [0, 16]，越界计 clamped。 */
    data class SetGap(val g: Float) : MosaicEvent

    /** 回到初始空快照；累计统计保留不清零。 */
    data object Reset : MosaicEvent
}

/**
 * 本包内收口标记。
 * [PLAIN] 常规更新；
 * [INVALID] 非法列数或非正权重被归一；
 * [CLAMPED] 间距越界被钳制；
 * [PLACEHOLDER] 缺封面格子以占位块保留；
 * [FAILED] 数据整体缺失进入失败态。
 */
enum class MosaicMark {
    PLAIN,
    INVALID,
    CLAMPED,
    PLACEHOLDER,
    FAILED,
}

/** 宿主三态：[Ready] 就绪；[Degraded] 出现过 invalid/clamped/placeholder；[Empty] 无格子；[Failed] 数据缺失。 */
enum class MosaicStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
