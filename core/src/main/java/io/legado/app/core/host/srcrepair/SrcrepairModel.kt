package io.legado.app.core.host.srcrepair

/** 待修补规则草稿（输入契约）；名称透传，地址补协议头，选择器去空去重。 */
data class RepairDraft(
    val name: String,
    val searchUrl: String,
    val selectors: List<String>,
)

/** 修补类别：去空选择器 / 补协议头 / 去重字段 / 不可自动修。 */
enum class RepairKind { DROP_EMPTY, ADD_PROTOCOL, DEDUP_FIELD, UNFIXABLE }

/** 单条修补建议；去空类 after 为空串。 */
data class RepairItem(
    val kind: RepairKind,
    val target: String,
    val before: String,
    val after: String,
    val note: String,
)

/** 清理后的规则草稿；不可自动修项按原位保留。 */
data class RepairedDraft(
    val name: String,
    val searchUrl: String,
    val selectors: List<String>,
)

/** 修补只读快照；items 为空表即草稿无问题。 */
data class RepairState(
    val items: List<RepairItem>,
    val cleaned: RepairedDraft,
    val nowMs: Long,
)

/** 事件封闭集合：修补草稿 / 复位，修补规则收口在 SrcrepairHost。 */
sealed interface SrcrepairEvent {
    /** 对一份草稿给最小可自动修改动；无问题返回空建议。 */
    data class Repair(val draft: RepairDraft, val nowMs: Long) : SrcrepairEvent

    /** 复位到空快照；累计统计不清零。 */
    data object Reset : SrcrepairEvent
}

/** 处置标记：CLEAN 无问题；REPAIRED 已自动修；UNFIXABLE 含不可修项；REJECTED 挡回；FAILED 脏输入。 */
enum class SrcrepairMark { CLEAN, REPAIRED, UNFIXABLE, REJECTED, FAILED }

/** 宿主显式四态：Ready（已修好）/ Degraded（含不可修项）/ Empty（无问题）/ Failed（脏输入）。 */
enum class SrcrepairStage { Ready, Degraded, Empty, Failed }
