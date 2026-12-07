package io.legado.app.core.host.brocadejoin

// 接缝对齐模型：相邻单元接缝与线宽推接缝是否对齐、错缝数与建议偏移，纯 JVM 纯整数。

/** 接缝归因：READY 对齐；EMPTY_SEAM 双缝为空；MISALIGNED 错缝；BROKEN 脱开；INVALID 入参非法。 */
enum class JoinReason {
    READY,
    EMPTY_SEAM,
    MISALIGNED,
    BROKEN,
    INVALID,
}

/** 接缝对齐结论（全部整数，禁 null 兜底）。 */
data class JoinResolution(
    val reason: JoinReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val seamA: Int,
    val seamB: Int,
    val lineW: Int,
    val diff: Int,
    val aligned: Boolean,
    val mismatchCount: Int,
    val suggestedOffset: Int,
)

/** 事件封闭集合：壳层发动作，接缝规则收口在 [BrocadejoinHost]。 */
sealed interface JoinEvent {

    /** 按两条接缝坐标与线宽判对齐；负值或线宽为零落 Failed，双缝为零落 Empty。 */
    data class Inspect(
        val seamA: Int,
        val seamB: Int,
        val lineW: Int,
        val nowMs: Long,
    ) : JoinEvent

    /** 复位：清空接缝结论（累计统计不清零）。 */
    data object Reset : JoinEvent
}

/** 收口标记：READY 对齐；EMPTY_SEAM 双缝为空；MISALIGNED 错缝；BROKEN 脱开；INVALID 入参非法。 */
enum class JoinMark {
    READY,
    EMPTY_SEAM,
    MISALIGNED,
    BROKEN,
    INVALID,
}

/** 宿主显式四态：Ready 对齐；Degraded 错缝；Empty 双缝为空；Failed 脱开或入参非法。 */
sealed interface JoinStage {

    data object Ready : JoinStage

    data object Degraded : JoinStage

    data object Empty : JoinStage

    data object Failed : JoinStage
}
