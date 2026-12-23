package io.legado.app.core.covershelf.focuscrop

/**
 * 待裁图输入快照（不可变纯数据；core 侧不持有 Bitmap，接线层负责位图回传）。
 *
 * @param srcWidth 源图宽（px）；≤0 属非法输入。
 * @param srcHeight 源图高（px）；≤0 属非法输入。
 * @param focusX 焦点横轴（相对 0..1）；null 取画幅中心 0.5。
 * @param focusY 焦点纵轴（相对 0..1）；null 取画幅中心 0.5；人像时按上移份额偏移后再钳制。
 * @param personPresent 是否识别人像；true 时焦点纵轴上移，为封面人物面部留位。
 * @param targetAspect 目标裁切纵横比 = 裁窗宽 / 裁窗高；≤0 属非法输入。
 */
data class FocusCropImage(
    val srcWidth: Int,
    val srcHeight: Int,
    val focusX: Double?,
    val focusY: Double?,
    val personPresent: Boolean,
    val targetAspect: Double,
)
