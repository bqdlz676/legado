package io.legado.app.core.text.layout.reposition

import kotlin.math.roundToInt

/**
 * 新版式排版事实（注入）：本章字数、页数、每页行数、每行字数。
 *
 * 为什么由调用方注入：分页器与竖排折行各自产出这四个数，本层不持有排版引擎引用；
 * 任一 ≤0 视为版式不可用于字符侧折算，重定位逐级回落。
 */
data class LayoutInfo(
    val chapterCharLength: Int,
    val pageCount: Int,
    val linesPerPage: Int,
    val charsPerLine: Int,
) {
    /** 版式事实齐备：四项均为正；任一 ≤0 走比例兜底。 */
    val valid: Boolean
        get() = chapterCharLength > 0 && pageCount > 0 && linesPerPage > 0 && charsPerLine > 0
}

/**
 * 重定位落点：落点章 / 偏移 / 章内比例，加页序、页内行号与本次命中口径标记。
 *
 * 〔命中口径〕[charHit] 字符偏移未超新章长；[overLength] 旧偏移超出新章长、钳到章末；
 * [ratioFallback] 版式不可用、锚比例可用，按比例折算；[invalidHome] 锚坏或比例也坏，回首章首。
 * 任何口径都返落点对象，不返 null，防界面空白。
 */
data class Relocation(
    val chapterIndex: Int,
    val charOffset: Int,
    val ratio: Double,
    val pageIndex: Int,
    val lineInPage: Int,
    val charHit: Boolean = false,
    val overLength: Boolean = false,
    val ratioFallback: Boolean = false,
    val invalidHome: Boolean = false,
)

/**
 * 锚 → 新版式落点。
 *
 * 回落顺序：版式齐备且锚有效 → 按字符偏移折算；偏移超新章长 → 钳章末；
 * 版式坏且锚比例可用 → 比例折算；锚坏或比例也坏 → 首页（page 0 / line 0 / offset 0）。
 */
object Relocate {

    /** 比例可用：锚未坏，且比例有限并落在 [0,1]。 */
    private fun ratioUsable(anchor: Anchor): Boolean =
        !anchor.invalid && anchor.ratio.isFinite() &&
            anchor.ratio >= Anchor.RATIO_MIN && anchor.ratio <= Anchor.RATIO_MAX

    /** 主入口：重排后把锚放回新版式，永不返 null。 */
    fun relocate(anchor: Anchor, layout: LayoutInfo): Relocation {
        if (!layout.valid) {
            return if (ratioUsable(anchor)) ratioFallback(anchor, layout) else invalidHome(anchor)
        }
        if (anchor.invalid) {
            return invalidHome(anchor)
        }
        val length = layout.chapterCharLength
        return if (anchor.charOffset > length) {
            locateByOffset(anchor.chapterIndex, length - 1, layout, overLength = true)
        } else {
            locateByOffset(anchor.chapterIndex, anchor.charOffset, layout, overLength = false)
        }
    }

    /** 按字符偏移折算页与行；[overLength] 为真表示偏移来自章末钳制。 */
    private fun locateByOffset(
        chapterIndex: Int,
        offset: Int,
        layout: LayoutInfo,
        overLength: Boolean,
    ): Relocation {
        val charsPerPage = layout.charsPerLine * layout.linesPerPage
        val safeOffset = offset.coerceIn(0, layout.chapterCharLength - 1)
        val page = if (charsPerPage > 0) safeOffset / charsPerPage else 0
        val line = if (layout.charsPerLine > 0) (safeOffset % charsPerPage) / layout.charsPerLine else 0
        val pageClamped = page.coerceIn(0, layout.pageCount - 1)
        val ratio = chapterRatio(safeOffset, layout.chapterCharLength)
        return Relocation(
            chapterIndex = chapterIndex,
            charOffset = safeOffset,
            ratio = ratio,
            pageIndex = pageClamped,
            lineInPage = line,
            charHit = !overLength,
            overLength = overLength,
        )
    }

    /** 比例兜底：按比例反推章内偏移，再用版式密度折算页行；密度坏时页行归 0。 */
    private fun ratioFallback(anchor: Anchor, layout: LayoutInfo): Relocation {
        val length = layout.chapterCharLength
        val offset = if (length > 0) {
            (anchor.ratio * (length - 1)).roundToInt().coerceIn(0, length - 1)
        } else {
            0
        }
        val linesPerPage = layout.linesPerPage.coerceAtLeast(1)
        val charsPerLine = layout.charsPerLine.coerceAtLeast(1)
        val charsPerPage = charsPerLine * linesPerPage
        val page = if (length > 0) offset / charsPerPage else 0
        val line = if (charsPerLine > 0) (offset % charsPerPage) / charsPerLine else 0
        val pageClamped = if (layout.pageCount > 0) page.coerceIn(0, layout.pageCount - 1) else 0
        return Relocation(
            chapterIndex = anchor.chapterIndex,
            charOffset = offset,
            ratio = chapterRatio(offset, length),
            pageIndex = pageClamped,
            lineInPage = line,
            ratioFallback = true,
        )
    }

    /** 全坏回首：章号沿用锚（已钳非负），落点归章首，不出 null。 */
    private fun invalidHome(anchor: Anchor): Relocation =
        Relocation(
            chapterIndex = anchor.chapterIndex,
            charOffset = 0,
            ratio = 0.0,
            pageIndex = 0,
            lineInPage = 0,
            invalidHome = true,
        )

    /** 章内比例：单章或空章记 0.0，不除零。 */
    private fun chapterRatio(offset: Int, chapterCharLength: Int): Double =
        if (chapterCharLength > 1) offset.toDouble() / (chapterCharLength - 1) else 0.0
}
