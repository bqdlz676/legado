package io.legado.app.core.host.heatblank

/**
 * 空态分类。
 * None：非空态；NoData：一条记录都没有；AllZero：有记录但全为零；TargetZero：目标字数为 0。
 */
sealed interface HeatBlankKind {
    object None : HeatBlankKind
    object NoData : HeatBlankKind
    object AllZero : HeatBlankKind
    object TargetZero : HeatBlankKind
}

/**
 * 空态判定四态。
 * Ready：非空且无空白日；Degraded：非空但混有空白日；Empty：命中三种空态之一；Failed：入参非法。
 */
sealed interface HeatBlankState {
    object Ready : HeatBlankState
    object Degraded : HeatBlankState
    object Empty : HeatBlankState
    object Failed : HeatBlankState
}

/**
 * 空态判定结果：文案键交给 i18n 层取词，suggestion 为兜底建议文案。
 * entryCount：记录条数；zeroCount：其中字数为 0 的条数；target：当日目标字数。
 */
data class HeatBlankModel(
    val kind: HeatBlankKind,
    val messageKey: String,
    val hintKey: String,
    val suggestion: String,
    val entryCount: Int,
    val zeroCount: Int,
    val target: Int,
    val state: HeatBlankState,
)
