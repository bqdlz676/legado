package io.legado.app.core.host.flattenpress

/**
 * 熨平施压四态。
 * Ready：压力与页数匹配；Degraded：页多压小需加压；Empty：尚未施压（压力为 0）；Failed：入参越界。
 */
sealed interface FlattenPressState {
    object Ready : FlattenPressState
    object Degraded : FlattenPressState
    object Empty : FlattenPressState
    object Failed : FlattenPressState
}

/**
 * 施压判定结果（纯整数；除法先判零）。
 * pressure：总压力；pages：页数；perPage：每页受压；needMore：是否需加压；
 * suggested：建议压力；state：四态之一。
 */
data class FlattenPressModel(
    val pressure: Int,
    val pages: Int,
    val perPage: Int,
    val needMore: Boolean,
    val suggested: Int,
    val state: FlattenPressState,
)
