package io.legado.app.ui.book.read.ink

/**
 * 图集「回原位」纯 JVM 件（对账 C1 记原位 / C2 回跳决策；§4.2 图片行）。
 *
 * 断点回源（基线 `origin/bc-1210`，摸底证据）：
 *  - `InkImageGalleryState`（`InkImageGallery.kt:38-100`）只在图集 refs / 序号 / 缩放态内夹取，
 *    打开图集时**不记章 / 页 / 位** → 关闭后无法回到点开前的阅读位置；
 *  - `InkMediaHitResolver`（`InkMediaHit.kt:110-144`）在 main 内 **0 调用方** → 正文图点不开。
 *
 * 本件只做两件事：
 *  1. 打开图集时记录原位（章序号 / 页序号 / 章内字符位）；空图集不记录；
 *  2. 关闭时按「原位 vs 当前章 / 页」给回原位决策：同页（不跳）/ 跨页（同章换页）/ 跨章（换章换页）；
 *     章 / 页序号越界夹取到首末；无原位 / 空图集 → 不给决策（`null`）。
 *
 * 跨章降级口径：目标章拿不到已排版 `TextChapter` 页数时（`pageCount <= 0`），目标页夹到第 0 页
 * （章首停），决策带 `degraded = true`；原位字符位仍随决策带出，由两段式回跳第二段在章就绪后
 * 定位（待命状态机见 [InkGalleryPendingReturn]）。
 *
 * 不变式：不引用 View / Context / ReadBook / 引擎；不持有可变状态，记录与决策均为纯函数入参出参；
 * 越界一律夹取，不抛异常。
 */

/** 打开图集时记下的原位：点开前的章序号 / 页序号 / 章内字符位。 */
data class GalleryOrigin(
    val chapterIndex: Int,
    val pageIndex: Int,
    val chapterPos: Int,
)

/** 回原位决策种类。 */
enum class GalleryReturnKind {
    /** 原位与当前同页：不跳，只关图集。 */
    SamePage,

    /** 同章不同页：回原位页（章内翻页）。 */
    CrossPage,

    /** 跨章：回原位章 + 原位页。 */
    CrossChapter,
}

/**
 * 回原位决策：目标章 / 页 / 章内位 + 种类 + 降级标记。
 *
 * @param degraded 目标章页数拿不到（`pageCount <= 0`）→ `true`：目标页按章首页（第 0 页）降级；
 *        `false` = 目标章页表可用，目标页经页表夹取。
 */
data class GalleryReturnDecision(
    val kind: GalleryReturnKind,
    val chapterIndex: Int,
    val pageIndex: Int,
    val chapterPos: Int,
    val degraded: Boolean,
)

object InkGalleryReturnCore {

    /**
     * 记录原位。
     *
     * @param chapterIndex 点开前章序号（0 基）。
     * @param pageIndex 点开前页序号（0 基）。
     * @param chapterPos 点开前章内字符位（对齐 `TextPage.chapterPosition` / `ReadBook.durChapterPos`）。
     * @param galleryNonEmpty 图集是否非空；`false`（空图集）→ 返回 `null`，后续决策不给回原位。
     */
    fun recordOpen(
        chapterIndex: Int,
        pageIndex: Int,
        chapterPos: Int,
        galleryNonEmpty: Boolean,
    ): GalleryOrigin? {
        if (!galleryNonEmpty) return null
        return GalleryOrigin(
            chapterIndex = chapterIndex,
            pageIndex = pageIndex,
            chapterPos = chapterPos,
        )
    }

    /**
     * 回原位决策。
     *
     * @param origin 打开时记下的原位；`null`（空图集 / 未记录）→ `null`。
     * @param currentChapterIndex 关闭时当前章序号。
     * @param currentPageIndex 关闭时当前页序号。
     * @param chapterCount 全书章数；`<=0` 视为无章 → `null`。
     * @param pageCount 原位章的页数；`<=0` 时目标页夹到 0（章首停），决策 `degraded = true`。
     * @return 决策；同页 / 跨页 / 跨章其一。章 / 页序号越界已夹取到首末。
     */
    fun decide(
        origin: GalleryOrigin?,
        currentChapterIndex: Int,
        currentPageIndex: Int,
        chapterCount: Int,
        pageCount: Int,
    ): GalleryReturnDecision? {
        if (origin == null) return null
        if (chapterCount <= 0) return null

        val chapter = origin.chapterIndex.coerceIn(0, chapterCount - 1)
        val degraded = pageCount <= 0
        val lastPage = if (pageCount > 0) pageCount - 1 else 0
        val page = origin.pageIndex.coerceIn(0, lastPage)

        val kind = when {
            chapter != currentChapterIndex -> GalleryReturnKind.CrossChapter
            page != currentPageIndex -> GalleryReturnKind.CrossPage
            else -> GalleryReturnKind.SamePage
        }
        return GalleryReturnDecision(
            kind = kind,
            chapterIndex = chapter,
            pageIndex = page,
            chapterPos = origin.chapterPos,
            degraded = degraded,
        )
    }
}
