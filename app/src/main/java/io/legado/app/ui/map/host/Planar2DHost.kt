package io.legado.app.ui.map.host

/**
 * FU-231 2D 地图视图（乙-2 地图壳，挂载 D17；依赖 FU-115/116 已有）。
 *
 * 三态（规格 §FU-231）：
 *  - 无数据（地名为空）→ 画「绢帛空图 + 提示」；
 *  - 加载 → 骨架瓦片；
 *  - 失败 → 保留上一帧 + 角标。
 *
 * Host 层只产出不可变 [PlanarState] 与密封 [PlanarAction]；[PlanarStore] 不持 View、
 * 不 startActivity，上一帧由 Store 保留，渲染层只读取快照。
 */

/** 经纬度快照（不引入 Android `LatLng`），单位：度。 */
data class LatLng2(val lat: Double, val lon: Double)

/** 图上标记点。 */
data class Marker(val id: String, val title: String, val at: LatLng2)

/** 视图阶段：空 / 加载 / 就绪 / 失败。 */
enum class PlanarPhase { EMPTY, LOADING, READY, FAILED }

/** 2D 视图不可变帧快照。 */
data class PlanarState(
    val center: LatLng2,
    val zoom: Float,
    val markers: List<Marker>,
)

sealed interface PlanarAction {
    /** 发起一次以 [center] / [zoom] 为目标的装载。 */
    data class Load(val center: LatLng2, val zoom: Float) : PlanarAction
    /** 装载成功，回写标记集合。 */
    data class LoadSucceeded(val markers: List<Marker>) : PlanarAction
    /** 装载失败：保留上一帧，登记原因。 */
    data class LoadFailed(val reason: String) : PlanarAction
    /** 失败后重试：回到加载态。 */
    data object Retry : PlanarAction
    /** 清空地点（无数据态）。 */
    data object ClearPlace : PlanarAction
}

/** 空态提示文案（绢帛空图）。 */
const val PLANAR_EMPTY_HINT = "绢帛空图：地名未就绪"

/** 失败角标文案。 */
const val PLANAR_FAILED_BADGE = "瓦片加载失败"

/**
 * 2D 视图状态持有与副作用登记。失败时不回写当前帧，[lastGoodFrame] 保留上一就绪帧。
 */
class PlanarStore {
    private var frame: PlanarState = PlanarState(LatLng2(0.0, 0.0), 0f, emptyList())
    private var phase: PlanarPhase = PlanarPhase.EMPTY
    private var reason: String? = null
    private var lastGood: PlanarState? = null

    /** 当前帧快照（失败态为上一帧）。 */
    val state: PlanarState get() = frame

    /** 当前阶段。 */
    val currentPhase: PlanarPhase get() = phase

    /** 失败原因；非失败态为 null。 */
    val failureReason: String? get() = reason

    /** 最近一次就绪帧；从未成功过为 null。 */
    val lastGoodFrame: PlanarState? get() = lastGood

    fun dispatch(action: PlanarAction) {
        when (action) {
            is PlanarAction.Load -> {
                frame = PlanarState(action.center, action.zoom, emptyList())
                phase = PlanarPhase.LOADING
                reason = null
            }
            is PlanarAction.LoadSucceeded -> {
                frame = frame.copy(markers = action.markers.toList())
                lastGood = frame
                phase = PlanarPhase.READY
                reason = null
            }
            is PlanarAction.LoadFailed -> {
                // 保留上一帧：已有就绪帧则回挂到上一就绪帧，不回写本次空骨架；lastGood 不变。
                lastGood?.let { frame = it }
                phase = PlanarPhase.FAILED
                reason = action.reason
            }
            PlanarAction.Retry -> {
                phase = PlanarPhase.LOADING
                reason = null
            }
            PlanarAction.ClearPlace -> {
                frame = PlanarState(LatLng2(0.0, 0.0), 0f, emptyList())
                lastGood = null
                phase = PlanarPhase.EMPTY
                reason = null
            }
        }
    }

    /** 三态落点：无数据。 */
    fun isEmpty(): Boolean = phase == PlanarPhase.EMPTY

    /** 三态落点：加载。 */
    fun isLoading(): Boolean = phase == PlanarPhase.LOADING

    /** 三态落点：失败。 */
    fun isFailed(): Boolean = phase == PlanarPhase.FAILED
}
