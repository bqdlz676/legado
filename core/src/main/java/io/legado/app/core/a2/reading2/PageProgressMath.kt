package io.legado.app.core.a2.reading2

import kotlin.math.max
import kotlin.math.min

/**
 * 阅读进度核心件：页码 / 百分比换算、跨章偏移、边界夹取与回退保护。
 *
 * 为什么存在：阅读器翻页、章末跳转、进度回退提示都要同一份换算口径；功能侧纯函数
 * 出结论，视图层只负责呈现，避免各入口各算各的百分比。本件不读时钟、不读随机源，
 * 章节页数表由调用方注入。
 */
object PageProgressMath {

    /** 阅读进度点：章序、章内页序、章内比例。 */
    data class Point(
        val chapterIndex: Int,
        val pageIndex: Int,
        val ratioInChapter: Double,
    )

    /** 换算回执三态。 */
    sealed interface ProgressOutcome {

        /** 换算成功：进度点有效。 */
        data class Assumed(val point: Point) : ProgressOutcome

        /** 输入越界被夹取到合法边界，回执带落点与原因。 */
        data class Clamped(
            val point: Point,
            val reason: String,
        ) : ProgressOutcome

        /** 输入非法：没有可换算的进度，兜底点随回执返回。 */
        data class Invalid(
            val field: String,
            val rawValue: Double,
            val fallback: Point,
        ) : ProgressOutcome
    }

    /** 全零兜底点：非法输入出账时返回，不猜章节位置。 */
    private val FALLBACK_POINT = Point(chapterIndex = 0, pageIndex = 0, ratioInChapter = 0.0)

    /**
     * 由章节页数表与进度点换算全书百分比（0..100）。
     * 定位失败时返回 -1.0 作为兜底，不抛异常；调用方按无效百分比处理。
     */
    fun toPercent(point: Point, chapterSizes: List<Int>): Double {
        val locate = locate(point, chapterSizes)
        return when (locate) {
            is ProgressOutcome.Assumed -> percentOf(locate.point, chapterSizes)
            is ProgressOutcome.Clamped -> percentOf(locate.point, chapterSizes)
            is ProgressOutcome.Invalid -> -1.0
        }
    }

    /**
     * 由百分比反推进度点；越界夹取到章末，章节表空或百分比越界返回 Invalid。
     */
    fun fromPercent(percent: Double, chapterSizes: List<Int>): ProgressOutcome {
        if (chapterSizes.isEmpty()) {
            return ProgressOutcome.Invalid(
                field = "chapterSizes",
                rawValue = percent,
                fallback = FALLBACK_POINT,
            )
        }
        if (!percent.isFinite() || percent < 0.0 || percent > 100.0) {
            return ProgressOutcome.Invalid(
                field = "percent",
                rawValue = percent,
                fallback = FALLBACK_POINT,
            )
        }
        val totalPages = chapterSizes.sum()
        if (totalPages <= 0) {
            return ProgressOutcome.Invalid(
                field = "chapterSizes",
                rawValue = percent,
                fallback = FALLBACK_POINT,
            )
        }
        var pageCursor = percent / 100.0 * totalPages
        for (chapterIndex in chapterSizes.indices) {
            val size = chapterSizes[chapterIndex]
            if (pageCursor < size) {
                val ratio = if (size <= 0) 0.0 else pageCursor / size
                return ProgressOutcome.Assumed(Point(chapterIndex, pageCursor.toInt(), ratio))
            }
            pageCursor -= size
        }
        val last = chapterSizes.lastIndex
        return ProgressOutcome.Clamped(
            Point(last, chapterSizes[last] - 1, 1.0),
            reason = "percent-at-end",
        )
    }

    /**
     * 定位进度点是否落在章节 / 页边界内；越界夹取后给出 Clamped，比例非法给 Invalid。
     */
    fun locate(point: Point, chapterSizes: List<Int>): ProgressOutcome {
        if (chapterSizes.isEmpty()) {
            return ProgressOutcome.Invalid(
                field = "chapterSizes",
                rawValue = point.chapterIndex.toDouble(),
                fallback = FALLBACK_POINT,
            )
        }
        val chapter = point.chapterIndex
        if (chapter < 0 || chapter >= chapterSizes.size) {
            val clampedChapter = chapter.coerceIn(0, chapterSizes.lastIndex)
            return ProgressOutcome.Clamped(
                Point(clampedChapter, 0, 0.0),
                reason = "chapter-out-of-range",
            )
        }
        val size = chapterSizes[chapter]
        val page = point.pageIndex
        if (page < 0 || page >= size) {
            val clampedPage = page.coerceIn(0, max(0, size - 1))
            return ProgressOutcome.Clamped(
                Point(chapter, clampedPage, ratioOf(clampedPage, size)),
                reason = "page-out-of-range",
            )
        }
        if (!point.ratioInChapter.isFinite() ||
            point.ratioInChapter < 0.0 || point.ratioInChapter > 1.0
        ) {
            return ProgressOutcome.Invalid(
                field = "ratioInChapter",
                rawValue = point.ratioInChapter,
                fallback = FALLBACK_POINT,
            )
        }
        return ProgressOutcome.Assumed(point)
    }

    /**
     * 跨章偏移：当前章剩余页带入下一章；下一章页数非法时返回 Invalid。
     * 剩余为零返回 Clamped 空偏移，不把负余量带进下一章。
     */
    fun crossChapterOffset(
        currentPage: Int,
        currentChapterSize: Int,
        nextChapterSize: Int,
    ): ProgressOutcome {
        if (currentChapterSize <= 0 || nextChapterSize <= 0) {
            return ProgressOutcome.Invalid(
                field = "chapterSize",
                rawValue = currentChapterSize.toDouble(),
                fallback = FALLBACK_POINT,
            )
        }
        val remaining = currentChapterSize - currentPage
        if (remaining <= 0) {
            return ProgressOutcome.Clamped(FALLBACK_POINT, reason = "no-remaining")
        }
        val carried = min(remaining, nextChapterSize)
        return ProgressOutcome.Assumed(
            Point(0, carried, carried.toDouble() / nextChapterSize),
        )
    }

    /**
     * 进度回退保护：候选进度比已读进度落后超过容差时保留已读进度，防止误触把回退写回。
     * 容差为负或非有限时返回 Invalid，不启用保护也不写候选。
     */
    fun guardRollback(
        previous: Point,
        candidate: Point,
        tolerance: Double = DEFAULT_ROLLBACK_TOLERANCE,
    ): ProgressOutcome {
        if (!tolerance.isFinite() || tolerance < 0.0) {
            return ProgressOutcome.Invalid(
                field = "tolerance",
                rawValue = tolerance,
                fallback = previous,
            )
        }
        val previousRank = rankOf(previous)
        val candidateRank = rankOf(candidate)
        if (previousRank - candidateRank > tolerance) {
            return ProgressOutcome.Clamped(previous, reason = "rollback-blocked")
        }
        return ProgressOutcome.Assumed(candidate)
    }

    /** 全书百分比：落在章节表内的点按页序与章内比例折算；空表返回 0。 */
    private fun percentOf(point: Point, chapterSizes: List<Int>): Double {
        val total = chapterSizes.sum()
        if (total <= 0) return 0.0
        var before = 0
        for (i in 0 until point.chapterIndex) {
            before += chapterSizes.getOrElse(i) { 0 }
        }
        val chapterSize = chapterSizes.getOrElse(point.chapterIndex) { 1 }
        val chapterProgress = point.pageIndex + point.ratioInChapter
        return ((before + chapterProgress) / total.toDouble()) * 100.0
    }

    /** 章内页序比例；章页数非正时返回 0，不做除零。 */
    private fun ratioOf(page: Int, size: Int): Double {
        if (size <= 0) return 0.0
        return page.toDouble() / size.toDouble()
    }

    /** 进度排名键：章序、页序、章内比例合成一个可比较的实数值，仅用于回退保护。 */
    private fun rankOf(point: Point): Double {
        return point.chapterIndex.toDouble() * 1_000_000.0 +
            point.pageIndex.toDouble() + point.ratioInChapter
    }

    /** 默认回退容差（排名单位）：落后超过它才拦截；规格未给，按阅读起手口径兜底。 */
    const val DEFAULT_ROLLBACK_TOLERANCE: Double = 1.0
}
