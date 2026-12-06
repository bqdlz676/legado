package io.legado.app.core.tagboard.column

/**
 * 栏内一条上栏条目：标签归一后与时刻随结论回传；栏内排序由 [BoardColumner] 完成。
 *
 * @param originalIndex 原始序列下标，与 [BoardItem.originalIndex] 对齐
 * @param tag 归一后栏目标签；占位栏不出现在条目里
 * @param atMs 条目时刻毫秒戳，栏内倒序的主键
 */
data class ColumnEntry(
    val originalIndex: Int,
    val tag: String,
    val atMs: Long,
)

/**
 * 看板一栏：[entries] 栏内条目按时刻倒序、并列按下标升序；[placeholder] 为 `true`
 * 表示该栏是上游要求保留但当前无条目的空栏，条目为空列表，栏位不消失。
 *
 * @param tag 栏目标签（归一后）
 * @param entries 栏内条目；占位栏恒为空列表
 * @param placeholder `true` 为占位空栏；`false` 为有真实条目的栏
 */
data class BoardColumn(
    val tag: String,
    val entries: List<ColumnEntry>,
    val placeholder: Boolean,
)

/**
 * 空白剔除留痕：原始下标 + 原文（可能为 `null`），供上游核对是哪一条脏数据被跳过。
 *
 * 〔DUP 说明〕简单名 `BlankDropped` 在 tree / column / heat 三包内各自声明，靠 FQN
 * 隔离，包间互不 import；详见批单 §DUP。
 */
data class BlankDropped(
    val originalIndex: Int,
    val rawTag: String?,
)

/**
 * 分栏留痕汇总：空白剔除、占位空栏、超上限被裁掉的栏名逐条可回源；成功态必带本对象，
 * 字段为 0 或空列表表示该类未发生。
 *
 * 〔DUP 说明〕简单名 `Trace` 在 tree / column / heat 三包内各自声明，靠 FQN 隔离，
 * 包间互不 import；详见批单 §DUP。
 */
data class Trace(
    /** 折叠后为空白、未占位的原始条目清单。 */
    val droppedBlanks: List<BlankDropped>,

    /** 占位空栏标签序列（按上游要求次序，去重保序）。 */
    val placeholderTags: List<String>,

    /** 超过栏数上限被裁掉的栏名序列（首见序）。 */
    val cappedTags: List<String>,
)

/**
 * 分栏结论（sealed 两态；调用方按态分支，不允许把任一态读成 `null` 或空列表兜底）。
 */
sealed interface BoardOutcome {

    /**
     * 成栏态：至少有真实条目，或上游要求保留的占位栏非空。栏序为真实栏首见序在前、
     * 占位栏按要求次序在后；栏数受上限钳制，超上限栏名记入 [Trace.cappedTags]。
     */
    data class Boarded(
        val columns: List<BoardColumn>,
        val trace: Trace,
    ) : BoardOutcome

    /**
     * 空态：入参序列为空，或剔除空白后无存活条目且无占位要求。带原因与空白留痕
     * 交上层提示，不返回空栏列表让展示层自行猜。
     */
    data class Empty(
        val reason: String,
        val droppedBlanks: List<BlankDropped>,
    ) : BoardOutcome
}
