package io.legado.app.core.host.flattenheat

/**
 * 纸性分类（sealed 枚举式，不用 null 兜底）。
 * Xuan：宣纸，纤维娇嫩耐热最低；Plain：普通胶版纸；Thick：厚纸；Coated：铜版纸，表面致密耐热最高。
 */
sealed interface FlattenHeatPaper {
    object Xuan : FlattenHeatPaper
    object Plain : FlattenHeatPaper
    object Thick : FlattenHeatPaper
    object Coated : FlattenHeatPaper
}

/**
 * 熨烫温度四态。
 * Ready：温度在纸性安全上限以内；Degraded：超过纸性安全上限；Empty：尚未加温（温度为 0）；Failed：入参越界。
 */
sealed interface FlattenHeatState {
    object Ready : FlattenHeatState
    object Degraded : FlattenHeatState
    object Empty : FlattenHeatState
    object Failed : FlattenHeatState
}

/**
 * 熨烫温度判定结果（纯整数；无平台依赖）。
 * temperature：实测温度；paper：纸性；safeUpper：该纸性安全上限；
 * scorched：是否焦黄（温度严格大于 800）；suggested：建议温度；state：四态之一。
 */
data class FlattenHeatModel(
    val temperature: Int,
    val paper: FlattenHeatPaper,
    val safeUpper: Int,
    val scorched: Boolean,
    val suggested: Int,
    val state: FlattenHeatState,
)
