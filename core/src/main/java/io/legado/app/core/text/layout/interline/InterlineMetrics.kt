package io.legado.app.core.text.layout.interline

import kotlin.math.min

/**
 * 双行夹注度量规格：字号、行高、双行比例全部由上层注入；本层不读全局字号谱系、不测字形。
 *
 * @property bodyTextSize 正文字号（px）；小字按比例折算。
 * @property bodyLineHeight 正文单行行高（px）；一对双行槽总高不得超过它。
 * @property ratio 小字字号 / 正文字号比例，默认 0.5（两行小字合占一行正文高的半字口径）。
 * @property nestedRatio 注中注字号 / 普通小字比例，默认 0.75；nested 条目在此基础上再缩一档。
 */
data class InterlineMetricsSpec(
    val bodyTextSize: Float,
    val bodyLineHeight: Float,
    val ratio: Float = 0.5f,
    val nestedRatio: Float = 0.75f,
)

/**
 * 一条夹注的度量结果：小字尺寸、小字行高、双行槽总高与回收标记。
 *
 * @property smallTextSize 小字字号（px）；嵌套条目为普通小字再乘 nestedRatio 后的终值。
 * @property smallLineHeight 小字单行行高（px）：按生效比例从正文行高折算。
 * @property pairHeight 双行槽总高（两行小字叠放）；恒不超过正文行高。
 * @property tightened 双行总高超正文行高、已按比例回收过的标记。
 * @property effectiveRatio 回收后实际生效的小字 / 正文比例；未回收等于入参 ratio。
 */
data class InterlineMetrics(
    val smallTextSize: Float,
    val smallLineHeight: Float,
    val pairHeight: Float,
    val tightened: Boolean,
    val effectiveRatio: Float,
) {

    companion object {
        /**
         * 度量器：字号 × 比例折算，双行总高按正文行高封顶，超高按比例回收。
         *
         * 〔折算口径〕
         * 1. 小字行高 = 正文行高 × 生效比例；双行槽总高 = 2 × 小字行高。
         * 2. 总高 > 正文行高时，把比例等比压到「两行小字正好合占一行正文高」，标 tightened；
         *    回收只压比例，不删行、不改注文。
         * 3. 规格非正（字号 / 行高 ≤0）按 1 兜底，比例夹在 0.05~1，不除零、不抛空指针。
         */

        /** 折算一条夹注；同一输入重复调用结果一致（无随机、无状态残留）。 */
        fun measure(spec: InterlineMetricsSpec, span: InterlineSpan): InterlineMetrics {
            val bodySize = spec.bodyTextSize.coerceAtLeast(1f)
            val bodyLine = spec.bodyLineHeight.coerceAtLeast(1f)
            val rawRatio = spec.ratio.coerceIn(0.05f, 1f)
            val nestedScale = spec.nestedRatio.coerceIn(0.05f, 1f)

            val rawSmallLine = bodyLine * rawRatio
            val rawPairHeight = rawSmallLine * 2f
            val tightened = rawPairHeight > bodyLine

            // 超高等比回收：回收系数 = 正文行高 / 未回收双行总高；回收后总高恰压到正文行高内。
            val recycle = if (tightened) bodyLine / rawPairHeight else 1f
            val effectiveRatio = rawRatio * recycle
            val smallLine = bodyLine * effectiveRatio
            val pairHeight = min(smallLine * 2f, bodyLine)

            val nestedScaleApplied = if (span.nested) nestedScale else 1f
            val smallSize = bodySize * effectiveRatio * nestedScaleApplied

            return InterlineMetrics(
                smallTextSize = smallSize,
                smallLineHeight = smallLine,
                pairHeight = pairHeight,
                tightened = tightened,
                effectiveRatio = effectiveRatio,
            )
        }
    }
}

