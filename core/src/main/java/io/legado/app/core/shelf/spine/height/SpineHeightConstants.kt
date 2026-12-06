package io.legado.app.core.shelf.spine.height

/**
 * 书脊高度 · 常量档（纯 JVM，零 Android / ui / 时间依赖）。
 * 为什么集中在本件：脊高上下限、字数折算口径、对数压平基准都是可调口径，集中一处便于
 * 单测反例回源；本件只载不可变数值，不做计算、不读配置表。
 */
object SpineHeightConstants {

    /** 最小脊高（格）：空书 / 体量不足时回落此值；保证空书也有可见书脊，不留零高槽位。 */
    const val MIN_SPINE_HEIGHT: Float = 12f

    /** 最大脊高（格）：超长书脊高钳制上限；防止一本巨著顶破书架版面，越界一律钳回此值。 */
    const val MAX_SPINE_HEIGHT: Float = 96f

    /** 每页字数折算口径：页数缺省时按字数 / 此值折算等效页数；与阅读页排版每页容量同源。 */
    const val CHARS_PER_PAGE: Long = 1200L

    /** 基准页数：对数压平的满档锚点；达到此页数脊高映射到接近 MAX，超出部分由对数曲线收窄。 */
    const val REFERENCE_PAGES: Float = 800f

    /** 低档分界（格）：脊高 ≤ 此值归 LOW 档；档位仅作视觉分组标记，不驱动几何计算。 */
    const val LOW_BOUND: Float = 30f

    /** 高档分界（格）：脊高 > 此值归 TALL 档，落在 LOW_BOUND 与 TALL_BOUND 之间归 MID 档。 */
    const val TALL_BOUND: Float = 64f
}
