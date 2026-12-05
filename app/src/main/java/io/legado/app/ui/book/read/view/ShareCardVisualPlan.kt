package io.legado.app.ui.book.read.view

import io.legado.app.ui.book.read.host.ShareCardLayout
import io.legado.app.ui.book.read.host.ShareCardState

/**
 * FU-261 书摘分享卡视觉排布纯函数（乙-1 阅读页视觉层）。
 *
 * 本件不持 Compose 注解、不触 View；只把不可变 [ShareCardState] 换算成可渲染的
 * [ShareCardPlan]。导出失败必须给出明确原因并保留重试入口，禁止静默失败。
 *
 * 三态落点：
 *  - 未选中：[ShareCardRender.DISABLED] —— 无选中文本，入口禁用；
 *  - 导出中：[ShareCardRender.PROGRESS] —— 进度条驱动；
 *  - 失败：[ShareCardRender.FAILURE] —— 原因 + 重试；导出成功落地 [ShareCardRender.DONE]。
 */

/** 分享卡渲染落点枚举。 */
enum class ShareCardRender {
    /** 未选中：入口禁用。 */
    DISABLED,

    /** 导出中：进度展示。 */
    PROGRESS,

    /** 失败：原因提示，可重试。 */
    FAILURE,

    /** 导出成功：展示落地路径。 */
    DONE,

    /** 已载态：可导出 / 复制。 */
    READY
}

/**
 * 分享卡排布决策（不可变）。
 *
 * @param render 渲染落点
 * @param enabled 主入口是否可用（有无选中文本）
 * @param quote 书摘引文
 * @param bookTitle 书名落款
 * @param chapter 章节定位
 * @param layoutLabel 版式展示名
 * @param progress 导出进度 0f..1f（排布层钳制）
 * @param errorText 失败原因；非失败态为 null
 * @param exportPath 导出成功路径；未导出为 null
 * @param canRetry 是否允许重试（失败且入口可用）
 * @param copyEnabled 复制入口是否可用
 */
data class ShareCardPlan(
    val render: ShareCardRender,
    val enabled: Boolean,
    val quote: String,
    val bookTitle: String,
    val chapter: String,
    val layoutLabel: String,
    val progress: Float,
    val errorText: String?,
    val exportPath: String?,
    val canRetry: Boolean,
    val copyEnabled: Boolean
)

/** 分享卡视觉排布计算入口。 */
object ShareCardVisualPlan {

    /** 失败原因空白兜底文案。 */
    const val FALLBACK_ERROR = "导出失败"

    /** 版式展示名映射：引文卡 / 书签条 / 行内嵌入。 */
    fun layoutLabel(layout: ShareCardLayout): String = when (layout) {
        ShareCardLayout.QUOTE_CARD -> "引文卡"
        ShareCardLayout.BOOKMARK -> "书签条"
        ShareCardLayout.INLINE -> "行内嵌入"
    }

    /**
     * 由宿主状态推导分享卡排布决策。
     *
     * 优先级：失败 > 导出中 > 未选中 > 已导出 > 已载态。进度钳制在 0f..1f；重试仅在
     * 失败且入口可用时开放；复制与导出入口同受「有无选中文本」约束。
     */
    fun plan(state: ShareCardState): ShareCardPlan {
        val reason = state.error?.ifBlank { FALLBACK_ERROR }
        val progress = state.progress.coerceIn(0f, 1f)
        val enabled = state.entryEnabled
        val canRetry = state.isFailure && enabled

        val render = when {
            state.isFailure -> ShareCardRender.FAILURE
            state.busy -> ShareCardRender.PROGRESS
            !enabled -> ShareCardRender.DISABLED
            state.exportPath != null -> ShareCardRender.DONE
            else -> ShareCardRender.READY
        }

        return ShareCardPlan(
            render = render,
            enabled = enabled,
            quote = state.quote,
            bookTitle = state.bookTitle,
            chapter = state.chapter,
            layoutLabel = layoutLabel(state.layout),
            progress = progress,
            errorText = reason,
            exportPath = state.exportPath,
            canRetry = canRetry,
            copyEnabled = enabled
        )
    }
}
