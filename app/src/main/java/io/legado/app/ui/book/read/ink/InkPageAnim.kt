package io.legado.app.ui.book.read.ink

import kotlin.math.hypot

/**
 * 落文 · 翻页动画枚举与状态机口径（纯 JVM，可离线单测）。
 *
 * 对齐旧保留件 `io.legado.app.constant.PageAnim`（基线 a9cae579d PageAnim.kt）与
 * `ReadView.upPageAnim` 委托装配（ReadView.kt:979-1019）：
 *
 * | Ink 枚举     | 旧 code | 旧 PageDelegate            | 交互口径 |
 * |--------------|---------|----------------------------|----------|
 * | [Cover]      | 0       | CoverPageDelegate          | 覆盖：下一页从右向左盖上来，当前页留在底层，右侧带渐隐阴影 |
 * | [Slide]      | 1       | SlidePageDelegate          | 滑动：两页整体横向平移，跟随手指位移，松手按速度 / 位移决定翻页或回退 |
 * | [Simulation] | 2       | SimulationPageDelegate     | 仿真：书页贝塞尔掀角，角点取最近屏幕角，阴影沿折线渐变 |
 * | [Scroll]     | 3       | ScrollPageDelegate         | 上下连续滚动：垂直拖动 + 惯性 fling，不是整页翻页 |
 * | [None]       | 4       | NoAnimPageDelegate         | 无动画：直接换页，不跑 Scroller / 不绘制过渡 |
 *
 * 说明：任务清单把“上下 / 滚动”并列为两档，但基线代码枚举只有上述五种——
 * “上下”即 [Scroll] 的垂直连续滚动；横向翻页形态由 Cover/Slide/Simulation 承担。
 * 本枚举不新增旧实现不存在的第六种动画。
 *
 * 不变式：
 *  - 纯数据 + 纯派生，不 import MotionEvent / Canvas / Scroller；动画仍由保留件 PageDelegate 执行，
 *    本件只给壳层选用哪一种、以及仿真掀角所需的纯几何参数；
 *  - 未知 code 回落 [None]（对齐 ReadView.kt:1003 的 else 分支），不抛异常。
 */
enum class InkPageAnim(
    /** 旧 PageAnim code（对齐 PageAnim 常量）。 */
    val code: Int,
    /** 是否连续滚动形态（ScrollPageDelegate 分支口径，ReadView.kt:980）。 */
    val isContinuousScroll: Boolean,
) {
    /** 覆盖翻页。 */
    Cover(0, isContinuousScroll = false),

    /** 滑动翻页。 */
    Slide(1, isContinuousScroll = false),

    /** 仿真掀角。 */
    Simulation(2, isContinuousScroll = false),

    /** 上下连续滚动。 */
    Scroll(3, isContinuousScroll = true),

    /** 无动画。 */
    None(4, isContinuousScroll = false);

    companion object {
        /** 旧 code → 枚举；未收录 code 回落 [None]，不造新动画档。 */
        fun fromCode(code: Int): InkPageAnim = entries.firstOrNull { it.code == code } ?: None

        /** 壳层当前选用的动画是否连续滚动（喂给保留件 curPage.setIsScroll 口径）。 */
        fun isScrollFor(code: Int): Boolean = fromCode(code).isContinuousScroll
    }
}

/**
 * 仿真翻页掀角角点（纯几何，对齐 SimulationPageDelegate.calcCornerXY，
 * 基线 SimulationPageDelegate.kt:513-517）。
 *
 * 旧实现按触点相对屏幕中线归属四个角之一：
 *  - x ≤ 宽/2 → 角在左（角点 x=0），否则在右（角点 x=viewWidth）；
 *  - y ≤ 高/2 → 角在上（角点 y=0），否则在下（角点 y=viewHeight）；
 *  - 右上 / 左下为“对角”形态（mIsRtOrLb），影响阴影折线方向。
 */
data class PeelCorner(
    /** 角点 x（px，0 或屏宽）。 */
    val cornerX: Float,
    /** 角点 y（px，0 或屏高）。 */
    val cornerY: Float,
    /** 是否右上 / 左下对角形态。 */
    val rightTopOrLeftBottom: Boolean,
)

/** 仿真翻页纯几何参数（角点 + 最长对角线长度）。 */
object PeelGeometry {

    /** 屏内最长对角线（旧 mMaxLength = hypot(viewWidth, viewHeight)，SimulationPageDelegate.kt:82,162）。 */
    fun maxDiagonal(width: Float, height: Float): Float =
        hypot(width.toDouble(), height.toDouble()).toFloat()

    /**
     * 由触点与屏尺寸算掀角角点。退化尺寸（宽/高 ≤0）回落左上角，不抛异常。
     */
    fun peelCorner(x: Float, y: Float, width: Float, height: Float): PeelCorner {
        if (width <= 0f || height <= 0f) {
            return PeelCorner(0f, 0f, rightTopOrLeftBottom = false)
        }
        val cornerX = if (x <= width / 2f) 0f else width
        val cornerY = if (y <= height / 2f) 0f else height
        val rightTop = cornerX == width && cornerY == 0f
        val leftBottom = cornerX == 0f && cornerY == height
        return PeelCorner(cornerX, cornerY, rightTop || leftBottom)
    }
}

/**
 * 翻页动画时长 / 速度口径（对齐旧 ReadView.defaultAnimationSpeed = 300，ReadView.kt:151）。
 * 保留件 startScroll 按位移比例折算时长（PageDelegate.kt:72-82）；壳层默认动画速度取此值。
 */
object AnimTiming {
    /** 默认翻页动画速度档位（ms，喂 nextPageByAnim / prevPageByAnim）。 */
    const val DEFAULT_ANIMATION_SPEED = 300

    /** 自动翻页间隔换算：秒 → 帧延时毫秒（对齐 AutoPager，ReadBookConfig.autoReadSpeed * 1000L）。 */
    fun autoPageDelayMillis(seconds: Int): Long = seconds.coerceAtLeast(1) * 1000L
}
