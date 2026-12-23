package io.legado.app.core.host.rubspread

/** 覆盖结论类别：Covered 全幅盖住；Partial 单边或双边缺纸；StoneEmpty 碑面为零；Rejected 脏数据。 */
enum class SpreadKind { Covered, Partial, StoneEmpty, Rejected }

/** 一轮覆纸测算结果；messageKey 供文案表回查，suggestion 为给排版层的兜底建议。 */
data class SpreadResult(
    val coveredLines: Int,
    val gapWidth: Int,
    val gapHeight: Int,
    val spareWidth: Int,
    val spareHeight: Int,
    val needsNewPaper: Boolean,
    val kind: SpreadKind,
    val messageKey: String,
    val suggestion: String,
    val nowMs: Long,
)

/** 事件封闭集合：测算覆纸 / 复位。 */
sealed interface RubspreadEvent {
    /** paperWidth 纸幅宽；paperHeight 纸幅高；stoneWidth 碑面宽；stoneHeight 碑面高；lineHeight 碑面单行高。 */
    data class Assess(
        val paperWidth: Int,
        val paperHeight: Int,
        val stoneWidth: Int,
        val stoneHeight: Int,
        val lineHeight: Int,
        val nowMs: Long,
    ) : RubspreadEvent

    /** 复位到空快照；累计统计不清零。 */
    data object Reset : RubspreadEvent
}

/** 处置标记：OK 全幅；PARTIAL 缺边；STONE_EMPTY 碑面为空；REJECTED/FAILED 脏数据。 */
enum class SpreadMark { OK, PARTIAL, STONE_EMPTY, REJECTED, FAILED }

/** 宿主显式四态：Ready 全幅可拓 / Degraded 缺边降级 / Empty 碑面为空 / Failed 非法尺寸。 */
enum class RubspreadStage { Ready, Degraded, Empty, Failed }
