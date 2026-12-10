package io.legado.app.core.a2.margin2

/**
 * 安全区避让（纯 JVM 内核，零平台依赖）。
 * 为什么扣减单独成件：安全区来自系统挖孔与手势带，是物理屏扣减；用户边距是纸面留白，
 * 两者在装配层再叠加，本件只给扣减后的可用尺寸。
 */
object Safe {

    /** 扣减后可用尺寸下限（px）；低于此值版面无落点，回落最小可用避免出现负宽高。 */
    const val MIN_USABLE: Float = 1f

    /**
     * 安全区回执（不可变纯数据）。
     * @param width 物理屏宽（px）。
     * @param height 物理屏高（px）。
     * @param notch 刘海 / 挖孔扣减宽（px）。
     * @param gesture 手势带扣减高（px）。
     * @param usableWidth 扣减后可用宽；回落 [MIN_USABLE]。
     * @param usableHeight 扣减后可用高；回落 [MIN_USABLE]。
     * @param invalid 物理尺寸非正 / 扣减值为负，或扣减后可用宽 ≤0；已回落最小可用。
     */
    data class SafeArea(
        val width: Float,
        val height: Float,
        val notch: Float,
        val gesture: Float,
        val usableWidth: Float,
        val usableHeight: Float,
        val invalid: Boolean,
    )

    /**
     * 收口安全区扣减。
     * @param width 屏宽；非有限或 ≤0 判 [SafeArea.invalid]。
     * @param height 屏高。
     * @param notch 刘海扣减；非有限或 <0 判 [SafeArea.invalid]。
     * @param gesture 手势带扣减；非有限或 <0 判 [SafeArea.invalid]。
     */
    fun resolve(width: Float, height: Float, notch: Float, gesture: Float): SafeArea {
        val badScreen = !width.isFinite() || !height.isFinite() || width <= 0f || height <= 0f
        val badCut = !notch.isFinite() || !gesture.isFinite() || notch < 0f || gesture < 0f
        if (badScreen || badCut) {
            return SafeArea(
                width = width, height = height, notch = notch, gesture = gesture,
                usableWidth = MIN_USABLE, usableHeight = MIN_USABLE, invalid = true,
            )
        }
        var usableWidth = width - notch
        var usableHeight = height - gesture
        // 扣减后宽 ≤0 是挖孔吃掉整屏宽，版面无落点；回落最小可用并标 invalid 交上层提示。
        val invalid = usableWidth <= 0f || usableHeight <= 0f
        if (invalid) {
            usableWidth = MIN_USABLE
            usableHeight = MIN_USABLE
        }
        return SafeArea(
            width = width, height = height, notch = notch, gesture = gesture,
            usableWidth = usableWidth, usableHeight = usableHeight, invalid = invalid,
        )
    }
}
