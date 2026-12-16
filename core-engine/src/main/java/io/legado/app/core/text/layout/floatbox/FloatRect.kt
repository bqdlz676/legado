package io.legado.app.core.text.layout.floatbox

/**
 * 图文绕排占位的对齐方式。
 *
 * 〔口径〕LEFT/RIGHT 贴可用段的左/右沿；CENTER 落最宽段内居中；
 * FULL_BLEED 整行独占，不与任何文字并排，按整行预留。
 */
enum class FloatAlign {

    /** 贴段首（左沿），文字从右侧段绕排。 */
    LEFT,

    /** 贴段末（右沿），文字从左侧段绕排。 */
    RIGHT,

    /** 落最宽可用段内居中，文字两侧都绕。 */
    CENTER,

    /** 整行独占：同行不排文字。 */
    FULL_BLEED,
}

/**
 * 图片占位矩形：纯几何，尺寸由调用方注入；不读资产、不做绘制。
 *
 * 〔钳制口径〕原始坐标越出可用区（左/右/上/下任一）即收回可用区内并置 [clamped]；
 * 宽高超过版心时先收窄到版心宽高。钳制只改边界，不改对齐声明；被钳制的矩形
 * 仍走正常落版流程，由上层统计留痕，不在本层静默丢图。
 */
data class FloatRect(
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val align: FloatAlign,
    val clamped: Boolean,
) {
    /** 右沿 x 坐标（不含）。 */
    val right: Float get() = x + w

    /** 底沿 y 坐标（不含）。 */
    val bottom: Float get() = y + h

    companion object {

        /**
         * 按可用区构建占位：原始 (rawX, rawY, w, h) 越界即钳制。
         *
         * @param rawX 原始左上 x；越左界收回 0，越右界收回版心内。
         * @param rawY 原始左上 y；越上界收回 0，越下界收回版心内。
         * @param w 原始宽；大于版心宽时收窄到版心宽。
         * @param h 原始高；大于版心高时收窄到版心高。
         * @param pageWidth 版心可用宽（x ∈ [0, pageWidth]）。
         * @param pageHeight 版心可用高（y ∈ [0, pageHeight]）。
         */
        fun of(
            rawX: Float,
            rawY: Float,
            w: Float,
            h: Float,
            align: FloatAlign,
            pageWidth: Float,
            pageHeight: Float,
        ): FloatRect {
            val safeW = w.coerceIn(0f, pageWidth.coerceAtLeast(0f))
            val safeH = h.coerceIn(0f, pageHeight.coerceAtLeast(0f))
            val maxX = (pageWidth - safeW).coerceAtLeast(0f)
            val maxY = (pageHeight - safeH).coerceAtLeast(0f)
            val x = rawX.coerceIn(0f, maxX)
            val y = rawY.coerceIn(0f, maxY)
            val clamped = x != rawX || y != rawY || w != safeW || h != safeH
            return FloatRect(x = x, y = y, w = safeW, h = safeH, align = align, clamped = clamped)
        }
    }
}
