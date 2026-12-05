package io.legado.app.port

import io.legado.app.core.port.FocusPoint
import io.legado.app.core.port.ZoomBounds
import io.legado.app.core.port.ZoomHostPort
import io.legado.app.core.port.ZoomHostRules
import io.legado.app.core.port.ZoomHostState

/**
 * [ZoomHostPort] 的生产默认实现（app 接线层；本类是该端口唯一实现类，R4）。
 *
 * 职责边界：只做缩放意图 → 回弹快照的接线，不在本类内重算档位吸附 / 回弹幅度曲线（R3）。
 * 被调既有件锚点（开写前 grep 命中的真实件，禁止编造方法名）：
 *  - `app/src/main/java/io/legado/app/ui/widget/image/PhotoView.kt:183`
 *    `fun setMaxScale(maxScale: Float)` —— 图片视图上限外部注入入口；`:1242`
 *    `override fun onScale(detector: ScaleGestureDetector)` 捏合回调；`:1250`
 *    `detector.focusX / focusY` 指下点。
 *  - `app/src/main/java/io/legado/app/ui/book/manga/recyclerview/WebtoonRecyclerView.kt:209`
 *    `fun onScale(scaleFactor: Float)`；`:211-214` `coerceIn(MIN_RATE, MAX_SCALE_RATE)`
 *    既有钳位；`:387` `MIN_RATE = 0.5f` 下限为私有常量，无设置读取入口。
 *  - `core/src/main/java/io/legado/app/core/zoom/PinchZoomResolver.kt:24-27`
 *    `MIN_FACTOR / MAX_FACTOR` 档位求解上下限口径（规则内核，不改其签名）。
 *
 * 为什么构造注入 [boundsProvider] 而不在本类直连设置存储：保持适配器可在纯 JVM 环境装配
 * 测试；设置读取推迟到启动接线层，lambda 内才允许读既有设置件。上下限口径由
 * [ZoomHostRules.clampScale] 统一回弹，适配器不另立第二套钳位数。
 *
 * 〔未命中显式失败〕下限设置槽在既有件无先例：PhotoView 仅暴露上限 setter，条漫下限是私有
 * 常量；下限取值接线留 TODO(R3)。在槽位接通前 [minBoundWired] 显式为 `false`，不冒充已读
 * 设置；本类不自造下限持久化。
 */
class ZoomHostPortAdapter(
    private val delegate: ZoomHostPort,
    private val boundsProvider: () -> ZoomBounds,
) : ZoomHostPort by delegate {

    /** 下限设置槽是否已接通既有设置件；未接通显式为 `false`（TODO(R3)）。 */
    val minBoundWired: Boolean = false

    /** 当前快照透出给视觉层；口径与端口一致。 */
    fun currentState(): ZoomHostState = delegate.snapshot()

    /**
     * 按设置上下限回弹一次缩放意图。
     *
     * @param targetScale 未钳位目标系数。
     * @param focusedPoint 指下点（归一坐标）。
     * @return 回弹后快照；上下限取自 [boundsProvider]。
     */
    fun applyWithSettings(
        targetScale: Float,
        focusedPoint: FocusPoint,
    ): ZoomHostState {
        val bounds = boundsProvider()
        val safeScale = ZoomHostRules.clampScale(targetScale, bounds)
        return delegate.apply(safeScale, focusedPoint, bounds)
    }
}
