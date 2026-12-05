package io.legado.app.core.port

/**
 * FU-303 缩放宿主状态端口（core 纯 JVM 接缝；接口只给签名与契约，零实现）。
 *
 * 为什么需要它：双指捏合 / 双击放大时，「当前系数 + 指下聚焦点 + 上下限回弹」若由各视觉件
 * 各写一套钳位，图片视图、条漫列表、地球沙盘会各退各的限，纯 JVM 单测也无法固定越界回弹
 * 口径。本端口把「缩放意图 → 回弹后宿主快照」抽象出去：生产实现桥既有手势通道，测试落内存
 * 假件；调用方只认 [ZoomHostPort]，不直连具体视图类。
 *
 * 编排锚点（开写前 grep 命中的既有真实件；本端口只做状态快照出口，禁重写被调实现，R3）：
 *  - `app/src/main/java/io/legado/app/ui/widget/image/PhotoView.kt:49`
 *    `val MAX_SCALE = 2.5f` —— 图片视图默认上限；`:107` `mScaleCenter = PointF()` 聚焦点；
 *    `:135` `mMaxScale = MAX_SCALE` 初始化；`:183` `fun setMaxScale(maxScale: Float)`
 *    上限外部可注入（设置入口）；`:1242` `override fun onScale(detector)` 捏合回调；
 *    `:1250` `detector.focusX / focusY` 指下点。
 *  - `app/src/main/java/io/legado/app/ui/book/manga/recyclerview/WebtoonRecyclerView.kt:209`
 *    `fun onScale(scaleFactor: Float)`；`:211-214` `currentScale.coerceIn(MIN_RATE, ...)`
 *    钳位；`:387-389` `MIN_RATE = 0.5f / DEFAULT_RATE = 1f / MAX_SCALE_RATE = 3f`。
 *  - `core/src/main/java/io/legado/app/core/zoom/PinchZoomResolver.kt:24-27`
 *    `MIN_FACTOR / MAX_FACTOR` 档位求解上下限口径。
 *  - `core/src/main/java/io/legado/app/core/compute/ScrollZoomContract.kt`
 *    卷轴无极缩放决策内核（吸附 / 回弹幅度 / 节流）。
 *
 * 分工边界（R5 查重留痕）：`core/zoom/PinchZoomResolver.kt` 与 `ScrollZoomContract` 是档位吸附、回弹
 * 幅度、节流的纯规则内核，不持宿主快照；既有 `*HostPort` 系列（Fold / Select / Turn / Ink /
 * Empty）各管掀角 / 选区 / 翻页 / 墨水 / 空态宿主，与缩放宿主不同域。本端口只承「系数 +
 * 聚焦点」快照并把越界系数回弹到设置上下限，不重算吸附曲线、不接管手势采样。
 *
 * 口径：上下限由设置在装配层注入 [ZoomBounds]；越界回弹 = 系数钳在 [min, max]，不保留越界
 * 中间值；聚焦点为视图内归一坐标（x / y ∈ [0,1]），不携平台 `PointF` 句柄。
 *
 * 边界：
 *  - 坏配置（下限 > 上限）按上下限同值收束到下限；系数 `NaN` / `Infinite` 回落默认 1。
 *  - 查无手势上下文不抛异常穿透；快照恒不可变。
 *  - 零平台包 / ui 包依赖：本文件不引用 `android.*` 与 `io.legado.app.ui.*`。
 */
interface ZoomHostPort {

    /** 当前缩放宿主快照；不可变，视觉侧只读它消费。 */
    fun snapshot(): ZoomHostState

    /**
     * 灌入一次缩放意图，返回回弹后的宿主快照。
     *
     * @param targetScale 目标系数（未钳位）；越 [bounds] 上下限回弹到端点。
     * @param focusedPoint 本次缩放手势指下点；见 [FocusPoint]。
     * @param bounds 设置给出的缩放上下限；见 [ZoomBounds]。
     * @return 回弹后的 [ZoomHostState]；不记录越界中间系数。
     */
    fun apply(targetScale: Float, focusedPoint: FocusPoint, bounds: ZoomBounds): ZoomHostState
}

/**
 * 聚焦点（视图内归一坐标，纯数据；不携平台句柄）。
 *
 * @param x 水平归一坐标；0 = 左缘，1 = 右缘。
 * @param y 垂直归一坐标；0 = 上缘，1 = 下缘。
 */
data class FocusPoint(val x: Float, val y: Float)

/**
 * 缩放上下限（来自设置；装配层从设置读出后注入，端口内不读 SharedPreferences）。
 *
 * @param minScale 系数下限；小于等于 0 属坏配置，由规则收束到 1。
 * @param maxScale 系数上限；下限 > 上限时按上下限同值收口。
 */
data class ZoomBounds(val minScale: Float, val maxScale: Float)

/**
 * 缩放宿主快照（不可变纯数据，不携平台句柄）。
 *
 * @param scale 回弹后系数；闭区间 [bounds.minScale, bounds.maxScale]。
 * @param focusedPoint 本次缩放手势指下点；见 [FocusPoint]。
 */
data class ZoomHostState(
    val scale: Float,
    val focusedPoint: FocusPoint,
)

/**
 * 缩放回弹纯规则（core 纯 JVM，无时钟 / 无 IO）。供端口假件与适配器共用同一套钳位口径。
 */
object ZoomHostRules {

    /** 默认系数；坏系数（NaN / Infinite）回落到此值。 */
    const val DEFAULT_SCALE: Float = 1f

    /**
     * 把目标系数回弹到设置上下限内。
     *
     * @param target 未钳位系数；NaN / Infinite 回落 [DEFAULT_SCALE]。
     * @param bounds 设置上下限；下限 > 上限按同值收口；下限 ≤ 0 抬到 1。
     */
    fun clampScale(target: Float, bounds: ZoomBounds): Float {
        if (target.isNaN() || target.isInfinite()) return DEFAULT_SCALE
        val min = if (bounds.minScale <= 0f) DEFAULT_SCALE else bounds.minScale
        val max = if (bounds.maxScale < min) min else bounds.maxScale
        return target.coerceIn(min, max)
    }
}
