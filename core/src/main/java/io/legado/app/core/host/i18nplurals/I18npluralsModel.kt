package io.legado.app.core.host.i18nplurals

/** 单条复数判定输入：数量、语种模板档集合；负值在 Host 侧判 Failed。 */
data class PluralRequest(
    val count: Long,
    val language: String,
    val templates: Map<String, String>,
)

/** 单次判定结论：命中档位、占位符替换后的成文串。 */
data class PluralEntry(
    val count: Long,
    val language: String,
    val category: String,
    val text: String,
    val fallback: Boolean,
)

/** 复数只读快照；entry 为空档时取 [EMPTY_ENTRY]，不使用 null 兜底。 */
data class PluralState(
    val entry: PluralEntry,
    val nowMs: Long,
) {
    companion object {
        /** 空档哨兵：全零空串，供 Empty/Failed 态占位。 */
        val EMPTY_ENTRY: PluralEntry = PluralEntry(0L, "", "", "", false)
    }
}

/** 事件封闭集合：批量选档 / 复位，复数规则收口在 I18npluralsHost。 */
sealed interface I18npluralsEvent {
    /** 按数量与语种选档并做占位符替换。 */
    data class Resolve(val request: PluralRequest, val nowMs: Long) : I18npluralsEvent

    /** 复位到空快照；累计统计不清零。 */
    data object Reset : I18npluralsEvent
}

/** 处置标记：PLAIN 命中本档；FALLBACK 落到 OTHER 兜底；FAILED 脏数据挡回。 */
enum class PluralMark { PLAIN, FALLBACK, FAILED }

/** 宿主显式四态：Ready / Degraded（兜底档）/ Empty（无模板）/ Failed（非法输入）。 */
enum class PluralStage { Ready, Degraded, Empty, Failed }

/** 复数档位常量：ZERO / ONE / FEW / MANY / OTHER。 */
object PluralCategory {
    const val ZERO = "zero"
    const val ONE = "one"
    const val FEW = "few"
    const val MANY = "many"
    const val OTHER = "other"
}
