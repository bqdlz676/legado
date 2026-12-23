package io.legado.app.core.host.backupprogress

/** 恢复进度映射模型：纯 JVM 纯数据，序号与百分比均为整数，不引平台类型。 */

/** 待恢复条目；name 为当前项展示名。 */
data class ProgressItem(
    val id: String,
    val name: String,
)

/** 进度快照：当前序号、条目总数、整数百分比、当前项名、是否已完成。 */
data class ProgressSnapshot(
    val index: Int,
    val total: Int,
    val percent: Int,
    val currentName: String,
    val done: Boolean,
)

/** 宿主四态：Ready 映射就绪；Degraded 序号越界已钳位；Empty 无源；Failed 总数非法。 */
sealed interface ProgressStage {

    data object Ready : ProgressStage

    data object Degraded : ProgressStage

    data object Empty : ProgressStage

    data object Failed : ProgressStage
}

/** 判定标记：Ok 正常；Degraded 越界钳位；EmptySource 无源；InvalidTotal 总数非正；OutOfRange 序号越界。 */
enum class ProgressMark {

    Ok,
    Degraded,
    EmptySource,
    InvalidTotal,
    OutOfRange,
}

/** 状态机输入事件封闭集合；nowMs 为推进时刻入参，宿主不自取时钟。 */
sealed interface ProgressEvent {

    /** 装载待恢复条目，序号归零。 */
    data class Load(
        val items: List<ProgressItem>,
    ) : ProgressEvent

    /** 按步长推进序号；step 为整数，可负向回退。 */
    data class Advance(
        val step: Int,
        val nowMs: Long,
    ) : ProgressEvent

    /** 直接定位到指定序号；越界钳位。 */
    data class Seek(
        val index: Int,
        val nowMs: Long,
    ) : ProgressEvent

    /** 复位：清空条目与快照。 */
    data object Reset : ProgressEvent
}

/** 进度回执：当前快照 + 判定标记 + 可读原因；无原因给空串。 */
data class ProgressResult(
    val snapshot: ProgressSnapshot,
    val mark: ProgressMark,
    val reason: String,
)
