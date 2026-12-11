package io.legado.app.model.localBook

import io.legado.app.constant.AppLog
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter

/**
 * 结构化书籍（EPUB / UMD / PDF / Mobi）目录接线桥（app 接线层，纯装配 + trace 留痕）。
 *
 * 分工（不另起一套目录解析算法）：
 *  - 各格式能取到什么结构信息，沿用既有解析件与 core 公开读取口径：EPUB 取 NCX/nav
 *    目录引用（标题 + href + fragmentId + 子项层级），目录缺失时按 spine 顺序兜底；
 *    PDF 取 PDFBox 书签大纲（标题 + 页码 + 层级），无大纲时按固定页数分段；Mobi 取
 *    KF8/KF6 原生 TOC（label + href + subitems）；UMD 只能取到平铺标题数组。
 *  - 本桥只做「原生结构目录 / 结构缺失回落」的路线判定、层级深度统计与 trace 回执，
 *    正文读取身份（href / 页码段 / section 索引）保持既有解析件口径不变。
 *  - 回落触发：原生目录为空 / 无锚点 / 解析异常时，回落该格式既有的兜底分章路径；
 *    兜底件也失败时返回空表，原因落回执 `reason`，不造占位章节、不猜默认目录。
 */
object FormatTocBridge {

    /** 各格式实际走的目录路线。 */
    enum class FormatRoute {
        /** EPUB：NCX/nav 原生目录引用非空，按目录条目 + 层级出章表。 */
        EPUB_NATIVE_TOC,

        /** EPUB：原生目录缺失，按 spine 文档顺序兜底；标题从 HTML `<title>` 补。 */
        EPUB_SPINE_FALLBACK,

        /** UMD：umdlib 平铺标题数组（无父子层级），平铺即唯一结构来源。 */
        UMD_FLAT_TITLES,

        /** PDF：PDFBox 书签大纲非空且带页码锚点，大纲供导航，阅读分段保留。 */
        PDF_OUTLINE,

        /** PDF：无书签大纲，按固定页数（[PdfFile.PAGE_SIZE]）出阅读分段。 */
        PDF_PAGE_SEGMENT_FALLBACK,

        /** Mobi：KF8/KF6 原生 TOC（含 subitems 层级）递归展开。 */
        MOBI_NATIVE_TOC,

        /** Mobi：TOC 缺失，按 section 顺序取首节「卷首」兜底。 */
        MOBI_SECTION_FALLBACK,

        /** 解析件抛异常：既有老路径兜底件已尝试，仍失败。 */
        PARSE_FALLBACK,
    }

    /**
     * 一回目录接线回执：路线、章数、结构深度、锚点口径与回落原因。
     *
     * @property format 格式标签（epub / umd / pdf / mobi）。
     * @property route 实际路线。
     * @property chapterCount 产出章表条数。
     * @property structureDepth 原生目录最大层级（0 = 平铺无层级；1 = 仅章；2 = 卷—章—节）。
     * @property anchorKind 章表锚点口径：href / 页码 / section 索引 / 章节序号。
     * @property reason 路线原因 / 封闭态说明；成功路线为成功留痕短句。
     * @property notes 结构来源与回落口径留痕条目，可回源核对。
     */
    data class FormatTocReport(
        val format: String,
        val route: FormatRoute,
        val chapterCount: Int,
        val structureDepth: Int,
        val anchorKind: String,
        val reason: String,
        val notes: List<String>,
    )

    /** 最近一次目录接线回执；仅用于排障 / 核对，不参与正文读取链路。 */
    @Volatile
    var lastReport: FormatTocReport? = null
        private set

    /** EPUB：原生 nav/toc 目录为主，spine 顺序兜底；标题行识别只补空标题。 */
    fun epub(book: Book): Pair<ArrayList<BookChapter>, FormatTocReport> {
        val toc = runCatching { EpubFile.getToc(book) }.getOrNull().orEmpty()
        val chapters = runCatching { EpubFile.getChapterList(book) }.getOrElse { e ->
            val report = FormatTocReport(
                format = "epub",
                route = FormatRoute.PARSE_FALLBACK,
                chapterCount = 0,
                structureDepth = 0,
                anchorKind = "href",
                reason = "EPUB 解析异常：${e.message ?: e.javaClass.simpleName}",
                notes = emptyList(),
            )
            publish(report)
            return ArrayList<BookChapter>() to report
        }
        val hasAnchor = toc.any { !it.href.isNullOrBlank() }
        val maxDepth = toc.maxOfOrNull { it.depth } ?: -1
        val route = when {
            toc.isEmpty() -> FormatRoute.EPUB_SPINE_FALLBACK
            hasAnchor -> FormatRoute.EPUB_NATIVE_TOC
            else -> FormatRoute.EPUB_SPINE_FALLBACK
        }
        val notes = buildList {
            if (route == FormatRoute.EPUB_NATIVE_TOC) {
                add("目录来源：NCX/nav tocReferences（title + completeHref + fragmentId + children）")
                add("层级深度：${maxDepth + 1}（depth 0 起）")
            } else {
                add("原生目录为空，回落 spine 文档顺序；空标题补自 HTML <title> 元素")
            }
        }
        val report = FormatTocReport(
            format = "epub",
            route = route,
            chapterCount = chapters.size,
            structureDepth = (maxDepth + 1).coerceAtLeast(if (route == FormatRoute.EPUB_NATIVE_TOC) 1 else 0),
            anchorKind = "href + fragmentId",
            reason = if (route == FormatRoute.EPUB_NATIVE_TOC) "EPUB 原生目录接入成功" else "EPUB 目录缺失，spine 顺序兜底",
            notes = notes,
        )
        publish(report)
        return chapters to report
    }

    /** UMD：umdlib 仅暴露平铺标题数组，无父子目录层级；平铺标题即唯一结构来源。 */
    fun umd(book: Book): Pair<ArrayList<BookChapter>, FormatTocReport> {
        val chapters = runCatching { UmdFile.getChapterList(book) }.getOrElse { e ->
            val report = FormatTocReport(
                format = "umd",
                route = FormatRoute.PARSE_FALLBACK,
                chapterCount = 0,
                structureDepth = 0,
                anchorKind = "章节序号",
                reason = "UMD 解析异常：${e.message ?: e.javaClass.simpleName}",
                notes = emptyList(),
            )
            publish(report)
            return ArrayList<BookChapter>() to report
        }
        val report = FormatTocReport(
            format = "umd",
            route = FormatRoute.UMD_FLAT_TITLES,
            chapterCount = chapters.size,
            structureDepth = 1,
            anchorKind = "章节序号（umdlib chapters.titles 平铺）",
            reason = if (chapters.isEmpty()) "UMD 标题目录为空" else "UMD 平铺标题目录接入成功",
            notes = listOf(
                "UMD 结构信息：仅 chapters.titles / getTitle(index) 平铺标题；umdlib 未暴露父子层级",
                "无第二目录来源可回落；空表由上层按 TocEmpty 处置",
            ),
        )
        publish(report)
        return chapters to report
    }

    /** PDF：书签大纲带页码锚点时供导航；无大纲回落固定页数阅读分段，分段身份不变。 */
    fun pdf(book: Book): Pair<ArrayList<BookChapter>, FormatTocReport> {
        val outline = runCatching { PdfOutline.read(book) }.getOrNull().orEmpty()
        val chapters = runCatching { PdfFile.getChapterList(book) }.getOrElse { e ->
            val report = FormatTocReport(
                format = "pdf",
                route = FormatRoute.PARSE_FALLBACK,
                chapterCount = 0,
                structureDepth = 0,
                anchorKind = "页码段",
                reason = "PDF 解析异常：${e.message ?: e.javaClass.simpleName}",
                notes = emptyList(),
            )
            publish(report)
            return ArrayList<BookChapter>() to report
        }
        val hasAnchor = outline.any { it.pageIndex != null }
        val maxDepth = outline.maxOfOrNull { it.depth } ?: -1
        val route = if (hasAnchor) FormatRoute.PDF_OUTLINE else FormatRoute.PDF_PAGE_SEGMENT_FALLBACK
        val notes = buildList {
            if (hasAnchor) {
                add("大纲来源：PDFBox documentOutline 书签（title + pageIndex + depth 层级）")
                add("大纲仅作导航跳转；阅读分段仍按 ${PdfFile.PAGE_SIZE} 页一段保留")
            } else {
                add("无书签大纲（或大纲无页码锚点），回落 ${PdfFile.PAGE_SIZE} 页固定分段")
            }
        }
        val report = FormatTocReport(
            format = "pdf",
            route = route,
            chapterCount = chapters.size,
            structureDepth = if (hasAnchor) (maxDepth + 1).coerceAtLeast(1) else 1,
            anchorKind = if (hasAnchor) "书签页码 pageIndex" else "页码段（index × PAGE_SIZE）",
            reason = if (hasAnchor) "PDF 书签大纲接入成功" else "PDF 无大纲，固定页数分段兜底",
            notes = notes,
        )
        publish(report)
        return chapters to report
    }

    /** Mobi：原生 TOC 的 label/href/subitems 递归展开；TOC 缺失按 section 顺序兜底。 */
    fun mobi(book: Book): Pair<ArrayList<BookChapter>, FormatTocReport> {
        val chapters = runCatching { MobiFile.getChapterList(book) }.getOrElse { e ->
            val report = FormatTocReport(
                format = "mobi",
                route = FormatRoute.PARSE_FALLBACK,
                chapterCount = 0,
                structureDepth = 0,
                anchorKind = "section href",
                reason = "Mobi 解析异常：${e.message ?: e.javaClass.simpleName}",
                notes = emptyList(),
            )
            publish(report)
            return ArrayList<BookChapter>() to report
        }
        val volumeLike = chapters.count { it.isVolume }
        val route = if (chapters.isEmpty()) FormatRoute.MOBI_SECTION_FALLBACK else FormatRoute.MOBI_NATIVE_TOC
        val notes = buildList {
            if (route == FormatRoute.MOBI_NATIVE_TOC) {
                add("目录来源：KF8/KF6 TOC（label + href + subitems 递归）")
                add("带子项的卷级条目以 isVolume 标记；subitems 展平进同一章表，层级随目录树桥保留")
            } else {
                add("TOC 缺失，按 section 顺序取首节「卷首」兜底")
            }
        }
        val report = FormatTocReport(
            format = "mobi",
            route = route,
            chapterCount = chapters.size,
            structureDepth = if (volumeLike > 0) 2 else 1,
            anchorKind = "section href（序号:href）",
            reason = if (route == FormatRoute.MOBI_NATIVE_TOC) "Mobi 原生目录接入成功" else "Mobi TOC 缺失，section 顺序兜底",
            notes = notes,
        )
        publish(report)
        return chapters to report
    }

    /** 发布回执并写 trace：格式、路线、章数、层级深度、锚点口径与原因一次落 AppLog。 */
    private fun publish(report: FormatTocReport) {
        lastReport = report
        val message = buildString {
            append("[X47 目录] ").append(report.format)
            append("；路线=").append(report.route)
            append("；章数=").append(report.chapterCount)
            append("；层级深度=").append(report.structureDepth)
            append("；锚点=").append(report.anchorKind)
            if (report.reason.isNotBlank()) append("；原因=").append(report.reason)
            report.notes.forEach { append("；").append(it) }
        }
        AppLog.put(message)
    }
}
