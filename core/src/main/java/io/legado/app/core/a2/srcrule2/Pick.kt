package io.legado.app.core.a2.srcrule2

/** 取值模式：首个非空即止，或候选列表全量收集。 */
enum class PickMode {

    /** 首个非空候选即返回，后续候选不再看。 */
    FIRST_NON_EMPTY,

    /** 全部非空候选都保留，交上层并列展示或二次筛选。 */
    ALL,
}

/**
 * 取值回执。
 *
 * @param values 命中的候选值；全空时为空列表
 * @param emptyHit 候选全部为空白（含空列表）的标记；上层据此走空集口径，不拆空串
 */
data class PickResult(
    val values: List<String>,
    val emptyHit: Boolean,
)

/**
 * 候选块取值器。
 *
 * 为什么空白与空串同口径判空：规则链路里 `""`、`"  "`、`"\t"` 都选不出可见内容，
 * 若只判空串，纯空白候选会混进结果把上层展示撑出空白块；统一 isBlank 收口。
 */
object Picker {

    /**
     * 按模式从候选列表取值。
     *
     * @param candidates 上游各支路抽出的候选块；null 不进本层，由调用方先归一
     * @param mode 取值模式；全空时两种模式都标 emptyHit，不返回空壳有效值
     */
    fun pick(candidates: List<String>, mode: PickMode): PickResult {
        val nonBlank = candidates.filter { it.isNotBlank() }
        if (nonBlank.isEmpty()) {
            return PickResult(emptyList(), emptyHit = true)
        }
        return when (mode) {
            PickMode.FIRST_NON_EMPTY -> PickResult(listOf(nonBlank.first()), emptyHit = false)
            PickMode.ALL -> PickResult(nonBlank, emptyHit = false)
        }
    }
}
