package io.legado.app.core.host.restoreprogress

/**
 * 恢复进度状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的标记与状态枚举，不引用 readrestore / readprogress 两包（siblingFree）。
 */

/**
 * 恢复步骤五态，顺序严格单调：SCAN → VALIDATE → EXTRACT → APPLY → VERIFY。
 * 不存在跳步事件；[RestoreProgressHost] 每次 [RestoreProgressEvent.StepDone] 只推进一格。
 */
enum class RestoreStep {
    SCAN,
    VALIDATE,
    EXTRACT,
    APPLY,
    VERIFY,
}

/**
 * 恢复状态快照（不可变，外部只读）。
 *
 * @property step 当前步骤；失败时停在出错步骤，不回退。
 * @property percent 当前进度，恒 ∈ [0,1]，单调不减（判据②④）。
 * @property failure 失败原因；null 表示当前无未处理失败。
 * @property retries 已重试次数；≥3 后再试被拒计 exhausted（判据③）。
 */
data class RestoreState(
    val step: RestoreStep,
    val percent: Float,
    val failure: String?,
    val retries: Int,
)

/** 事件封闭集合：上层发动作，迁移规则收口在 [RestoreProgressHost]。 */
sealed interface RestoreProgressEvent {
    /** 开工：回到 SCAN，进度 / 失败 / 重试全清。 */
    data object Begin : RestoreProgressEvent

    /** 完成当前步骤，推进到下一步；VERIFY 完成即收口。 */
    data object StepDone : RestoreProgressEvent

    /** 设置进度；越界钳到 [0,1]，回退被拒（判据②）。 */
    data class SetPercent(val v: Float) : RestoreProgressEvent

    /** 记录失败原因，停在当前步骤。 */
    data class Fail(val reason: String) : RestoreProgressEvent

    /** 重试：次数 +1；≥3 后拒绝再试（判据③）；不清进度（判据④）。 */
    data object Retry : RestoreProgressEvent

    /** 全清复位：回 SCAN，percent=0，failure=null，retries=0（判据⑤）。 */
    data object Reset : RestoreProgressEvent
}

/**
 * 本包内收口标记。
 * [PLAIN] 常规；[REJECTED] 进度回退 / 失败未处理时推进被拒；[CLAMPED] 进度越界被钳；
 * [EXHAUSTED] 重试达上限再试被拒；[FINISHED] VERIFY 完成进收口态。
 */
enum class RestoreProgressMark {
    PLAIN,
    REJECTED,
    CLAMPED,
    EXHAUSTED,
    FINISHED,
}
