package io.legado.app.ui.book.read.ink

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * D20 书摘分享 · 壳层状态（交付 4 接线）。
 *
 * 持有当前选中文段与所属章节标题；确认分享时经 [D20ShareAdapter] 装配既有
 * [io.legado.app.ui.card.ShareCard] 所需入参快照。本层不持 Bitmap / Context，
 * 截图与导出仍走既有卡片链路。
 *
 * 兜底：无选中文段时 [prepare] 返回 `null`，面板不产出空卡。
 */
class D20ShareEntryState {

    /** 选中文段原文；空白表示无选中。 */
    var selectedText by mutableStateOf("")
        private set

    /** 所属章节标题（出处兜底用）。 */
    var chapterTitle by mutableStateOf("")
        private set

    val hasSelection: Boolean get() = selectedText.isNotEmpty()

    /** 记录选中文段；空白串视为取消选中。 */
    fun select(text: String, chapterTitle: String) {
        selectedText = text.trim()
        this.chapterTitle = chapterTitle.trim()
    }

    /** 清除选中（分享完成 / 取消 / 翻页后调用）。 */
    fun clear() {
        selectedText = ""
        chapterTitle = ""
    }

    /**
     * 装配分享卡入参；无选中返回 `null`。
     *
     * @param bookName 书名；@param author 作者；@param date 日期串（格式由调用方保证）；
     * @param horizontal 与阅读方向同源；@param theme 当前主题档位。
     */
    fun prepare(
        bookName: String,
        author: String,
        date: String,
        horizontal: Boolean,
        theme: ReaderTheme,
    ): ShareCardParams? {
        if (!hasSelection) return null
        return D20ShareAdapter.build(
            Excerpt(
                text = selectedText,
                bookName = bookName,
                author = author,
                date = date,
                horizontal = horizontal,
                theme = theme,
            ),
        )
    }
}
