package io.legado.app.ui.book.read.ink

/**
 * 正文链接打开意图纯 JVM 件（对账 B1 内部章 / B2 章内锚点 / B3 外链 / B4 脚注转交；
 * 旧面口径 L-1、L-3、L-4）。
 *
 * 断点回源（2026-12-10，基线 `origin/bc-1210`，摸底证据）：
 *  - 旧面单击链接：`ContentTextView.kt:522-528`，命中 `TextHtmlColumn` 且 `linkUrl != null`
 *    一律拉起 `OpenUrlConfirmActivity`；内部章 / 锚点在旧面没有独立定位分支；
 *  - 分类器 [InkLinkRouter.classify]（`InkLinkRouter.kt:39-62`）在 main 内 **0 消费方**，
 *    `FootnoteRef` 分支无人接，正文点链接无链路；
 *  - 本件只做「分类目标 [InkLinkTarget] + 上下文 [LinkOpenContext] → 打开意图 [LinkAction]」
 *    的纯函数裁决；不持 View / Context / ReadBook / 引擎，Intent / Uri / 外部 App 唤起
 *    全部留在端口实现（见桶内 `接入点.md`），普通 JVM 单测可构造。
 *
 * 不变式：
 *  - 空串 / [InkLinkTarget.Unresolved] 一律 [LinkAction.NoAction]，不吞点击；
 *  - 内部章号越界夹取到首末章；锚点未定位 / 章未匹配 → 不动作，只挂兜底文案 key；
 *  - 本件不引用任何 Android 框架类型，不做异常捕获，不持引擎引用。
 */
object InkLinkOpenCore {

    /** 外链唤起失败兜底文案 key（端口实现侧映射到 stringRes，见 `接入点.md`）。 */
    const val MSG_EXTERNAL_FAILED: String = "link_open_external_failed"

    /** 内部章引用未匹配到章序兜底文案 key。 */
    const val MSG_CHAPTER_NOT_FOUND: String = "link_chapter_not_found"

    /** 章内锚点未定位到字符位兜底文案 key。 */
    const val MSG_ANCHOR_NOT_FOUND: String = "link_anchor_not_found"

    /**
     * 裁决打开意图。
     *
     * @param target 分类器产物（外链 / 内部章 / 锚点 / 脚注引用 / 未识别）。
     * @param context 打开上下文：当前章序、全书章数、章引用解析结果、锚点字符位。
     * @return 打开意图；不可打开一律 [LinkAction.NoAction]，调用侧不得吞点击。
     */
    fun decide(target: InkLinkTarget, context: LinkOpenContext): LinkAction = when (target) {
        is InkLinkTarget.External -> {
            val url = target.url.trim()
            if (url.isEmpty()) {
                LinkAction.NoAction()
            } else {
                LinkAction.OpenExternal(url, MSG_EXTERNAL_FAILED)
            }
        }

        is InkLinkTarget.FootnoteRef -> {
            val id = target.id.trim()
            if (id.isEmpty()) {
                LinkAction.NoAction()
            } else {
                LinkAction.DeferredToFootnote(id)
            }
        }

        is InkLinkTarget.InternalChapter -> {
            val ref = target.chapterUrl.trim()
            if (ref.isEmpty()) return LinkAction.NoAction()
            val rawIndex = context.resolvedChapterIndex
                ?: return LinkAction.NoAction(MSG_CHAPTER_NOT_FOUND)
            if (context.chapterCount <= 0) {
                return LinkAction.NoAction(MSG_CHAPTER_NOT_FOUND)
            }
            val chapterIndex = rawIndex.coerceIn(0, context.chapterCount - 1)
            LinkAction.OpenInternalChapter(chapterIndex, 0)
        }

        is InkLinkTarget.Anchor -> {
            val ref = target.ref.trim()
            val pos = context.anchorCharPos
            if (ref.isEmpty() || pos == null || pos < 0) {
                LinkAction.NoAction(MSG_ANCHOR_NOT_FOUND)
            } else {
                LinkAction.OpenAnchor(context.currentChapterIndex, pos, ref)
            }
        }

        InkLinkTarget.Unresolved -> LinkAction.NoAction()
    }
}

/**
 * 链接打开上下文（纯数据，由路由端口从唯一状态源 `ReadBook` / 控制器回源后灌入）。
 *
 * @param currentChapterIndex 当前章序号 0 基（→ `ReadBook.durChapterIndex`）。
 * @param chapterCount 全书章数（→ `ReadBook.chapterSize`）；`<=0` 视为无章。
 * @param resolvedChapterIndex 内部章引用解析出的章序号；`null` = 章未匹配。
 * @param anchorCharPos 章内锚点字符位；`null` = 锚点未定位。
 */
data class LinkOpenContext(
    val currentChapterIndex: Int,
    val chapterCount: Int,
    val resolvedChapterIndex: Int? = null,
    val anchorCharPos: Int? = null,
)

/**
 * 打开意图（core 裁决产物；执行编排归 [InkLinkOpenRoute]）。
 *
 *  - [OpenInternalChapter]：跳内部章，落到章首字符位；
 *  - [OpenAnchor]：留在本章，定位到锚点字符位；
 *  - [OpenExternal]：交端口唤起外部通道；失败由端口按 [failMessageKey] 出兜底提示；
 *  - [DeferredToFootnote]：脚注引用转交脚注批次，本链不开面板；
 *  - [NoAction]：不动作；[messageKey] 非空时端口出对应兜底提示，点击不被吞。
 */
sealed interface LinkAction {

    /** 跳内部章。 */
    data class OpenInternalChapter(
        val chapterIndex: Int,
        val chapterPos: Int,
    ) : LinkAction

    /** 章内锚点定位。 */
    data class OpenAnchor(
        val chapterIndex: Int,
        val chapterPos: Int,
        val ref: String,
    ) : LinkAction

    /** 外部 URL 唤起；[failMessageKey] 为唤起失败兜底文案 key。 */
    data class OpenExternal(
        val url: String,
        val failMessageKey: String,
    ) : LinkAction

    /** 转交脚注批次（本链只占位，不自己开脚注面板）。 */
    data class DeferredToFootnote(val id: String) : LinkAction

    /** 不动作；[messageKey] 非空表示失败兜底提示文案 key。 */
    data class NoAction(val messageKey: String? = null) : LinkAction
}
