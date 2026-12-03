package io.legado.app.core.text.layout.dropcap

import kotlin.math.ceil
import kotlin.math.coerceAtLeast

/**
 * 一条待避让正文行：行序号、行顶 y、自然满行宽。
 *
 * @property ordinal 行序号（自段落首行起 0）。
 * @property topY 行顶 y（px）。
 * @property fullWidth 未避让时的满行宽（px）。
 */
data class AroundLine(
    val ordinal: Int,
    val topY: Float,
    val fullWidth: Float,
)

/**
 * 一行绕开下沉盒后的排法：是否让宽、起始左偏移、可排宽、是否跳过让宽。
 *
 * @property ordinal 行序号，与入参 [AroundLine.ordinal] 对齐。
 * @property narrowed 该行是否让宽（绕开盒区后排）。
 * @property startX 起始左偏移（px）；不让宽时为 0。
 * @property usableWidth 可排宽（px）；不让宽时回满行宽。
 * @property skipped 行尾余量不足最小宽，该行放弃让宽（整行回满宽），留痕供统计。
 */
data class AroundResult(
    val ordinal: Int,
    val narrowed: Boolean,
    val startX: Float,
    val usableWidth: Float,
    val skipped: Boolean,
)

/**
 * 正文让宽核算：逐行判断是否落在下沉盒纵向覆盖内，给可排宽与起始左偏移。
 *
 * 〔覆盖口径〕盒高折算覆盖行数 = ceil(heightPx / lineHeightPx)；落入盒纵向区间的行超出
 * 覆盖行数的部分为多余行，回满宽不让宽——半行高盒不该压到整行正文。
 * 〔最窄口径〕避让后行尾余量小于可注入的最小可排宽时标 [AroundResult.skipped]，
 * 该行不让宽：挤出半字宽的窄行既排不下一个整字，又把断行节奏打碎，宁可不绕。
 */
object RunAround {

    /**
     * 核算全部候选行的绕排排法。
     *
     * @param lines 候选行，按行顶 y 升序；与盒同段首行起排。
     * @param box 下沉占位盒。
     * @param lineHeightPx 正文单行行高（px），用于折算盒覆盖行数。
     * @param minUsableWidth 避让后允许保留的最小可排宽（px）；不足则该行跳过让宽。
     */
    fun narrow(
        lines: List<AroundLine>,
        box: DropBox,
        lineHeightPx: Float,
        minUsableWidth: Float = 0f,
    ): List<AroundResult> {
        val coveredRows = if (lineHeightPx > 0f) {
            ceil(box.heightPx / lineHeightPx).toInt()
        } else {
            box.sinkLines
        }
        var affected = 0
        return lines.map { line ->
            val inside = line.topY >= box.topY && line.topY < box.bottomY
            when {
                !inside -> AroundResult(
                    ordinal = line.ordinal,
                    narrowed = false,
                    startX = 0f,
                    usableWidth = line.fullWidth,
                    skipped = false,
                )

                affected >= coveredRows -> AroundResult(
                    ordinal = line.ordinal,
                    narrowed = false,
                    startX = 0f,
                    usableWidth = line.fullWidth,
                    skipped = false,
                )

                else -> {
                    affected += 1
                    val startX = box.rightX
                    val usable = (line.fullWidth - startX).coerceAtLeast(0f)
                    if (usable < minUsableWidth) {
                        AroundResult(
                            ordinal = line.ordinal,
                            narrowed = false,
                            startX = 0f,
                            usableWidth = line.fullWidth,
                            skipped = true,
                        )
                    } else {
                        AroundResult(
                            ordinal = line.ordinal,
                            narrowed = true,
                            startX = startX,
                            usableWidth = usable,
                            skipped = false,
                        )
                    }
                }
            }
        }
    }
}
