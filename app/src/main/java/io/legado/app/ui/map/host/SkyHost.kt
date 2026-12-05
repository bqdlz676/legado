package io.legado.app.ui.map.host

/**
 * FU-234 天球星空视图（乙-3 天球与历法盘，挂载 D17；规格 §FU-234，N-019 口径）。
 *
 * 三态（规格 §FU-234）：
 *  - 无数据（星表未装载）→ 画等距网格 + 提示；
 *  - 装载中 → 稀疏取 1/8 星；
 *  - 失败 → 网格 + 原因。
 *
 * Host 层只产出不可变 [SkyState] 与密封 [SkyHostAction]；[SkyStore] 不持 View、
 * 不 startActivity，GPU / 资源释放只登记为副作用由表现层执行。
 *
 * 依赖说明：规格标注依赖 FU-241（高程地形，既有件）；本宿主层不直调其 API，
 * 接缝以构造注入位保留，不在本件自造星表数据。
 */

/** 视图阶段：空 / 加载 / 就绪 / 失败。 */
enum class SkyPhase { EMPTY, LOADING, READY, FAILED }

/**
 * 天球视图不可变帧快照。
 *
 * @param ra 赤经（度，纯几何坐标，不做吸附）。
 * @param dec 赤纬（度）。
 * @param fov 视场角（度）。
 * @param visibleStars 当前帧可见星数；未装载 / 失败为 0。
 * @param phase 三态 + 就绪态封闭枚举。
 * @param message 空态提示或失败原因；就绪态为 null。
 */
data class SkyState(
    val ra: Float,
    val dec: Float,
    val fov: Float,
    val visibleStars: Int,
    val phase: SkyPhase,
    val message: String?,
) {
    companion object {
        /** 默认视场角（度）。 */
        const val DEFAULT_FOV: Float = 60f

        /** 星表未装载：等距网格 + 提示。 */
        fun empty(): SkyState = SkyState(
            ra = 0f,
            dec = 0f,
            fov = DEFAULT_FOV,
            visibleStars = 0,
            phase = SkyPhase.EMPTY,
            message = "星表未装载：先画等距网格",
        )

        /** 装载中：保留上一帧坐标，星数待装载完成回调回填。 */
        fun loading(previous: SkyState): SkyState = previous.copy(
            phase = SkyPhase.LOADING,
            message = "星表装载中：稀疏取 1/8 星",
        )

        /** 装载失败：网格 + 原因。 */
        fun failed(reason: String): SkyState = SkyState(
            ra = 0f,
            dec = 0f,
            fov = DEFAULT_FOV,
            visibleStars = 0,
            phase = SkyPhase.FAILED,
            message = reason,
        )
    }

    /** 非就绪态一律保留等距网格兜底，禁空白。 */
    val showGrid: Boolean get() = phase != SkyPhase.READY
}

/** 天球宿主动作密封面。 */
sealed interface SkyHostAction {
    /** 以给定赤经 / 赤纬 / 视场角聚焦。 */
    data class Focus(val ra: Float, val dec: Float, val fov: Float) : SkyHostAction

    /** 发起星表装载。 */
    data object LoadCatalog : SkyHostAction

    /** 装载成功，回写可见星数。 */
    data class CatalogReady(val visibleStars: Int) : SkyHostAction

    /** 装载失败：登记原因，落失败态。 */
    data class CatalogFailed(val reason: String) : SkyHostAction

    /** 切走时释放上一视图 GPU 资源（副作用登记，不持 View）。 */
    data object Release : SkyHostAction
}

/**
 * 天球视图状态持有与副作用登记。
 *
 * - 不持有任何 View / Context；不 startActivity；不读系统时钟。
 * - 观察者注册后随状态变更回调；副作用（GPU 释放等）只登记字符串台账，由表现层执行。
 */
class SkyStore {
    private var state: SkyState = SkyState.empty()
    private val observers: MutableList<(SkyState) -> Unit> = mutableListOf()
    private val sideEffects: MutableList<String> = mutableListOf()

    /** 当前帧快照。 */
    fun currentState(): SkyState = state

    /** 注册状态观察者；Store 不持有观察者的强引用以外的视图对象。 */
    fun registerObserver(observer: (SkyState) -> Unit) {
        observers.add(observer)
    }

    /** 已登记副作用台账（只读副本）。 */
    fun recordedSideEffects(): List<String> = sideEffects.toList()

    /** 动作收口入口。 */
    fun dispatch(action: SkyHostAction) {
        state = when (action) {
            is SkyHostAction.Focus -> state.copy(ra = action.ra, dec = action.dec, fov = action.fov)
            SkyHostAction.LoadCatalog -> SkyState.loading(state)
            is SkyHostAction.CatalogReady -> state.copy(
                phase = SkyPhase.READY,
                visibleStars = action.visibleStars,
                message = null,
            )
            is SkyHostAction.CatalogFailed -> SkyState.failed(action.reason)
            SkyHostAction.Release -> {
                sideEffects.add("release-sky-gpu")
                SkyState.empty()
            }
        }
        observers.forEach { it(state) }
    }

    /** 三态落点：无数据。 */
    fun isEmpty(): Boolean = state.phase == SkyPhase.EMPTY

    /** 三态落点：加载。 */
    fun isLoading(): Boolean = state.phase == SkyPhase.LOADING

    /** 三态落点：失败。 */
    fun isFailed(): Boolean = state.phase == SkyPhase.FAILED
}
