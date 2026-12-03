package io.legado.app.core.text.layout.reflow

/**
 * 版式切换位置保持：旧位置 → 正文锚 → 新版式页/行。
 *
 * 三条降级口径：
 * - [ReflowResult.chapterOnly]：锚指向的章/段在新版式中不存在（段数减少、章缺失），
 *   退到该章首页首，锚钳到第 0 段第 0 字；不猜邻近段。
 * - [ReflowResult.fellBack]：段落存在但精确定位不成立，回落该段第一行页首；
 *   锚仍保留原字符偏移，只是落点粒度粗到「段」而非「行」。成因由
 *   [ReflowResult.fallbackReason] 区分：
 *   - [FallbackReason.LINE_LOST]：锚定字符在新版式行表落不出有效行（段被压短、
 *     偏移超段末行）。
 *   - [FallbackReason.PARAGRAPH_MOVED]：段在新旧版式下段首页序不一致（随字号/密度
 *     被挪页），回落到新段首页首。
 *
 * 判据次序：先判行失效（内容层硬失败），再判段挪页（版式层位移）；两者同时命中时
 * 归为 LINE_LOST。
 */
object ReflowKeep {

    /**
     * @param oldLocator 旧版式位置；旧锚随位置携带。
     * @param oldLayout 旧版式映射表，用于核对段首页是否挪动并算带符号页码差。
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
        val oldStartPage = oldLayout.paragraphStartPage(p)
        val newStartPage = newLayout.paragraphStartPage(p)
        // 页码差 = 新段首页序 − 旧段首页序，带符号；旧表缺段时旧序钳 0 不抛。
        val movedPages = newStartPage - oldStartPage.coerceAtLeast(0)
        // 段挪页判据：两版段首页序都有效且不相等。
        val moved = oldStartPage >= 0 && newStartPage >= 0 && oldStartPage != newStartPage

        if (!validLine) {
            // 精确行失效：回落段首行页首，粒度粗到段，成因 LINE_LOST。
            val startLine = newLayout.paragraphStartLineInPage(p).coerceAtLeast(0)
            val fallbackLocator = Locator(pageOrdinal = newStartPage, lineInPage = startLine, anchor = anchor)
            val adjusted = policy.apply(fallbackLocator, oldLocator, newLayout)
            return ReflowResult(
                locator = adjusted,
                anchor = anchor,
                fellBack = true,
                chapterOnly = false,
                movedPages = movedPages,
                fallbackReason = FallbackReason.LINE_LOST,
            )
        }

        if (moved) {
            // 段被新版式挪页：回落到该段第一行页首（页首、页内行号 0），成因 PARAGRAPH_MOVED。
            val movedLocator = Locator(pageOrdinal = newStartPage, lineInPage = 0, anchor = anchor)
            return ReflowResult(
                locator = movedLocator,
                anchor = anchor,
                fellBack = true,
                chapterOnly = false,
                movedPages = movedPages,
                fallbackReason = FallbackReason.PARAGRAPH_MOVED,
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

/** 回落成因：区分「段随版式挪页」与「锚定字符落不出有效行」；未回落时为 null。 */
enum class FallbackReason {

    /** 段首页序新旧版式不一致：段被挪页，回落到新段首页首。 */
    PARAGRAPH_MOVED,

    /** 锚定字符在新版式行表落不出有效行：段被压短或偏移超段末行。 */
    LINE_LOST,
}

/**
 * 切换结果：落点位置、回收锚、两种降级标记、段首页挪动页数与回落成因。
 *
 * [anchor] 与 [Locator.anchor] 同源；对外暴露锚便于上层直接回写进度记录，不必再从位置拆。
 * [fallbackReason] 仅在 [fellBack]=true 时有值；默认 null 供旧调用方按旧构造口径使用。
 */
data class ReflowResult(
    val locator: Locator,
    val anchor: TextAnchor,
    val fellBack: Boolean,
    val chapterOnly: Boolean,
    val movedPages: Int,
    val fallbackReason: FallbackReason? = null,
)
