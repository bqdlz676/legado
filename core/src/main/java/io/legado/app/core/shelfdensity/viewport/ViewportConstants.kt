package io.legado.app.core.shelfdensity.viewport

/**
 * 可见窗口 · 常量档（纯 JVM，零 Android / ui / 系统钟依赖）。
 * 为什么集中在本件：吸附比例、窗口下限、容差都是可调口径，集中一处便于单测反例回源；
 * 本件只载不可变数值，不做窗口计算。
 */
object ViewportConstants {

    /** 有效窗口宽度下限：窗口宽 ≤ 此值视为布局未就绪，按数据不足处理。 */
    const val MIN_WINDOW_PX: Int = 1

    /** 半露吸附比例：书脊露出占自身宽度 ≥ 此值则吸附进窗口，否则吸附出窗口。 */
    const val HALF_REVEAL_RATIO: Float = 0.5f

    /** 浮点比较容差：露出比例由段宽 / 脊宽折算，存在除法舍入；阈值判定用此容差。 */
    const val VIEW_EPS: Float = 1e-6f
}
