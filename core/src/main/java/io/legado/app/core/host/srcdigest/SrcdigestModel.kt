package io.legado.app.core.host.srcdigest

/** 书源规则原始字段（输入契约；null/空白视为缺失，非法方法进 Failed）。 */
data class SourceRule(
    val name: String?,
    val searchUrl: String?,
    val method: String?,
    val encoding: String?,
)

/** 一条规则的归一摘要；缺失字段留空串并登记进 missing（固定顺序）。 */
data class DigestSummary(
    val name: String,
    val searchUrl: String,
    val method: String,
    val encoding: String,
    val missing: List<String>,
)

/** 摘要只读快照；nowMs 为外部参照时刻，Host 不读系统钟。 */
data class DigestState(val summaries: List<DigestSummary>, val nowMs: Long)

/** 事件封闭集合：摄入规则 / 复位，迁移规则收口在 SrcdigestHost。 */
sealed interface SrcdigestEvent {
    /** 摄入一条规则；字段缺失记 Degraded，非法方法记 Failed。 */
    data class Ingest(val rule: SourceRule, val nowMs: Long) : SrcdigestEvent

    /** 复位到空快照；累计统计不清零。 */
    data object Reset : SrcdigestEvent
}

/** 处置标记：PLAIN 齐整；MISSING 有缺项；REJECTED 失败态挡回；FAILED 非法输入。 */
enum class SrcdigestMark { PLAIN, MISSING, REJECTED, FAILED }

/** 宿主显式四态：Ready / Degraded（有缺项）/ Empty（无规则）/ Failed（非法方法）。 */
enum class SrcdigestStage { Ready, Degraded, Empty, Failed }
