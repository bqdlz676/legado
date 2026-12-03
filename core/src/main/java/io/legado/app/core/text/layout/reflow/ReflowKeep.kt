package io.legado.app.core.text.layout.reflow

/**
 * 版式切换位置保持：旧位置 → 正文锚 → 新版式页/行。
 *
 * 两条回落口径：
 * - [ReflowResult.chapterOnly]：锚指向的章/段在新版式中不存在（段数减少、章缺失），
 *   退到该章首页首，锚钳到第 0 段第 0 字；不猜邻近段。
 * - [ReflowResult.fellBack]：段落存在，但锚定字符在新版式行表中落不出有效行
 *   （段被压短、偏移超段末行），回落到该段第一行的页首；锚仍保留原字符偏移，
 *   只是落点粒度粗到「段」而非「行」。
 *
 * 口径补充：段跨页挪动本身是切版常态（字号变大同段从第 3 页跑到第 7 页），
 * 只记账页码差，不触发回落；只有精确行落位失败才回落。
 */
object ReflowKeep {

    /**
     * @param oldLocator 旧版式位置；旧锚随位置携带。
     * @param oldLayout 旧版式映射表，用于核对段首页是否挪动（仅记账，不触发回落）。
     * @param newLayout 新版式映射表。
     * @param policy 顶行对齐策略。
     */
    fun keep(
        oldLocator: Locator,
        oldLayout: ReflowLayoutModel,
        newLayout: ReflowLayoutModel,
        policy: TopLinePolicy,
    ): ReflowResult {
        val anchor = oldLocator.anchor

        // 章/段缺失：退章首，标 chapterOnly，不猜邻近段。
        if (anchor.paragraphIndex < 0 ||
            anchor.paragraphIndex >= newLayout.paragraphCount() ||
            newLayout.paragraphStartPage(anchor.paragraphIndex) < 0
        ) {
            val chapterAnchor = TextAnchor.of(anchor.chapterIndex, 0, 0)
            val chapterLocator = Locator(pageOrdinal = 0, lineInPage = 0, anchor = chapterAnchor)
            return ReflowResult(
                locator = chapterLocator,
                anchor = chapterAnchor,
                fellBack = false,
                chapterOnly = true,
                movedPages = 0,
            )
        }

        val p = anchor.paragraphIndex
        val relLine = newLayout.lineInParagraph(p, anchor.charOffsetInParagraph)
        val validLine = relLine >= 0 && relLine < newLayout.paragraphLines(p)
        val movedPages = newLayout.paragraphStartPage(p) -
            oldLayout.paragraphStartPage(p).coerceAtLeast(0)

        if (!validLine) {
            // 精确行失效：回落段首行页首，粒度粗到段。
            val startPage = newLayout.paragraphStartPage(p)
            val startLine = newLayout.paragraphStartLineInPage(p).coerceAtLeast(0)
            val fallbackLocator = Locator(pageOrdinal = startPage, lineInPage = startLine, anchor = anchor)
            val adjusted = policy.apply(fallbackLocator, oldLocator, newLayout)
            return ReflowResult(
                locator = adjusted,
                anchor = anchor,
                fellBack = true,
                chapterOnly = false,
                movedPages = movedPages,
            )
        }

        val baseLocator = Locator.locatorOf(anchor, newLayout)
        val adjusted = policy.apply(baseLocator, oldLocator, newLayout)
        return ReflowResult(
            locator = adjusted,
            anchor = anchor,
            fellBack = false,
            chapterOnly = false,
            movedPages = movedPages,
        )
    }
}

/**
 * 切换结果：落点位置、回收锚、两种回落标记、段首页挪动页数。
 *
 * [anchor] 与 [Locator.anchor] 同源；对外暴露锚便于上层直接回写进度记录，不必再从位置拆。
 */
data class ReflowResult(
    val locator: Locator,
    val anchor: TextAnchor,
    val fellBack: Boolean,
    val chapterOnly: Boolean,
    val movedPages: Int,
)
