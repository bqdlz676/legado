package io.legado.app.ui.map.host

/**
 * FU-230 地图单壳切换（乙-2 地图壳，挂载 D17）。
 *
 * 规则（规格 §FU-230）：三视图 [MapView.Planar2D] / [MapView.Globe3D] / [MapView.Sky]
 * 共用**一个**宿主壳，切换不重建 Activity；切走时释放上一视图的 GPU 资源，
 * 与 FU-503 [GpuForegroundGate] 互斥联动。
 *
 * Host 层只产出不可变 [MapShellState] 与密封 [MapShellAction]；[MapShellStore] 不持 View、
 * 不 startActivity，GPU 申请 / 释放只通过 [GpuForegroundGate] 端口登记。
 */

/** 壳内三视图。 */
sealed interface MapView {
    object Planar2D : MapView
    object Globe3D : MapView
    object Sky : MapView
}

/** 地图壳不可变快照。 */
data class MapShellState(
    val view: MapView = MapView.Planar2D,
    val layers: Set<Layer> = emptySet(),
    val busy: Boolean = false,
    val error: String? = null,
)

sealed interface MapShellAction {
    /** 切换壳内视图；切走时释放上一视图 GPU 资源。 */
    data class Switch(val view: MapView) : MapShellAction
    /** 套用可见图层集合。 */
    data class ApplyLayers(val layers: Set<Layer>) : MapShellAction
    /** 当前视图开始装载（加载态落点）。 */
    data object BeginLoad : MapShellAction
    /** 当前视图装载成功。 */
    data object LoadSucceeded : MapShellAction
    /** 当前视图装载失败：登记原因，保留上一壳。 */
    data class LoadFailed(val reason: String) : MapShellAction
    /** 清除失败提示。 */
    data object ClearError : MapShellAction
}

/** GPU 被占用时的降级文案。 */
const val MAP_SHELL_DEGRADED_MESSAGE = "GPU 前台被占用，已降级静态帧"

/**
 * 地图壳状态持有与副作用登记。
 *
 * @param gate FU-503 互斥门；注入后切换走「释放上一视图 → 申请新视图」的互斥链路，
 *             未注入时为纯状态骨架（测试 / 预览用）。
 */
class MapShellStore(
    private val gate: GpuForegroundGate? = null,
) {
    private var current: MapShellState = MapShellState()
    private val releasedViews: MutableList<MapView> = mutableListOf()
    private val acquireLog: MutableList<String> = mutableListOf()
    private val releaseCallbacks: MutableList<(MapView) -> Unit> = mutableListOf()

    init {
        gate?.let { g ->
            g.acquire(ownerOf(current.view))
            acquireLog += ownerOf(current.view)
        }
    }

    /** 当前不可变快照。 */
    val state: MapShellState get() = current

    /** 视图 → GPU 持有方 owner 标识。 */
    fun ownerOf(view: MapView): String = when (view) {
        MapView.Planar2D -> "map-shell:Planar2D"
        MapView.Globe3D -> "map-shell:Globe3D"
        MapView.Sky -> "map-shell:Sky"
    }

    /** 登记视图释放回调（副作用登记，回调参数为被切走的视图）。 */
    fun registerViewReleaseCallback(callback: (MapView) -> Unit) {
        releaseCallbacks += callback
    }

    fun dispatch(action: MapShellAction) {
        when (action) {
            is MapShellAction.Switch -> switchTo(action.view)
            is MapShellAction.ApplyLayers ->
                current = current.copy(layers = action.layers.toSet())
            MapShellAction.BeginLoad ->
                current = current.copy(busy = true, error = null)
            MapShellAction.LoadSucceeded ->
                current = current.copy(busy = false, error = null)
            is MapShellAction.LoadFailed ->
                current = current.copy(busy = false, error = action.reason)
            MapShellAction.ClearError ->
                current = current.copy(error = null)
        }
    }

    private fun switchTo(target: MapView) {
        val previous = current.view
        if (previous == target) return

        // 1. 释放上一视图 GPU 资源（FU-503 互斥联动）
        gate?.release(ownerOf(previous))
        releasedViews += previous
        releaseCallbacks.forEach { it(previous) }

        // 2. 申请新视图持有；被拒绝时留在原壳并降级静态帧，不崩溃、不重建 Activity
        val acquired = gate?.acquire(ownerOf(target)) ?: true
        acquireLog += ownerOf(target)
        current = if (acquired) {
            current.copy(view = target, busy = true, error = null)
        } else {
            current.copy(busy = false, error = MAP_SHELL_DEGRADED_MESSAGE)
        }
    }

    /** 三态落点：无数据（未装载任何视图数据，图层为空、无错误）。 */
    fun isEmpty(): Boolean =
        !current.busy && current.error == null && current.layers.isEmpty()

    /** 三态落点：加载。 */
    fun isLoading(): Boolean = current.busy

    /** 三态落点：失败。 */
    fun isFailed(): Boolean = current.error != null

    /** 已被切走并释放 GPU 的视图轨迹（按切换顺序）。 */
    fun releasedViews(): List<MapView> = releasedViews.toList()

    /** 最近一次被释放的视图；无切换为 null。 */
    fun lastReleasedView(): MapView? = releasedViews.lastOrNull()

    /** GPU 申请 owner 轨迹（含初始持有）。 */
    fun acquireAttempts(): List<String> = acquireLog.toList()
}
