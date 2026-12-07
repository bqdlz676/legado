package io.legado.app.core.progressbar.fill

/**
 * 分段填充口径策略（不可变纯数据）。
 *
 * 为什么独立成件：溢出钳制开关、浮点容差集中此处定义，避免组合分支里散落魔法数；
 * 同一策略贯穿钳制、分段全流程，口径一致可复核。
 *
 * @param clampToBounds 跨卷溢出钳制开关：true 时阅读落点越出全书边界（负进度、超出末章）
 * 收回到 0 / 1；false 时越界落点判脏，整段回空态并留痕。
 * @param tolerance 浮点容差（归一化坐标）：落点距 0 或 1 在容差内视为贴边，归并成单段。
 * 浮点容差说明：落点由字数比例除法得到，末位有抖动；用小阈值判贴边而非 == 0f / == 1f，
 * 避免贴边书拆成一条极短幽灵段。
 */
data class FillPolicy(
    val clampToBounds: Boolean,
    val tolerance: Float,
) {
    companion object {
        /** 缺省钳制：阅读位置跨卷溢出时收回边界，不把进度条画到条外。 */
        const val DEFAULT_CLAMP_TO_BOUNDS: Boolean = true

        /** 缺省容差：1e-6f，远小于像素粒度，仅吸收除法末位抖动。 */
        const val DEFAULT_TOLERANCE: Float = 1e-6f

        /** 缺省策略工厂：调用方无需逐个填默认值。 */
        fun defaultPolicy(): FillPolicy =
            FillPolicy(
                clampToBounds = DEFAULT_CLAMP_TO_BOUNDS,
                tolerance = DEFAULT_TOLERANCE,
            )
    }
}
