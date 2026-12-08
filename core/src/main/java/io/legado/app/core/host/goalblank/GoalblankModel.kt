package io.legado.app.core.host.goalblank

/** 空态识别模型：纯 JVM 判定三种空态，给文案键与建议默认目标值。 */

/** 空态类别：目标为零 / 全零周 / 首次使用 / 非空态。 */
enum class BlankKind {

    GoalZero,
    WeekAllZero,
    FirstUse,
    None,
}

/**
 * 探测输入。
 *
 * @param goalWords 当日目标字数；约定非负
 * @param weekAmounts 近七日读取量列表；约定非负
 * @param hasAnyRecord 是否存在历史阅读记录
 * @param nowMs 调用方给定的时间基准，宿主不自取时钟
 */
data class BlankProbe(
    val goalWords: Int,
    val weekAmounts: List<Int>,
    val hasAnyRecord: Boolean,
    val nowMs: Long,
)

/**
 * 空态只读快照。
 *
 * @param kind 识别出的空态类别；None 表示非空态
 * @param copyKey 文案键；非空态为空串
 * @param suggestedGoal 建议填入的默认目标值；非空态为 0
 * @param blank 是否落入三种空态之一
 */
data class BlankState(
    val kind: BlankKind,
    val copyKey: String,
    val suggestedGoal: Int,
    val blank: Boolean,
)

/** 宿主四态：Ready 非空态就绪；Degraded 信号自相矛盾；Empty 命中空态；Failed 全非法。 */
sealed interface BlankStage {

    data object Ready : BlankStage

    /** 预留，尚未接线：信号矛盾当前经 BlankMark.Degraded 标记表达，stage 仍落 Empty，未置本态。 */
    data object Degraded : BlankStage

    data object Empty : BlankStage

    data object Failed : BlankStage
}

/** 判定标记：Ok 干净；Degraded 信号矛盾；Invalid 含负数；EmptySource 命中空态。 */
enum class BlankMark {

    Ok,
    Degraded,
    Invalid,
    EmptySource,
}

/** 事件封闭集合。 */
sealed interface BlankEvent {

    /** 提交一次空态探测。 */
    data class Probe(
        val probe: BlankProbe,
    ) : BlankEvent

    /** 复位：回到基线空态；累计统计不清零。 */
    data object Reset : BlankEvent
}

/** 回执：快照 + 标记 + 可读原因；正常通过原因给空串，无 null 兜底。 */
data class BlankResult(
    val state: BlankState,
    val mark: BlankMark,
    val reason: String,
)

/** 文案键常量：视觉层按键取本地化文案，测试按键断言。 */
object BlankCopyKeys {

    /** 首次使用。 */
    const val FirstUse: String = "goal.blank.first_use"

    /** 当日目标为零。 */
    const val GoalZero: String = "goal.blank.goal_zero"

    /** 近七日全零。 */
    const val WeekAllZero: String = "goal.blank.week_all_zero"
}
