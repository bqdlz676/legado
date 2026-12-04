package io.legado.app.core.text.layout.paraspacing

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 段距像素回执。
 *
 * 〔口径〕段距必须落在整行高上：段距不是整行倍数时吸附到最近整行并标 [snapped]，
 * 否则下一页行基线会顺着零碎像素逐行漂移。
 *
 * @property pixels 吸附后的段距（px）；[invalid] 时为 0。
 * @property lines 吸附后的整行数；[invalid] 时为 0。
 * @property snapped 段距曾脱离整行倍数、被吸附回栅格。
 * @property invalid 行高入参非法，结果不可信。
 */
data class Gap(
    val pixels: Float,
    val lines: Int,
    val snapped: Boolean,
    val invalid: Boolean,
) {

    companion object {

        /** 整行偏差容限（按行数计）：小于此值视为浮点误差，不标吸附。 */
        private const val SNAP_EPSILON: Float = 1e-4f

        /**
         * 按规格出段距像素：`gapLines × 行高`，非整行倍数吸附到最近整行。
         *
         * @param spec 段落规格；取钳后的段距行数。
         * @param lineHeightPx 一行高（px）；≤0 或非有限判 [invalid] 返 0。
         */
        fun gap(spec: ParaSpec, lineHeightPx: Float): Gap {
            val raw = spec.gapLines.coerceAtLeast(0) * lineHeightPx
            return decide(raw, lineHeightPx)
        }

        /**
         * 裁决本体：抽掉规格入参，便于单测直喂非整行的退化像素走吸附分支。
         *
         * @param rawPx 未吸附的目标段距（px）。
         * @param lineHeightPx 一行高（px）；≤0 或非有限判 [invalid]。
         */
        internal fun decide(rawPx: Float, lineHeightPx: Float): Gap {
            if (!lineHeightPx.isFinite() || lineHeightPx <= 0f) {
                return Gap(pixels = 0f, lines = 0, snapped = false, invalid = true)
            }
            if (!rawPx.isFinite() || rawPx <= 0f) {
                return Gap(pixels = 0f, lines = 0, snapped = false, invalid = !rawPx.isFinite())
            }

            val fractionalLines = rawPx / lineHeightPx
            val targetLines = fractionalLines.roundToInt().coerceAtLeast(0)
            val pixels = targetLines * lineHeightPx
            // 与整行的偏差落在浮点误差内视为本就在栅格上，不打 snapped 留痕。
            val snapped = abs(fractionalLines - targetLines) > SNAP_EPSILON
            return Gap(
                pixels = pixels,
                lines = targetLines,
                snapped = snapped,
                invalid = false,
            )
        }
    }
}
