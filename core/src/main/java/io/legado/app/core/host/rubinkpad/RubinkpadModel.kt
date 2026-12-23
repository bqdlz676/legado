package io.legado.app.core.host.rubinkpad

/** 排布结论类别：Even 步长与直径相切；Overlap 步长小于直径压叠；Gap 步长大于直径露白；LineEmpty 无行可拍。 */
enum class PadKind { Even, Overlap, Gap, LineEmpty, Rejected }

/** 一轮拓包排布结果；messageKey 供文案表回查，suggestion 为给排版层的兜底建议。 */
data class PadResult(
    val padDiameter: Int,
    val stepLength: Int,
    val tapsPerRow: Int,
    val totalTaps: Int,
    val isOverlap: Boolean,
    val isGap: Boolean,
    val kind: PadKind,
    val messageKey: String,
    val suggestion: String,
    val nowMs: Long,
)

/** 事件封闭集合：测算排布 / 复位。 */
sealed interface RubinkpadEvent {
    /** padDiameter 拓包直径；stepLength 移动步长；rowWidth 碑面单行宽；lineCount 待拓行数。 */
    data class Assess(
        val padDiameter: Int,
        val stepLength: Int,
        val rowWidth: Int,
        val lineCount: Int,
        val nowMs: Long,
    ) : RubinkpadEvent

    /** 复位到空快照；累计统计不清零。 */
    data object Reset : RubinkpadEvent
}

/** 处置标记：OK 相切；OVERLAP 压叠；GAP 露白；LINE_EMPTY 无行；REJECTED/FAILED 脏数据。 */
enum class PadMark { OK, OVERLAP, GAP, LINE_EMPTY, REJECTED, FAILED }

/** 宿主显式四态：Ready 排布均匀 / Degraded 压叠或露白 / Empty 无行可拍 / Failed 非法尺寸。 */
enum class RubinkpadStage { Ready, Degraded, Empty, Failed }
