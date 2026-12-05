package io.legado.app.ui.discover

/**
 * FU-249 发现页手卷（乙-6 发现页与导航，挂载 D21）。
 *
 * 〔职责〕横向手卷容器的宿主状态持有：六类卡槽位排布、装载三态兜底；视觉层只消费
 * [ScrollHostState]，不在本件内算坐标、不持 View、不 startActivity。
 *
 * 〔三态落点〕
 *  - 无数据（[ScrollPhase.EMPTY]）：手卷骨架 + 「暂无内容」文案，不渲染空白页；
 *  - 加载（[ScrollPhase.LOADING]）：骨架卡占位，等待装载回填；
 *  - 失败（[ScrollPhase.ERROR]）：骨架 + 明确原因 + 重试入口（副作用登记口回传装配层）。
 *
 * 〔边界〕本件不 import `android.*` / `androidx.*`；持久化与平台回调归装配层。
 * 与旧 `ui/main/discover` 目录下既有件并存，互不 import、不改写。
 */

/** 手卷装载阶段封闭集：无数据 / 加载 / 就绪 / 失败。 */
enum class ScrollPhase {
    /** 无数据：尚未装载或装载结果为空，画空态骨架。 */
    EMPTY,

    /** 加载中：骨架卡占位，等待回填，禁永久停留。 */
    LOADING,

    /** 就绪：卡槽位已上屏。 */
    READY,

    /** 失败：保留骨架，登记原因，给出重试入口。 */
    ERROR,
}

/**
 * 手卷内一张卡的槽位快照（纯引用，不持位图 / View）。
 *
 * @param id 槽位稳定标识，用于命中与复用。
 * @param title 卡标题。
 * @param empty 是否空态卡；空态卡仍占位，保证手卷长度稳定。
 */
data class ScrollCardSlot(
    val id: String,
    val title: String,
    val empty: Boolean,
)

/**
 * 手卷不可变快照：视觉层只读，不得就地改字段。
 *
 * @param slots 当前卡槽位顺序快照。
 * @param phase 装载阶段。
 * @param error 失败原因；非失败态为 null。
 */
data class ScrollHostState(
    val slots: List<ScrollCardSlot>,
    val phase: ScrollPhase,
    val error: String?,
)

/** 手卷用户 / 系统事件封闭集合；装配层翻译手势与回调后喂给 [ScrollHostStore]。 */
sealed interface ScrollHostAction {

    /** 发起首次装载，进入加载态。 */
    data object Load : ScrollHostAction

    /** 下拉刷新：回到加载态并登记刷新副作用。 */
    data object Refresh : ScrollHostAction

    /** 失败后重试：回到加载态并登记重试副作用。 */
    data object Retry : ScrollHostAction

    /** 装载成功：回填卡槽位；空清单落无数据态。 */
    data class Loaded(val slots: List<ScrollCardSlot>) : ScrollHostAction

    /** 装载失败：登记原因，落失败态。 */
    data class Failed(val message: String) : ScrollHostAction
}

/**
 * 副作用登记口：Host 不直接触发平台跳转 / 弹窗；装配层挂接具体实现，
 * 测试可挂记录桩断言重试 / 刷新被请求过。
 */
interface ScrollHostSideEffects {

    /** 请求重试（失败态入口）。 */
    fun onRetryRequested() {}

    /** 请求刷新（下拉刷新入口）。 */
    fun onRefreshRequested() {}
}

/**
 * 手卷状态持有与副作用登记。
 *
 * 纪律：不持 View、不 startActivity；所有平台动作经 [ScrollHostSideEffects] 口回传；
 * 状态迁移全部收口在 [dispatch]，外部只读 [state]。
 */
class ScrollHostStore(
    private val sideEffects: ScrollHostSideEffects? = null,
) {
    private var slots: List<ScrollCardSlot> = emptyList()
    private var phase: ScrollPhase = ScrollPhase.EMPTY
    private var error: String? = null

    /** 当前不可变快照。 */
    val state: ScrollHostState
        get() = ScrollHostState(slots = slots.toList(), phase = phase, error = error)

    /** 事件收口：迁移状态并按需登记副作用。 */
    fun dispatch(action: ScrollHostAction) {
        when (action) {
            ScrollHostAction.Load -> {
                phase = ScrollPhase.LOADING
                error = null
            }
            ScrollHostAction.Refresh -> {
                phase = ScrollPhase.LOADING
                error = null
                sideEffects?.onRefreshRequested()
            }
            ScrollHostAction.Retry -> {
                phase = ScrollPhase.LOADING
                error = null
                sideEffects?.onRetryRequested()
            }
            is ScrollHostAction.Loaded -> {
                slots = action.slots
                phase = if (action.slots.isEmpty()) ScrollPhase.EMPTY else ScrollPhase.READY
                error = null
            }
            is ScrollHostAction.Failed -> {
                phase = ScrollPhase.ERROR
                error = action.message
            }
        }
    }

    /** 三态落点：无数据。 */
    fun isEmpty(): Boolean = phase == ScrollPhase.EMPTY

    /** 三态落点：加载中。 */
    fun isLoading(): Boolean = phase == ScrollPhase.LOADING

    /** 三态落点：失败。 */
    fun isFailed(): Boolean = phase == ScrollPhase.ERROR

    /** 当前卡槽位数。 */
    fun slotCount(): Int = slots.size

    /** 最近失败原因；非失败态为 null。 */
    fun currentError(): String? = error
}
