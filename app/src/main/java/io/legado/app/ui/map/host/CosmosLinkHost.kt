package io.legado.app.ui.map.host

import io.legado.app.core.sky.MonthLingCompute2
import io.legado.app.core.sky.MonthLingContract2
import io.legado.app.help.artifact.registry.ArtifactRegistry

/**
 * FU-240 宇宙观双向闭环（乙-3 天球与历法盘，挂载 D17；规格 §FU-240）。
 *
 * 双向规则：
 *  - 从历法盘点入 → 天球定位到对应星区；
 *  - 从天球选星 → 回历法盘高亮当日节卦。
 * 双向都必须「状态可回溯」：返回键回到进入前状态（[CosmosLinkStore.back] 弹回上一快照）。
 *
 * 依赖：FU-237 [MonthLingCompute2]（月令纯算，甲-3 已落地）；FU-129 神仙注册
 * （[ArtifactRegistry.byId]，既有注册表只读查询）。本件不持 View、不 startActivity。
 */

/** 闭环方向：未进入 / 自历法盘进入 / 自天球选星。 */
enum class CosmosDirection { IDLE, FROM_DIAL, FROM_SKY }

/** 视图阶段：空 / 加载 / 就绪 / 失败。 */
enum class CosmosPhase { EMPTY, LOADING, READY, FAILED }

/** 可回溯快照：一次跨向跳转前的完整帧状态。 */
data class CosmosSnapshot(
    val direction: CosmosDirection,
    val dialYear: Int,
    val dialMonth: Int,
    val dialDay: Int,
    val focusedSector: String?,
    val highlightedGua: String?,
)

/**
 * 双向闭环不可变帧快照。
 *
 * @param direction 当前闭环方向。
 * @param dialYear 当前历法盘定位年。
 * @param dialMonth 当前历法盘定位月。
 * @param dialDay 当前历法盘定位日。
 * @param focusedSector 天球聚焦星区；未聚焦为 null。
 * @param highlightedGua 历法盘高亮节卦；未高亮为 null。
 * @param backStack 回溯栈（进入前快照序列，只读副本）。
 * @param deityAvailable FU-129 神仙注册是否登记在册。
 * @param phase 三态 + 就绪态封闭枚举。
 * @param message 空态提示或失败原因；就绪态为 null。
 */
data class CosmosLinkState(
    val direction: CosmosDirection,
    val dialYear: Int,
    val dialMonth: Int,
    val dialDay: Int,
    val focusedSector: String?,
    val highlightedGua: String?,
    val backStack: List<CosmosSnapshot>,
    val deityAvailable: Boolean,
    val phase: CosmosPhase,
    val message: String?,
) {
    companion object {
        /** 初始未进入态。 */
        fun idle(): CosmosLinkState = CosmosLinkState(
            direction = CosmosDirection.IDLE,
            dialYear = 0,
            dialMonth = 0,
            dialDay = 0,
            focusedSector = null,
            highlightedGua = null,
            backStack = emptyList(),
            deityAvailable = false,
            phase = CosmosPhase.EMPTY,
            message = "宇宙观闭环未进入",
        )
    }
}

/** 双向闭环动作密封面。 */
sealed interface CosmosLinkAction {
    /** 发起装载：核对 FU-129 神仙注册在册状态。 */
    data object Load : CosmosLinkAction

    /** 装载失败：登记原因，落失败态。 */
    data class LoadFailed(val reason: String) : CosmosLinkAction

    /** 自历法盘进入：天球定位到对应星区。 */
    data class EnterFromDial(val year: Int, val month: Int, val day: Int) : CosmosLinkAction

    /** 自天球选星：回历法盘高亮当日节卦。 */
    data class SelectStar(val sectorId: String) : CosmosLinkAction

    /** 返回键：弹回进入前快照（状态可回溯）。 */
    data object Back : CosmosLinkAction

    /** 退出闭环：清空回溯栈，回到未进入态。 */
    data object Reset : CosmosLinkAction
}

/**
 * 双向闭环状态持有与副作用登记。
 *
 * - 不持 View / Context，不 startActivity；不读系统时钟。
 * - 每次跨向跳转先压入当前快照；[back] 弹栈恢复，保证返回键回到进入前状态。
 */
class CosmosLinkStore(
    private val compute: MonthLingCompute2 = MonthLingCompute2,
    private val deityLookup: () -> Boolean = { ArtifactRegistry.byId("deity") != null },
) {
    private var state: CosmosLinkState = CosmosLinkState.idle()
    private val observers: MutableList<(CosmosLinkState) -> Unit> = mutableListOf()
    private val sideEffects: MutableList<String> = mutableListOf()

    /** 当前帧快照。 */
    fun currentState(): CosmosLinkState = state

    fun registerObserver(observer: (CosmosLinkState) -> Unit) {
        observers.add(observer)
    }

    /** 已登记副作用台账（只读副本）。 */
    fun recordedSideEffects(): List<String> = sideEffects.toList()

    /** 动作收口入口。 */
    fun dispatch(action: CosmosLinkAction) {
        state = when (action) {
            CosmosLinkAction.Load -> onLoad()
            is CosmosLinkAction.LoadFailed -> state.copy(
                phase = CosmosPhase.FAILED,
                message = action.reason,
            )
            is CosmosLinkAction.EnterFromDial -> onEnterFromDial(action.year, action.month, action.day)
            is CosmosLinkAction.SelectStar -> onSelectStar(action.sectorId)
            CosmosLinkAction.Back -> onBack()
            CosmosLinkAction.Reset -> {
                sideEffects.add("reset-cosmos-link")
                CosmosLinkState.idle()
            }
        }
        observers.forEach { it(state) }
    }

    /** 装载：核对神仙注册在册状态；注册缺失落空态提示，不造数冒充。 */
    private fun onLoad(): CosmosLinkState {
        val available = deityLookup()
        return if (available) {
            state.copy(deityAvailable = true, phase = CosmosPhase.READY, message = null)
        } else {
            state.copy(
                phase = CosmosPhase.EMPTY,
                message = "神仙注册（FU-129）未就绪：闭环入口置灰",
            )
        }
    }

    /** 自历法盘进入：压栈 → 解得月令 → 天球定位对应星区。 */
    private fun onEnterFromDial(year: Int, month: Int, day: Int): CosmosLinkState {
        val snapshot = currentSnapshot()
        return when (val outcome = compute.resolve(year, month, day)) {
            is MonthLingContract2.Outcome.Resolved -> {
                val ling = outcome.ling
                state.copy(
                    direction = CosmosDirection.FROM_DIAL,
                    dialYear = year,
                    dialMonth = month,
                    dialDay = day,
                    focusedSector = ling.termName,
                    highlightedGua = ling.guaName,
                    backStack = state.backStack + snapshot,
                    phase = CosmosPhase.READY,
                    message = null,
                )
            }
            is MonthLingContract2.Outcome.Rejected -> state.copy(
                phase = CosmosPhase.FAILED,
                message = outcome.reason,
            )
        }
    }

    /** 自天球选星：压栈 → 记录星区 → 回历法盘高亮当日节卦。 */
    private fun onSelectStar(sectorId: String): CosmosLinkState {
        val snapshot = currentSnapshot()
        val gua = resolveGuaForCurrentDial()
        return state.copy(
            direction = CosmosDirection.FROM_SKY,
            focusedSector = sectorId,
            highlightedGua = gua,
            backStack = state.backStack + snapshot,
            phase = CosmosPhase.READY,
            message = null,
        )
    }

    /** 返回键：栈非空则弹回上一快照；栈空保持未进入态，不崩溃。 */
    private fun onBack(): CosmosLinkState {
        if (state.backStack.isEmpty()) return state
        val previous = state.backStack.last()
        return CosmosLinkState(
            direction = previous.direction,
            dialYear = previous.dialYear,
            dialMonth = previous.dialMonth,
            dialDay = previous.dialDay,
            focusedSector = previous.focusedSector,
            highlightedGua = previous.highlightedGua,
            backStack = state.backStack.dropLast(1),
            deityAvailable = state.deityAvailable,
            phase = CosmosPhase.READY,
            message = null,
        )
    }

    /** 按当前历法盘日期回解当日节卦；解得失败留空，不臆配。 */
    private fun resolveGuaForCurrentDial(): String {
        if (state.dialYear == 0) return ""
        return when (val outcome = compute.resolve(state.dialYear, state.dialMonth, state.dialDay)) {
            is MonthLingContract2.Outcome.Resolved -> outcome.ling.guaName
            is MonthLingContract2.Outcome.Rejected -> ""
        }
    }

    private fun currentSnapshot(): CosmosSnapshot = CosmosSnapshot(
        direction = state.direction,
        dialYear = state.dialYear,
        dialMonth = state.dialMonth,
        dialDay = state.dialDay,
        focusedSector = state.focusedSector,
        highlightedGua = state.highlightedGua,
    )

    /** 三态落点：无数据。 */
    fun isEmpty(): Boolean = state.phase == CosmosPhase.EMPTY

    /** 三态落点：加载。 */
    fun isLoading(): Boolean = state.phase == CosmosPhase.LOADING

    /** 三态落点：失败。 */
    fun isFailed(): Boolean = state.phase == CosmosPhase.FAILED
}
