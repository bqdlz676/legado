package io.legado.app.core.host.flattenblank

/**
 * 熨平空态分类（sealed 枚举式，不用 null 兜底）。
 * TempZero：温度为 0；PagesZero：页数为 0；PressureIllegal：压力非法；None：非空态。
 */
sealed interface FlattenBlankKind {
    object TempZero : FlattenBlankKind
    object PagesZero : FlattenBlankKind
    object PressureIllegal : FlattenBlankKind
    object None : FlattenBlankKind
}

/**
 * 空态判定四态。
 * Ready：非空且参数齐整；Degraded：保留态位（本单不产生，预留扩展）；
 * Empty：命中温度为 0 或页数为 0；Failed：压力或其他入参非法。
 */
sealed interface FlattenBlankState {
    object Ready : FlattenBlankState
    object Degraded : FlattenBlankState
    object Empty : FlattenBlankState
    object Failed : FlattenBlankState
}

/**
 * 空态判定结果：文案键交给 i18n 层取词，suggestion 为兜底建议文案。
 * temperature：实测温度；pages：页数；pressure：实测压力。
 */
data class FlattenBlankModel(
    val kind: FlattenBlankKind,
    val messageKey: String,
    val hintKey: String,
    val suggestion: String,
    val temperature: Int,
    val pages: Int,
    val pressure: Int,
    val state: FlattenBlankState,
)
