package io.legado.app.core.host.markbatch

/**
 * 书签批量操作状态机模型（目录面板 · 批量勾选 / 删除 / 导出 / 改标）。
 * 纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明自己的条目与动作集合，
 * 不引用其他 host 包。
 */

/** 批注为空时导出行写入的占位符（为什么：导出纯文本不能留空段，占位符保证段数稳定）。 */
const val NOTE_PLACEHOLDER: String = "（无批注）"

/**
 * 批量候选条目：一段被圈选的书签字。
 *
 * @property bookId 所属书籍唯一标识。
 * @property chapterIndex 所在章节全量下标。
 * @property start 章内起始偏移（含）。
 * @property end 章内结束偏移（含）。
 * @property note 批注；空串视为无注，导出时落 [NOTE_PLACEHOLDER]。
 */
data class BatchItem(
    val bookId: String,
    val chapterIndex: Int,
    val start: Int,
    val end: Int,
    val note: String,
)

/**
 * 批量动作封闭集合：视觉侧发动作，迁移规则收口在 [MarkBatchHost]。
 */
sealed interface BatchOp {

    /** 全选当前已装载条目。 */
    data object SelectAll : BatchOp

    /** 清空勾选，不动条目集合。 */
    data object ClearSelection : BatchOp

    /** 翻转单条勾选；key 不存在为无效动作。 */
    data class Toggle(val key: String) : BatchOp

    /** 删除当前已勾选项；空选返回空表，不抛。 */
    data object DeleteSelected : BatchOp

    /** 导出全量条目为文本行。 */
    data object Export : BatchOp

    /** 对已勾选项批量改标；tag 为空白时记 0、不变更。 */
    data class Retag(val tag: String) : BatchOp
}

/**
 * 拼条目去重键：`bookId#chapterIndex#start#end`（为什么：同一书内同章同区间
 * 即同一条书签，批注差异不参与键，重复装载只保留先到者）。
 */
fun keyOf(item: BatchItem): String =
    item.bookId + "#" + item.chapterIndex + "#" + item.start + "#" + item.end
