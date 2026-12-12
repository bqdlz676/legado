package io.legado.app.ui.book.read.ink

/**
 * 阅读链路章节结构边界出口状态（切片-09 边界兜底；任务书 §八 B1 空章 / B4 超长章 / 图片出口）。
 *
 * 与既有 [InkTextPageState] 的分工（不重复归类同一能力）：
 *  - [InkTextPageState] 管「书 / 章 / 页就绪度」：无书 / 无章 / 排版失败 / 空正文 / 就绪；
 *  - 本件管章节内容的「结构边界」：空章标记、超长未断行片段、内嵌图片占位计数；
 *  二者并列：就绪度归类走既有解析器，结构边界走本件，壳层按两组状态分别兜底。
 *
 * @property ready 章 / 正文就绪（非空、可上屏）。
 * @property isEmptyChapter 章在但正文全空白（空章出口：落空态文案，不抛空指针、不卡翻页）。
 * @property longestLineChars 最长一段（按换行切分、去首尾空白后）字符数；空白章节为 0。
 * @property longLineChars 超长行判定阈值；超过即 [longLineOverflow] 为真。
 * @property longLineOverflow 存在超过阈值的超长行 / 超长连续片段（出口：壳层标注断行兜底，不静默截断）。
 * @property imageCount 章内嵌图片数量；竖排自绘面不画位图，占位标记由壳层兜底出口。
 */
data class ReaderBoundaryState(
    val ready: Boolean,
    val isEmptyChapter: Boolean,
    val longestLineChars: Int,
    val longLineChars: Int,
    val longLineOverflow: Boolean,
    val imageCount: Int,
) {
    /** 章内含图片，需要壳层出占位标记出口。 */
    val hasImages: Boolean get() = imageCount > 0

    companion object {
        /** 超长行阈值：单行连续字符超过该值视为超长未断行片段（规格未写死，按 C3 兜底取值）。 */
        const val DEFAULT_LONG_LINE_CHARS: Int = 120
    }
}

/**
 * 章节结构边界纯判定器（纯 JVM，无 Android 依赖，可离线单测）。
 *
 * 优先级：无书 / 无章由 [InkTextPageResolver] 归类；本器输入 [chapterPresent] 为假时给出
 * 未就绪安全态，不抛异常。正文空白 → 空章出口；图片数与超长行独立统计，可同时成立
 * （图文混排章既有图也有长行），互不覆盖。
 */
object ReaderBoundaryResolver {

    fun resolve(
        chapterPresent: Boolean,
        bodyText: String?,
        imageCount: Int,
        longLineLimit: Int = ReaderBoundaryState.DEFAULT_LONG_LINE_CHARS,
    ): ReaderBoundaryState {
        val images = imageCount.coerceAtLeast(0)
        // 阈值非法（≤0）回落兜底默认值；不夹到 1——1 会让任何非空行都被判超长，掩盖真实兜底口径。
        val limit = if (longLineLimit > 0) longLineLimit else ReaderBoundaryState.DEFAULT_LONG_LINE_CHARS
        if (!chapterPresent) {
            return ReaderBoundaryState(
                ready = false,
                isEmptyChapter = true,
                longestLineChars = 0,
                longLineChars = limit,
                longLineOverflow = false,
                imageCount = images,
            )
        }
        val body = bodyText.orEmpty()
        val longest = body.split('\n')
            .maxOfOrNull { it.trim().length } ?: 0
        val empty = body.isBlank()
        return ReaderBoundaryState(
            ready = !empty,
            isEmptyChapter = empty,
            longestLineChars = longest,
            longLineChars = limit,
            longLineOverflow = longest > limit,
            imageCount = images,
        )
    }
}
