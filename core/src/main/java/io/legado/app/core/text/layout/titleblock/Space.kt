package io.legado.app.core.text.layout.titleblock

import kotlin.math.ceil

/**
 * 题后留白裁决结果。
 *
 * @property spacePx 题与正文之间留白高（px）；按整行高取整。
 * @property spaceLines 留白折算的整行数。
 * @property snapped 留白走比例吸附整行高栅格；与 [squeezed] 互斥，压缩后不再记。
 * @property squeezed 留白曾被压缩到 1 行：原吸附行高会把正文挤到不足最少正文行。
 * @property starved 压到 1 行后正文仍不足最少正文行；版心 / 题高失衡。
 * @property suggestShrinkCharSize starved 时给出的处置建议：降题字号，不在窄版心里硬撑。
 */
data class SpaceResult(
    val spacePx: Float,
    val spaceLines: Int,
    val snapped: Boolean,
    val squeezed: Boolean,
    val starved: Boolean,
    val suggestShrinkCharSize: Boolean,
)

/**
 * 章首题后留白裁决：按行高栅格取整，余量不足逐级压缩。
 *
 * 〔取整口径〕期望留白 = 比例 × 行高（默认 1.5 行高），向上取整到整行高：按行取整
 * 是为了与正文行距栅格对齐，避免题后留白半行错缝。
 * 〔压缩次序〕吸附后若正文剩余不足最少正文行（默认 2 行），先把留白压到 1 行标
 * [squeezed]；压到 1 行后仍不足判 [starved]，给「降题字号」建议，不再继续削留白。
 */
object Space {

    /** 默认题后留白比例（行高倍数）。 */
    const val DEFAULT_RATIO: Float = 1.5f

    /** 默认最少正文行数：留白后正文少于此行数即视为拥挤。 */
    const val DEFAULT_MIN_BODY_LINES: Int = 2

    /**
     * 裁决题后留白。
     *
     * @param spec 题规格；[TitleSpec.invalid] 时无可信行高，返 starved 零留白。
     * @param bodyRemainPx 题后排版空间剩余高（px）；≤0 直接判 starved。
     * @param ratio 留白比例（行高倍数），默认 [DEFAULT_RATIO]。
     * @param minBodyLines 最少正文行数，默认 [DEFAULT_MIN_BODY_LINES]。
     */
    fun space(
        spec: TitleSpec,
        bodyRemainPx: Float,
        ratio: Float = DEFAULT_RATIO,
        minBodyLines: Int = DEFAULT_MIN_BODY_LINES,
    ): SpaceResult {
        val lineH = spec.lineHeightPx
        if (spec.invalid || !lineH.isFinite() || lineH <= 0f ||
            !bodyRemainPx.isFinite() || bodyRemainPx <= 0f) {
            return SpaceResult(
                spacePx = 0f,
                spaceLines = 0,
                snapped = false,
                squeezed = false,
                starved = true,
                suggestShrinkCharSize = true,
            )
        }

        val safeRatio = if (!ratio.isFinite() || ratio < 0f) 0f else ratio
        val safeMinLines = if (minBodyLines < 1) 1 else minBodyLines
        val minBodyPx = safeMinLines * lineH

        // 期望留白吸附到整行高：向上取整，保证疏朗不欠半行。
        val desiredPx = safeRatio * lineH
        var spaceLines = ceil(desiredPx / lineH).toInt().coerceAtLeast(1)
        var spacePx = spaceLines * lineH
        var snapped = spacePx != desiredPx

        var squeezed = false
        if (bodyRemainPx - spacePx < minBodyPx) {
            // 第一级压缩：砍到 1 行，保住最小题隙；压缩级与吸附级互斥，不叠压标记。
            spaceLines = 1
            spacePx = lineH
            squeezed = true
            snapped = false
        }

        val starved = bodyRemainPx - spacePx < minBodyPx
        return SpaceResult(
            spacePx = spacePx,
            spaceLines = spaceLines,
            snapped = snapped,
            squeezed = squeezed,
            starved = starved,
            suggestShrinkCharSize = starved,
        )
    }
}
