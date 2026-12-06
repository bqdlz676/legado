package io.legado.app.ui2.shelf.spine

import androidx.compose.ui.unit.Dp

/**
 * 书脊几何：宽 / 高 / 厚度（dp 语义）。
 *
 * 厚度只决定侧立面宽度，不参与高度计算；宽高厚三者字段互相独立，便于单测对照。
 */
data class SpineGeometry(
    val width: Dp,
    val height: Dp,
    val thickness: Dp,
) {

    /**
     * 投影斜切系数。
     *
     * 光源在左（[lightFromLeft] = true）时影子向右下斜，取正；光源在右取负。
     * 左右严格对称：`shadowSkew(true) == -shadowSkew(false)`，绝对值恒为 [SKEW_MAGNITUDE]。
     */
    fun shadowSkew(lightFromLeft: Boolean): Float =
        if (lightFromLeft) SKEW_MAGNITUDE else -SKEW_MAGNITUDE

    private companion object {
        const val SKEW_MAGNITUDE = 0.12f
    }
}
