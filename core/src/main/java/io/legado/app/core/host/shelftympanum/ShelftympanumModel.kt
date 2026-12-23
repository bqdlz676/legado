package io.legado.app.core.host.shelftympanum

/**
 * 书架顶部三角区装饰占位纯数据模型（纯 JVM；本包与其他 host 子包互不 import）。
 */

/** 三角区规格：baseCount 底行条数；rows 行数；step 每行向顶端递减条数。 */
data class TympanumSpec(
    val baseCount: Int,
    val rows: Int,
    val step: Int,
)

/** 占位结果：rowCounts 自上而下每行条数；totalSlots 总数；topCount 顶端行；safe 顶端非空。 */
data class TympanumState(
    val rowCounts: List<Int>,
    val totalSlots: Int,
    val topCount: Int,
    val safe: Boolean,
)

/** 事件封闭集合：钳制、越界行号与成形校验规则收口在 [ShelftympanumHost]。 */
sealed interface TympanumEvent {
    /** 设底行占位条数。 */
    data class SetBase(val baseCount: Int) : TympanumEvent

    /** 设三角区行数。 */
    data class SetRows(val rows: Int) : TympanumEvent

    /** 设递减步长。 */
    data class SetStep(val step: Int) : TympanumEvent

    /** 查询指定行占位；行号越界被拒，计 rejected（判据⑤）。 */
    data class ProbeRow(val index: Int) : TympanumEvent

    /** 成形；未设底行被拒。 */
    data object Shape : TympanumEvent

    /** 复位到未设底行态；累计统计不清零。 */
    data object Reset : TympanumEvent
}

/** 收口标记：常规 / 越界钳制 / 被拒 / 非法输入。 */
enum class TympanumMark {
    PLAIN,
    CLAMPED,
    REJECTED,
    INVALID,
}

/** 宿主四态：Ready / Degraded（clamped 或顶端空行）/ Empty（未设底行）/ Failed（判据⑥）。 */
enum class TympanumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
