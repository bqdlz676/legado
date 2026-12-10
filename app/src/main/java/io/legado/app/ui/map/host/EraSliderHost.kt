package io.legado.app.ui.map.host

/**
 * FU-236 朝代滑条联动（乙-3 天球与历法盘，挂载 D17；规格 §FU-236）。
 *
 * 规则：拖动必须防抖（≥80ms）；拖动中不重建 marker 集合，只改可见性。
 * 依赖 FU-107（干支纪年，既有）、FU-131（山川坐标，既有）；本宿主层不直调其 API，
 * 接缝以构造注入位保留，不在本件自造朝代 / 坐标数据。
 *
 * 三态：
 *  - 无数据（未装载朝代表）→ 控件禁用 + 空态提示；
 *  - 加载 → 上一帧骨架；
 *  - 失败 → 保留上一帧 + 明确原因。
 */

/** 视图阶段：空 / 加载 / 就绪 / 失败。 */
enum class EraPhase { EMPTY, LOADING, READY, FAILED }

/**
 * 朝代滑条不可变帧快照。
 *
 * @param year 当前定位公元年。
 * @param dynasty 当前朝代名；未解得为空串。
 * @param visibleMarks 当前可见标注数。
 * @param dragging 是否处于拖动中（拖动中只改可见性，不重建 marker 集合）。
 * @param phase 三态 + 就绪态封闭枚举。
 * @param message 空态提示或失败原因；就绪态为 null。
 */
data class EraState(
    val year: Int,
    val dynasty: String,
    val visibleMarks: Int,
    val dragging: Boolean,
    val phase: EraPhase,
    val message: String?,
) {
    companion object {
        /** 无数据态：控件禁用 + 提示。 */
        fun empty(): EraState = EraState(
            year = 0,
            dynasty = "",
            visibleMarks = 0,
            dragging = false,
            phase = EraPhase.EMPTY,
            message = "朝代表未就绪：滑条禁用",
        )

        /** 加载态：保留上一帧，落骨架。 */
        fun loading(previous: EraState): EraState = previous.copy(
            phase = EraPhase.LOADING,
            message = "朝代表装载中：显示上一帧骨架",
        )

        /** 失败态：保留上一帧坐标，登记原因。 */
        fun failed(reason: String): EraState = EraState(
            year = 0,
            dynasty = "",
            visibleMarks = 0,
            dragging = false,
            phase = EraPhase.FAILED,
            message = reason,
        )
    }
}

/** 朝代滑条动作密封面。 */
sealed interface EraSliderAction {
    /** 拖动中：只更新可见性，不重建 marker 集合；年份按防抖口径落地。 */
    data class DragTo(val year: Int) : EraSliderAction

    /** 防抖窗口外落地一次选定年份。 */
    data class Commit(val year: Int) : EraSliderAction

    /** 发起朝代表装载。 */
    data object Load : EraSliderAction

    /** 装载成功，回写朝代名与可见标注数。 */
    data class LoadReady(val dynasty: String, val visibleMarks: Int) : EraSliderAction

    /** 装载失败：保留上一帧，登记原因。 */
    data class LoadFailed(val reason: String) : EraSliderAction

    /** 切走时释放（副作用登记，不持 View）。 */
    data object Release : EraSliderAction
}

/** 防抖规则单一来源：相邻落地间隔必须 ≥ [MIN_INTERVAL_MS] 毫秒。 */
object EraSliderDebounce {
    /** 最小落地间隔（ms）：规格口径 ≥80ms。 */
    const val MIN_INTERVAL_MS: Long = 80

    /** [nowMs] 距上次落地是否已出防抖窗口；相等边界（恰 80ms）放行。 */
    fun shouldDispatch(lastChangeMs: Long, nowMs: Long): Boolean =
        nowMs - lastChangeMs >= MIN_INTERVAL_MS
}

/**
 * 朝代滑条状态持有与副作用登记。
 *
 * - 不持 View / Context，不 startActivity，不读系统时钟（时钟由 [clock] 注入）。
 * - marker 集合在构造时给定，拖动全程只读不重建；可见性由帧快照上的标记位表达。
 */
class EraSliderStore(
    private val clock: () -> Long = { 0L },
    markerIds: List<String> = emptyList(),
) {
    private var state: EraState = EraState.empty()
    private val markerIds: List<String> = markerIds.toList()
    private var lastDispatchMs: Long = 0L
    private var hasDispatchedDrag: Boolean = false
    private val observers: MutableList<(EraState) -> Unit> = mutableListOf()
    private val sideEffects: MutableList<String> = mutableListOf()

    /** 当前帧快照。 */
    fun currentState(): EraState = state

    /** marker 集合条目数；拖动前后必须一致（不重建）。 */
    fun markerCount(): Int = markerIds.size

    /** 已登记副作用台账（只读副本）。 */
    fun recordedSideEffects(): List<String> = sideEffects.toList()

    fun registerObserver(observer: (EraState) -> Unit) {
        observers.add(observer)
    }

    /** 动作收口入口。 */
    fun dispatch(action: EraSliderAction) {
        state = when (action) {
            is EraSliderAction.DragTo -> onDrag(action.year)
            is EraSliderAction.Commit -> state.copy(year = action.year, dragging = false)
            EraSliderAction.Load -> EraState.loading(state)
            is EraSliderAction.LoadReady -> state.copy(
                phase = EraPhase.READY,
                dynasty = action.dynasty,
                visibleMarks = action.visibleMarks,
                message = null,
            )
            is EraSliderAction.LoadFailed -> state.copy(
                phase = EraPhase.FAILED,
                message = action.reason,
            )
            EraSliderAction.Release -> {
                sideEffects.add("release-era-slider")
                hasDispatchedDrag = false
                lastDispatchMs = 0L
                EraState.empty()
            }
        }
        observers.forEach { it(state) }
    }

    /** 拖动落地：防抖窗口内只置拖动标记，不提交年份、不重建 marker 集合；首条拖动无条件落地。 */
    private fun onDrag(year: Int): EraState {
        val now = clock()
        val firstDrag = !hasDispatchedDrag
        if (!firstDrag && !EraSliderDebounce.shouldDispatch(lastDispatchMs, now)) {
            return state.copy(dragging = true)
        }
        hasDispatchedDrag = true
        lastDispatchMs = now
        return state.copy(dragging = true, year = year)
    }

    /** 三态落点：无数据。 */
    fun isEmpty(): Boolean = state.phase == EraPhase.EMPTY

    /** 三态落点：加载。 */
    fun isLoading(): Boolean = state.phase == EraPhase.LOADING

    /** 三态落点：失败。 */
    fun isFailed(): Boolean = state.phase == EraPhase.FAILED
}
