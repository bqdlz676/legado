package io.legado.app.core.text.layout.ladder2

/**
 * 单条标题的层级参数与坏输入裁决（纯参数，不画、不分页）。
 *
 * 〔口径〕depth 越小题级越高；sizeScale 为相对正文字号的倍率；gapBeforeLines 为题前空行数；
 * keepWithNextLines 为标题之后至少要连带的正文行数。坏输入不抛异常：能落默认就落默认，
 * 并留标记供统计收口与上层告警，避免一条噪音拖垮整条分页链路。
 *
 * @property depth 落定层级；原始 <1 归 1。
 * @property sizeScale 生效字号倍率；越界回落该层默认。
 * @property gapBeforeLines 题前空行；负值钳 0。
 * @property keepWithNextLines 连带正文行数；负值归 0。
 * @property invalid 原始 depth 或 sizeScale 越界。
 * @property assumed 已用默认值顶替坏字段（depth / sizeScale）。
 * @property clamped 题前空行负值被钳 0。
 */
data class Level(
    val depth: Int,
    val sizeScale: Float,
    val gapBeforeLines: Int,
    val keepWithNextLines: Int,
    val invalid: Boolean,
    val assumed: Boolean,
    val clamped: Boolean,
) {

    companion object {
        /** 字号倍率下限：≤0 视为坏值（标题不许与正文同号以下起步）。 */
        const val MIN_SIZE_SCALE = 0f

        /** 字号倍率上限：>1.6 视为离谱放大，回落默认。 */
        const val MAX_SIZE_SCALE = 1.6f

        /**
         * 裁决一条标题参数。
         *
         * @param depthRaw 原始层级。
         * @param sizeScaleRaw 原始字号倍率。
         * @param gapBeforeLinesRaw 原题前空行。
         * @param keepWithNextLinesRaw 原连带正文行数。
         */
        fun of(
            depthRaw: Int,
            sizeScaleRaw: Float,
            gapBeforeLinesRaw: Int,
            keepWithNextLinesRaw: Int,
        ): Level {
            var invalid = false
            var assumed = false
            var clamped = false

            val depth = if (depthRaw < 1) {
                invalid = true
                assumed = true
                1
            } else {
                depthRaw
            }

            val sizeScale = if (sizeScaleRaw <= MIN_SIZE_SCALE || sizeScaleRaw > MAX_SIZE_SCALE) {
                invalid = true
                assumed = true
                defaultSizeScaleFor(depth)
            } else {
                sizeScaleRaw
            }

            val gapBeforeLines = if (gapBeforeLinesRaw < 0) {
                clamped = true
                0
            } else {
                gapBeforeLinesRaw
            }

            val keepWithNextLines = if (keepWithNextLinesRaw < 0) 0 else keepWithNextLinesRaw

            return Level(
                depth = depth,
                sizeScale = sizeScale,
                gapBeforeLines = gapBeforeLines,
                keepWithNextLines = keepWithNextLines,
                invalid = invalid,
                assumed = assumed,
                clamped = clamped,
            )
        }

        /** 各层默认字号倍率：层级越浅倍率越高；深于四层回 1.0（近正文）。 */
        fun defaultSizeScaleFor(depth: Int): Float = when (depth) {
            1 -> 1.5f
            2 -> 1.3f
            3 -> 1.15f
            4 -> 1.05f
            else -> 1.0f
        }
    }
}
