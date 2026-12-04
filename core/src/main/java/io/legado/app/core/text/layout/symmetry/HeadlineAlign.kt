package io.legado.app.core.text.layout.symmetry

import kotlin.math.abs

/**
 * 书眉落位结果。
 *
 * @property leftYPx 左页书眉盒底边 y（px）；左右同高。
 * @property rightYPx 右页书眉盒底边 y（px）；与左页相等。
 * @property leftInnerPx 左页内侧（靠书沟）内偏移（px）；镜像后为负钳 0。
 * @property rightInnerPx 右页内侧（靠书沟）内偏移（px）。
 * @property headlineHeightPx 书眉盒高（px）；≤0 判 invalid。
 * @property clamped 镜像后左内偏移为负、已钳 0。
 * @property invalid 坏规格或书眉高非正：坐标全零。
 */
data class HeadlineResult(
    val leftYPx: Int,
    val rightYPx: Int,
    val leftInnerPx: Int,
    val rightInnerPx: Int,
    val headlineHeightPx: Int,
    val clamped: Boolean,
    val invalid: Boolean,
)

/**
 * 对开书眉对齐：左右书眉同高，内侧偏移随书沟镜像。
 *
 * 为什么左内偏移可能为负：镜像面是书沟中轴，右页内边距投到左页要吃左右页宽差；左页窄
 * 于右页时镜像值落到负区，负内偏移没有版面意义，钳 0 贴沟并留 [clamped]，由上层回退
 * 到贴沟落位，不把书眉挤出页边。
 */
object HeadlineAlign {

    /**
     * @param spec 对开规格；[SpreadSpec.invalid] 时退零坐标。
     * @param headlineHeightPx 书眉盒高（px）；≤0 判 invalid。
     */
    fun headline(
        spec: SpreadSpec,
        headlineHeightPx: Int,
    ): HeadlineResult {
        if (spec.invalid || headlineHeightPx <= 0) {
            return HeadlineResult(
                leftYPx = 0,
                rightYPx = 0,
                leftInnerPx = 0,
                rightInnerPx = 0,
                headlineHeightPx = 0,
                clamped = false,
                invalid = true,
            )
        }

        // 天头书眉：盒高带在版心之上，盒底边 y 即盒高；左右同高。
        val y = headlineHeightPx

        // 右页内侧偏移取书沟宽；镜像到左页，宽差不足时落负区。
        val rightInner = spec.gutter
        val mirroredLeft = spec.gutter + spec.leftW - spec.rightW
        val leftInner = mirroredLeft.coerceAtLeast(0)
        val clamped = mirroredLeft < 0

        return HeadlineResult(
            leftYPx = y,
            rightYPx = y,
            leftInnerPx = leftInner,
            rightInnerPx = rightInner,
            headlineHeightPx = headlineHeightPx,
            clamped = clamped,
            invalid = false,
        )
    }

    /** 左右内偏移差（px）；供统计落账，不参与落位裁决。 */
    fun insetDiff(result: HeadlineResult): Int =
        abs(result.leftInnerPx - result.rightInnerPx)
}
