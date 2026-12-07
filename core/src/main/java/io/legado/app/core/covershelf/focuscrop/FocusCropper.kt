package io.legado.app.core.covershelf.focuscrop

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 封面裁切门面 · 源图 / 焦点 / 目标纵横比 → 裁窗矩形（纯 JVM，零平台依赖）。
 *
 * 职责边界：本件只出裁窗矩形与偏移后焦点；列排布归 gridfit 包，占位配色归
 * placeholder 包，位图采样与绘制不在本件。
 *
 * 口径顺序：非法闸（源尺寸 / 纵横比 / 焦点区间）→ 焦点缺省取中心 → 人像纵轴上移并钳边距 →
 * 按目标纵横比定裁窗宽高 → 原点以焦点居中并双轴钳回源图内。任一非法维度落
 * [FocusCropResult.InvalidInput]，禁 `null` 兜底、禁静默出窗。
 */
object FocusCropper {

    /**
     * 计算裁切窗。
     * @param image 输入快照。
     * @return 两态互斥结果：裁成 / 数据不足。
     */
    fun crop(image: FocusCropImage): FocusCropResult {
        // 非法闸：源宽 / 源高非正，说明上层口径错乱；不按零尺寸静默兜底。
        if (image.srcWidth <= 0 || image.srcHeight <= 0) {
            return FocusCropResult.InvalidInput(
                "源图 ${image.srcWidth}×${image.srcHeight}（含非正），源尺寸口径非法",
            )
        }
        // 非法闸：目标纵横比非正，裁窗宽高无法推演。
        if (image.targetAspect <= 0.0) {
            return FocusCropResult.InvalidInput(
                "目标纵横比 ${image.targetAspect}（非正），裁切口径非法",
            )
        }
        // 非法闸：显式焦点越界（缺省 null 不走此闸）；相对坐标只允许 0..1。
        if (image.focusX != null &&
            (image.focusX < FocusCropConstants.FOCUS_MIN || image.focusX > FocusCropConstants.FOCUS_MAX)
        ) {
            return FocusCropResult.InvalidInput(
                "焦点横轴 ${image.focusX} 越界；相对坐标须落在 0..1",
            )
        }
        if (image.focusY != null &&
            (image.focusY < FocusCropConstants.FOCUS_MIN || image.focusY > FocusCropConstants.FOCUS_MAX)
        ) {
            return FocusCropResult.InvalidInput(
                "焦点纵轴 ${image.focusY} 越界；相对坐标须落在 0..1",
            )
        }

        // 焦点缺省：未传焦点取画幅中心；横轴不做人像偏移，仅按合法区间钳一道。
        val focusX = image.focusX ?: 0.5
        val rawFocusY = image.focusY ?: 0.5
        // 人像偏上：识别人像时纵轴上移固定份额；上移后钳在边距内，避免焦点贴边切空面部。
        val biasedY = if (image.personPresent) {
            rawFocusY - FocusCropConstants.PERSON_BIAS_UP
        } else {
            rawFocusY
        }
        val focusY = min(1.0 - FocusCropConstants.FOCUS_MARGIN,
            max(FocusCropConstants.FOCUS_MARGIN, biasedY))
        val focusXClamped = min(FocusCropConstants.FOCUS_MAX,
            max(FocusCropConstants.FOCUS_MIN, focusX))

        // 裁窗宽高：源图偏宽则裁满高、宽按纵横比收；源图偏窄则裁满宽、高按纵横比收。
        val srcAspect = image.srcWidth.toDouble() / image.srcHeight.toDouble()
        var cropWidth: Int
        var cropHeight: Int
        if (srcAspect > image.targetAspect) {
            cropHeight = image.srcHeight
            cropWidth = (cropHeight * image.targetAspect).roundToInt()
        } else {
            cropWidth = image.srcWidth
            cropHeight = (cropWidth / image.targetAspect).roundToInt()
        }
        // 安全钳制：取整误差或极端纵横比不得让裁窗超源图；高 / 宽低于 1 时托底为 1，不产零窗。
        cropWidth = min(cropWidth, image.srcWidth)
        cropHeight = min(cropHeight, image.srcHeight)
        cropWidth = max(1, cropWidth)
        cropHeight = max(1, cropHeight)

        // 原点：焦点落在裁窗中心；横向 / 纵向分别钳回 [0, 源尺寸 - 裁窗]，防超界出图。
        val centerX = focusXClamped * image.srcWidth
        val centerY = focusY * image.srcHeight
        var originX = (centerX - cropWidth / 2.0).roundToInt()
        var originY = (centerY - cropHeight / 2.0).roundToInt()
        originX = min(image.srcWidth - cropWidth, max(0, originX))
        originY = min(image.srcHeight - cropHeight, max(0, originY))

        val rect = CropRect(
            x = originX,
            y = originY,
            width = cropWidth,
            height = cropHeight,
        )
        return FocusCropResult.Computed(
            rect = rect,
            focus = FocusPoint(x = focusXClamped, y = focusY),
        )
    }
}
