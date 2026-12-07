package io.legado.app.core.host.i18nterm

/** 单条术语对照输入：源术语与本次译文；空源术语在 Host 侧判 Failed。 */
data class TermEntry(val source: String, val translation: String)

/** 单个术语的不一致结论：同一源术语出现的多种译文形态。 */
data class TermConflict(val source: String, val variants: List<String>, val count: Int)

/** 一致性检查只读快照；conflicts 为空即一致或空档。 */
data class TermState(
    val conflicts: List<TermConflict>,
    val totalEntries: Int,
    val nowMs: Long,
)

/** 事件封闭集合：批量一致性检查 / 复位，术语规则收口在 I18ntermHost。 */
sealed interface I18ntermEvent {
    /** 检查一组术语对照是否存在同术语多译。 */
    data class Check(val entries: List<TermEntry>, val nowMs: Long) : I18ntermEvent

    /** 复位到空快照；累计统计不清零。 */
    data object Reset : I18ntermEvent
}

/** 宿主显式四态：Ready（全部一致）/ Degraded（存在不一致）/ Empty（无条目）/ Failed（非法条目）。 */
enum class TermStage { Ready, Degraded, Empty, Failed }
