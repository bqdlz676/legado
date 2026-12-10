package io.legado.app.ui.book.read.host

/**
 * FU-261 书摘分享卡宿主（乙-1 阅读页）。
 *
 * 宿主层只持有不可变 [ShareCardState] 与 [ShareCardAction]；不持 View、不 startActivity，
 * 导出 / 复制动作以副作用回调登记。导出失败必须给出明确原因并保留重试入口，禁止静默失败。
 */

/** 分享卡版式。 */
enum class ShareCardLayout {
    /** 引文卡：大字引文 + 书名落款。 */
    QUOTE_CARD,

    /** 书签条：窄条摘句 + 章节定位。 */
    BOOKMARK,

    /** 行内嵌入：随正文排版的摘句小块。 */
    INLINE
}

/**
 * 书摘分享卡宿主状态（不可变）。
 *
 * @param quote 选中的书摘文本；空白表示无可分享内容
 * @param bookTitle 书名落款
 * @param chapter 章节定位
 * @param layout 分享卡版式
 * @param exportPath 导出成功后的文件路径；未导出为 null
 * @param busy 是否处于导出进行中
 * @param progress 导出进度 0f..1f
 * @param error 失败原因；null 表示无失败态
 */
data class ShareCardState(
    val quote: String,
    val bookTitle: String,
    val chapter: String,
    val layout: ShareCardLayout,
    val exportPath: String?,
    val busy: Boolean = false,
    val progress: Float = 0f,
    val error: String? = null
) {
    /** 无数据态：未选中任何可分享文本。 */
    val isNoData: Boolean
        get() = quote.isBlank() && error == null

    val isFailure: Boolean
        get() = error != null

    /** 入口是否可用：无选中文本时禁用。 */
    val entryEnabled: Boolean
        get() = quote.isNotBlank()
}

/** 书摘分享卡宿主动作。 */
sealed interface ShareCardAction {
    /** 导出分享卡图片 / 文件。 */
    data object Export : ShareCardAction

    /** 复制书摘文本到剪贴板。 */
    data object Copy : ShareCardAction
}

/**
 * 书摘分享卡 Store：状态持有 + 副作用登记。
 *
 * 三态落点：
 *  - 无数据：[attach] 未收到选中文本（或空白），入口禁用；
 *  - 加载：[export] 进入导出中态，[busy] 与 [progress] 驱动进度条；
 *  - 失败：[onExportFailed] 登记明确原因，[retry] 可重新发起导出。
 */
class ShareCardStore(
    private val onExportRequested: () -> Unit = {},
    private val onCopyRequested: () -> Unit = {}
) {
    var state: ShareCardState = ShareCardState(
        quote = "",
        bookTitle = "",
        chapter = "",
        layout = ShareCardLayout.QUOTE_CARD,
        exportPath = null
    )
        private set

    /** 挂载选中文本与落款信息；空白摘录回到无数据态。 */
    fun attach(quote: String, bookTitle: String, chapter: String, layout: ShareCardLayout) {
        state = state.copy(
            quote = quote,
            bookTitle = bookTitle,
            chapter = chapter,
            layout = layout,
            error = null,
            busy = false,
            progress = 0f
        )
    }

    /** 动作分发入口。 */
    fun dispatch(action: ShareCardAction) {
        when (action) {
            ShareCardAction.Export -> export()
            ShareCardAction.Copy -> copy()
        }
    }

    /** 导出请求：无文本不发副作用；导出中拒绝重入。 */
    fun export() {
        if (!state.entryEnabled) return
        if (state.busy) return
        state = state.copy(busy = true, progress = 0f, error = null)
        onExportRequested()
    }

    /** 复制请求：仅登记副作用，不改写摘录状态。 */
    fun copy() {
        if (!state.entryEnabled) return
        onCopyRequested()
    }

    /** 导出进度推进（由接线层回调）。 */
    fun onExportProgress(progress: Float) {
        state = state.copy(progress = progress.coerceIn(0f, 1f))
    }

    /** 导出成功落地文件路径，退出加载态。 */
    fun onExportSucceeded(path: String) {
        state = state.copy(busy = false, progress = 1f, exportPath = path, error = null)
    }

    /** 导出失败：保留摘录与版式，登记原因，允许重试。 */
    fun onExportFailed(reason: String) {
        state = state.copy(
            busy = false,
            progress = 0f,
            error = reason.ifBlank { "导出失败" }
        )
    }

    /** 失败后重试：重新发起导出副作用。 */
    fun retry() {
        if (state.isFailure && state.entryEnabled) {
            state = state.copy(busy = true, progress = 0f, error = null)
            onExportRequested()
        }
    }
}
