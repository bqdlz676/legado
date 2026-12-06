package io.legado.app.core.notes.model

/**
 * 一条笔记记录：种类 + 原文定位 + 批注文本 + 创建时刻。
 *
 * @property kind 笔记四类，见 [NoteKind]。
 * @property span 原文定位片段，见 [NoteSpan]。
 * @property note 批注文本；纯划线圈注可为 null，纯空白串按无批注处理。
 * @property createdAt 创建时刻（epoch 毫秒，入参长整型；本层不读系统时钟）。
 */
data class NoteEntry(
    val kind: NoteKind,
    val span: NoteSpan,
    val note: String? = null,
    val createdAt: Long,
) {

    /** 是否带批注：null 与纯空白都算无批注，避免一串空格抢占去重保留位。 */
    val hasNote: Boolean get() = !note.isNullOrBlank()

    /** 合法件：区间合法才进分组 / 引用层；批注可空不影响合法性。 */
    val valid: Boolean get() = !span.invalid

    /** 批注去空白后的纯文本；无批注返回 null，避免上层把空白串当内容展示。 */
    val trimmedNote: String? get() = note?.trim()?.ifBlank { null }
}
