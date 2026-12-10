package io.legado.app.core.a2.pagestat2

import kotlin.math.floor

/**
 * 分页统计内核：页内行数上下限、页边距可用高、按字号行距算每页容量、溢出一行伸缩策略。
 *
 * 纯函数、不可变入参出参；不读系统字号设置、不联网、不做 IO。像素口径由上层带入，
 * 本层只做几何归算与三态标注。
 */
object PageCapacityCalc2 {

    /** 字号到默认行距：ratio 缺省 1.5，与常规排版行距口径对齐。 */
    fun lineHeightFromFont(fontSizePx: Float, ratio: Float = 1.5f): Float = fontSizePx * ratio

    /**
     * 计算单页容量：可用高 = 页高 - 上边距 - 下边距；行数 = floor(可用高 / 行距)，
     * 再钳进 [minLines, maxLines]。
     */
    fun capacity(metrics: PageMetrics2, pageHeightPx: Float): PageCapacity2 {
        val limitsValid = metrics.minLines >= 0 && metrics.maxLines >= 0 && metrics.minLines <= metrics.maxLines
        if (pageHeightPx <= 0f || metrics.fontSizePx <= 0f || !limitsValid) {
            return PageCapacity2(0, 0f, 0f, OverflowPolicy2.PUSH_NEXT, PageMark2.INVALID)
        }

        var assumed = false
        var clamped = false

        // 行距推定：未给有效行距（非正或小于字号 0.8 倍）按 1.5 倍字号兜底。
        var lineHeight = metrics.lineHeightPx
        if (lineHeight <= 0f || lineHeight < metrics.fontSizePx * 0.8f) {
            lineHeight = lineHeightFromFont(metrics.fontSizePx)
            assumed = true
        }

        // 负边距钳到 0，避免可用高被负边距顶高。
        val top = metrics.marginTopPx.coerceAtLeast(0f)
        val bottom = metrics.marginBottomPx.coerceAtLeast(0f)
        if (top != metrics.marginTopPx || bottom != metrics.marginBottomPx) clamped = true
        val usable = (pageHeightPx - top - bottom).coerceAtLeast(0f)

        val rawLines = floor(usable / lineHeight).toInt()
        val lines = rawLines.coerceIn(metrics.minLines, metrics.maxLines)
        if (lines != rawLines) clamped = true

        // 容量策略：一页排不下任何行先压行距；未满上限可 FIT；顶到上限多出的行推下一页。
        val policy = when {
            rawLines <= 0 -> OverflowPolicy2.SHRINK_SPACING
            lines < metrics.maxLines -> OverflowPolicy2.FIT
            else -> OverflowPolicy2.PUSH_NEXT
        }

        val mark = when {
            clamped -> PageMark2.CLAMPED
            assumed -> PageMark2.ASSUMED
            else -> PageMark2.PLAIN
        }
        return PageCapacity2(
            linesPerPage = lines,
            usableHeightPx = usable,
            lineHeightPx = lineHeight,
            overflowPolicy = policy,
            mark = mark,
        )
    }

    /**
     * 落版决策：期望行数对照容量；溢出行数不为负。单行溢出沿用容量策略，
     * 多行溢出一律推下一页，不在本页硬塞。
     */
    fun fit(desiredLines: Int, capacity: PageCapacity2): FitDecision2 {
        if (desiredLines < 0 || capacity.mark == PageMark2.INVALID) {
            val overflow = maxOf(0, desiredLines - capacity.linesPerPage)
            return FitDecision2(
                desiredLines = desiredLines,
                capacityLines = capacity.linesPerPage,
                overflowLines = overflow,
                action = OverflowPolicy2.PUSH_NEXT,
                mark = PageMark2.INVALID,
            )
        }

        val overflow = maxOf(0, desiredLines - capacity.linesPerPage)
        val action = when {
            overflow == 0 -> OverflowPolicy2.FIT
            overflow == 1 -> capacity.overflowPolicy
            else -> OverflowPolicy2.PUSH_NEXT
        }
        val mark = when {
            capacity.mark != PageMark2.PLAIN -> capacity.mark
            overflow > 0 -> PageMark2.ASSUMED
            else -> PageMark2.PLAIN
        }
        return FitDecision2(
            desiredLines = desiredLines,
            capacityLines = capacity.linesPerPage,
            overflowLines = overflow,
            action = action,
            mark = mark,
        )
    }
}
