package io.legado.app.core.text.layout.scrolledge

/**
 * 轴头与包边：上下轴杆占纵向、左右包边占横向，正文在四边内缩量之内排版。
 *
 * 〔取向口径〕vertical=true 立轴：轴杆在上下（rod 入 top/bottom），包边在左右；
 * vertical=false 横轴：轴杆在左右（rod 入 left/right），包边在上下。
 *
 * 〔让位口径〕可用宽 = 页宽 − left − right，可用高 = 页高 − top − bottom；
 * 任一 ≤0 判 [RodInsets.collapsed]：版心已被让位挤塌，上层不得再向该区域排正文。
 *
 * 〔钳制口径〕rod 或 band <0 / 非有限值钳 0，标 [clamped]；不猜默认轴宽。
 */
data class RodBand(
    val rodPx: Double,
    val bandPx: Double,
) {

    /** 钳制后的轴头宽（px）。 */
    val rod: Double = if (!rodPx.isFinite() || rodPx < 0.0) 0.0 else rodPx

    /** 钳制后的包边宽（px）。 */
    val band: Double = if (!bandPx.isFinite() || bandPx < 0.0) 0.0 else bandPx

    /** 构造期轴头或包边被钳制。 */
    val clamped: Boolean = rod != rodPx || band != bandPx

    /**
     * 算正文需让位的四边内缩量与可用版心。
     *
     * @param pageW 页宽（px）；非正按 0 起算。
     * @param pageH 页高（px）；非正按 0 起算。
     * @param vertical 卷轴取向；true 立轴（轴在上下），false 横轴（轴在左右）。
     */
    fun safeInsets(pageW: Double, pageH: Double, vertical: Boolean): RodInsets {
        val width = if (!pageW.isFinite() || pageW < 0.0) 0.0 else pageW
        val height = if (!pageH.isFinite() || pageH < 0.0) 0.0 else pageH

        val top: Double
        val bottom: Double
        val left: Double
        val right: Double
        if (vertical) {
            top = rod
            bottom = rod
            left = band
            right = band
        } else {
            top = band
            bottom = band
            left = rod
            right = rod
        }

        val usableW = width - left - right
        val usableH = height - top - bottom
        return RodInsets(
            left = left,
            top = top,
            right = right,
            bottom = bottom,
            usableW = usableW,
            usableH = usableH,
            clamped = clamped,
            collapsed = usableW <= 0.0 || usableH <= 0.0,
        )
    }
}

/**
 * 四边内缩量与让位后版心。
 *
 * @property left 左内缩（px）
 * @property top 上内缩（px）
 * @property right 右内缩（px）
 * @property bottom 下内缩（px）
 * @property usableW 让位后可用宽（px）；≤0 判塌陷。
 * @property usableH 让位后可用高（px）；≤0 判塌陷。
 * @property clamped 轴头或包边被钳制过。
 * @property collapsed 可用宽或高 ≤0，版心塌陷。
 */
data class RodInsets(
    val left: Double,
    val top: Double,
    val right: Double,
    val bottom: Double,
    val usableW: Double,
    val usableH: Double,
    val clamped: Boolean,
    val collapsed: Boolean,
)
