package io.legado.app.core.compute

import kotlin.math.floor
import kotlin.math.max

/**
 * 文本测量 / 分页预算（纯函数内核，零 Android 依赖）。
 *
 * 为什么归 core：每页行数、每行字数、分页切点是零平台依赖的计算规则，可在纯 JVM 下单测；
 * 真正的字形度量走注入端口 [TextMetricsPort]，本件不持有 `Paint`、不读全局状态、不读当前时间。
 *
 * 〔折行口径〕纯内核不做西文词断行 / 避头尾处理：按字符逐个累积宽度，放不下就折行；
 * 单个字符宽度超过整行可用宽时，独占一行（超宽字符兜底，不进入死循环）。西文词边界、
 * 标点禁则归接线层的排版引擎，本件只给字符级切点。
 *
 * 〔单位口径〕入参出参全部 px；dp→px 换算、字号谱系归接线层，本件不做密度换算。
 */
object PaginationBudget {

    /** 探测汉字宽度用的探针字：CJK 等宽排版下取一个代表字量单行字宽估算。 */
    private const val CJK_PROBE = "字"

    /**
     * 估算单页容量。
     *
     * @param container 内容容器（已是扣过内边距后的可用宽高）。
     * @param spec 字号与行距规格。
     * @param metrics 度量端口；测试缝可固定字宽 / 行高。
     * @return 每页行数、行高、每行估算字数、可用宽；任一非法维度兜底为 0，不抛异常。
     */
    fun capacity(
        container: PageContainer,
        spec: TypographySpec,
        metrics: TextMetricsPort,
    ): PageCapacity {
        val lineHeight = metrics.lineHeightPx(spec.fontSizePx, spec.lineSpacingRatio)
        val safeLineHeight = if (lineHeight > 0f) lineHeight else 0f
        val usableHeight = max(0f, container.heightPx)
        val linesPerPage = if (safeLineHeight > 0f) {
            floor(usableHeight / safeLineHeight).toInt().coerceAtLeast(0)
        } else {
            0
        }

        val glyphWidth = metrics.measureWidth(CJK_PROBE, spec.fontSizePx)
        val usableWidth = max(0f, container.widthPx)
        val charsPerLine = if (glyphWidth > 0f) {
            floor(usableWidth / glyphWidth).toInt().coerceAtLeast(0)
        } else {
            0
        }
        return PageCapacity(
            linesPerPage = linesPerPage,
            lineHeightPx = safeLineHeight,
            charsPerLine = charsPerLine,
            usableWidthPx = usableWidth,
        )
    }

    /**
     * 把文本切成逐页切片（字符级切点，[PageSegment.endIndex] 不含）。
     *
     * @param text 待分页文本；空串返回空列表。
     * @param capacity [capacity] 算出的页容量；行数或字数为 0 时返回空列表。
     * @param spec 字号行距规格（折行时逐字度量用）。
     * @param metrics 度量端口。
     * @return 按页顺序排列的切片列表；相邻切片首尾相接、不重叠、不漏字符。
     */
    fun splitPages(
        text: CharSequence,
        capacity: PageCapacity,
        spec: TypographySpec,
        metrics: TextMetricsPort,
    ): List<PageSegment> {
        if (text.isEmpty() || capacity.linesPerPage <= 0 || capacity.charsPerLine <= 0) {
            return emptyList()
        }

        val segments = mutableListOf<PageSegment>()
        var segmentStart = 0
        var pageLineCount = 0
        var lineWidth = 0f

        fun closePage(endIndex: Int) {
            if (pageLineCount > 0 && segmentStart < endIndex) {
                segments += PageSegment(segmentStart, endIndex, pageLineCount)
            }
            segmentStart = endIndex
            pageLineCount = 0
            lineWidth = 0f
        }

        for (index in text.indices) {
            val ch = text[index].toString()
            val charWidth = metrics.measureWidth(ch, spec.fontSizePx)

            if (lineWidth > 0f && lineWidth + charWidth > capacity.usableWidthPx) {
                // 当前行放不下：折到下一行；本页行数 +1，满页则在本字符前收口上一页。
                pageLineCount += 1
                lineWidth = 0f
                if (pageLineCount >= capacity.linesPerPage) {
                    closePage(index)
                }
            }

            // 单字超宽兜底：行宽已为 0 仍放不下，也独占一行，不回退死循环。
            lineWidth += charWidth

            if (index == text.length - 1) {
                pageLineCount += 1
                closePage(index + 1)
            }
        }
        return segments
    }
}

/** 排版字号与行距规格（不可变；单位 px，纯内核不持 dp 换算）。 */
data class TypographySpec(
    val fontSizePx: Float,
    val lineSpacingRatio: Float,
)

/** 内容容器尺寸（不可变；已是扣过内边距后的可用宽高）。 */
data class PageContainer(
    val widthPx: Float,
    val heightPx: Float,
)

/**
 * 单页容量预算。
 *
 * @param linesPerPage 每页可排行数；非法维度兜底 0。
 * @param lineHeightPx 单行行高（px，已含行距）。
 * @param charsPerLine 每行估算可容纳字符数（探针字宽口径）。
 * @param usableWidthPx 可用宽（px），逐字折行时累积宽度用。
 */
data class PageCapacity(
    val linesPerPage: Int,
    val lineHeightPx: Float,
    val charsPerLine: Int,
    val usableWidthPx: Float,
)

/**
 * 一页文本切片。
 *
 * @param startIndex 起始字符下标（含）。
 * @param endIndex 结束字符下标（不含）。
 * @param lineCount 该页实际排出行数。
 */
data class PageSegment(
    val startIndex: Int,
    val endIndex: Int,
    val lineCount: Int,
)
