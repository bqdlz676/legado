package io.legado.app.core.covershelf.focuscrop

/**
 * 封面裁切 · 结果模型（不可变纯数据）。
 * 为什么结果分两态：裁成 / 数据不足互斥，禁 `null` 兜底；位图采样与绘制不在本件。
 */

/**
 * 裁切焦点（相对画幅 0..1）。
 * @param x 焦点横轴；偏移 / 钳制后的最终落点。
 * @param y 焦点纵轴；人像上移后钳在边距内的最终落点。
 */
data class FocusPoint(
    val x: Double,
    val y: Double,
)

/**
 * 裁窗矩形（px，整数）。
 * @param x 左上原点横轴；双轴超界钳回后的落点。
 * @param y 左上原点纵轴；双轴超界钳回后的落点。
 * @param width 裁窗宽；恒 ≤ 源图宽。
 * @param height 裁窗高；恒 ≤ 源图高。
 */
data class CropRect(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
)

/** 封闭结果：裁成 / 数据不足 两态互斥，禁 `null`。 */
sealed class FocusCropResult {

    /** 已裁成：裁窗矩形与偏移后焦点齐备。 */
    data class Computed(
        val rect: CropRect,
        val focus: FocusPoint,
    ) : FocusCropResult()

    /** 数据不足 / 规格非法：源尺寸非正、纵横比非正、焦点越界等；上层须先补数据。 */
    data class InvalidInput(
        val reason: String,
    ) : FocusCropResult()
}
