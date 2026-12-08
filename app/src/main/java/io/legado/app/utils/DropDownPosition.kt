package io.legado.app.utils

/**
 * 计算弹出菜单相对锚点的 Y 偏移：下方放得下就贴下，放不下再比较上下空间。
 * 为什么先下后上：弹出菜单默认向下展开，只有下方不足且上边更宽时才翻到锚点上方，避免方向反复跳动。
 */
fun resolveDropDownYOffset(
    anchorTop: Int,
    anchorHeight: Int,
    popupHeight: Int,
    frameTop: Int,
    frameBottom: Int,
    gap: Int,
): Int {
    val anchorBottom = anchorTop + anchorHeight
    val spaceBelow = frameBottom - anchorBottom
    val spaceAbove = anchorTop - frameTop
    val fitsBelow = popupHeight + gap <= spaceBelow
    return if (!fitsBelow && spaceAbove > spaceBelow) {
        -(popupHeight + anchorHeight + gap)
    } else {
        gap
    }
}
