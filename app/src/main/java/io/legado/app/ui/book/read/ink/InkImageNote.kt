package io.legado.app.ui.book.read.ink

/**
 * 图片注释（image note）纯裁决件（对账 I-4、E-8）。
 *
 * 口径回源旧面：旧 `ImageColumn` 不携带注释文本字段，图片批注走既有高亮笔记模型
 * `BookHighlight.note`，由 `HighlightNoteDialog` 编辑 / 显示；本件承接图片维度的注释草稿
 * 归一、截断与可落库裁决，不新建表、不碰 DAO。
 *
 * 不变式：批注可空（只看图不记注）；图片 src 为空不可落库；文本归一与截断为纯函数，
 * 不持有 Context / 引擎引用。
 */

/** 图片注释草稿：图片 src 关联批注文本。 */
data class InkImageNoteDraft(
    val src: String,
    val note: String,
)

object InkImageNoteCore {

    /** 注释 / 摘录展示截断上限（字符），对齐书签摘要口径。 */
    const val EXCERPT_MAX = 46

    /** 批注归一：去首尾空白；空白批注允许保存（仅看图不记注）。 */
    fun normalizeNote(raw: String?): String = raw?.trim().orEmpty()

    /** 注释展示截断：超长按上限截掉末位并补省略号；空白落空串。 */
    fun excerpt(raw: String?): String {
        val text = raw?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
        if (text.isEmpty()) return ""
        return if (text.length > EXCERPT_MAX) {
            text.take(EXCERPT_MAX - 1) + "…"
        } else {
            text
        }
    }

    /**
     * 草稿可落库裁决：图片 src 非空白；批注可空。
     *
     * @param src 图片引用；@param note 原始批注文本。
     */
    fun canSave(src: String, note: String): Boolean = src.isNotBlank()

    /** 由原始入参构造归一后的草稿；src 空白时返回 `null`（不可落库）。 */
    fun draft(src: String, rawNote: String?): InkImageNoteDraft? {
        if (src.isBlank()) return null
        return InkImageNoteDraft(src = src, note = normalizeNote(rawNote))
    }
}
