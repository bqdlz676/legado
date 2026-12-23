package io.legado.app.core.progressbar.hover

/**
 * 悬停反查口径策略（不可变纯数据）。
 *
 * 为什么独立成件：命中容差、越界是否回最近章都是可配置规则，集中一处定义，避免反查
 * 分支里散落魔法数；同一策略贯穿二分定位、边界回退全流程，口径一致可复核。
 *
 * @param tolerance 命中容差（归一化坐标）：落点距章节端点在容差内仍判落在该章。
 * 浮点容差说明：章节边界由字数比例除法得到，末位有抖动；用小阈值判端点命中而非
 * 精确相等，避免边界点因抖动落进章间空隙。
 * @param fallbackToNearest 越界 / 章间空隙是否回退最近章：true 时回退最近参照并标记
 * fallback；false 时空隙落点判未命中，返回空身份。
 */
data class HoverPolicy(
    val tolerance: Float,
    val fallbackToNearest: Boolean,
) {
    companion object {
        /** 缺省容差：1e-6f，仅吸收除法末位抖动，不放宽可见命中区间。 */
        const val DEFAULT_TOLERANCE: Float = 1e-6f

        /** 缺省回退：悬停越界给最近章名，避免弹窗空白态。 */
        const val DEFAULT_FALLBACK_NEAREST: Boolean = true

        /** 缺省策略工厂：调用方无需逐个填默认值。 */
        fun defaultPolicy(): HoverPolicy =
            HoverPolicy(
                tolerance = DEFAULT_TOLERANCE,
                fallbackToNearest = DEFAULT_FALLBACK_NEAREST,
            )
    }
}
