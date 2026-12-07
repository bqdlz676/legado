package io.legado.app.core.host.reliefdot

/**
 * 凹版压印·点阵模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的状态、事件与处置标记，不引用其他 host 包）。
 *
 * 口径：行列相乘得点总数；点间余量取标准行距减点径；余量小于 2 判需缩点。
 * 负参与行列非正按非法拒收，不用 null 兜底。
 */

/** 判定类别：正常 / 无网格 / 未定点径 / 过密 / 非法。 */
enum class DotKind {
    None,
    NoGrid,
    NoDot,
    Crowded,
    Invalid,
}

/**
 * 点阵只读快照。
 *
 * @property rows 入参原始行数。
 * @property cols 入参原始列数。
 * @property dotDiameter 入参原始点径。
 * @property totalDots 点总数（行×列）。
 * @property gapY 点间纵向余量（标准行距−点径）。
 * @property shrink 是否需缩点（余量 < 2）。
 * @property kind 命中类别。
 * @property copyKey 文案键；正常时为空串。
 * @property suggestion 处置建议；正常时为空串。
 * @property reason 拦截原因；正常通过为空串。
 */
data class DotState(
    val rows: Int,
    val cols: Int,
    val dotDiameter: Int,
    val totalDots: Long,
    val gapY: Int,
    val shrink: Boolean,
    val kind: DotKind,
    val copyKey: String,
    val suggestion: String,
    val reason: String,
)

/** 处置标记：OK 就绪；NO_GRID 行列缺失；NO_DOT 点径为 0；CROWDED 需缩点；INVALID 参数非法。 */
enum class DotMark {
    OK,
    NO_GRID,
    NO_DOT,
    CROWDED,
    INVALID,
}

/**
 * 判定状态机输入事件封闭集合。
 *
 * 视觉层只把「待检点阵落定 / 复位」翻译成这些事件；文案键与建议口径全部收口在
 * [ReliefdotHost]，外部不得就地拼文案。
 */
sealed interface DotEvent {

    /** 检查一组点阵；nowMs 为注入的当前时间戳，不读系统钟。 */
    data class Gauge(
        val rows: Int,
        val cols: Int,
        val dotDiameter: Int,
        val nowMs: Long,
    ) : DotEvent

    /** 复位：回到无判定初始态；累计统计不清零。 */
    data object Reset : DotEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class DotStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
