package io.legado.app.ui.timeline

/**
 * FU-248 四渡赤水反事实推演宿主（乙-5 党史轴，挂载 D19）。
 *
 * 规格：`docs/规格/乙-宿主界面-详细-20261205.md` §FU-248。
 * 契约：依赖 FU-226（回合推进）；输出必须明示“这是推演不是史实”，每个分支给依据与
 * 置信度；无依据的分支置灰不可点。
 *
 * 依赖现状（2026-12-05 工作树核查）：丙端口 `TurnEnginePort { step(state, input) }`
 * 未补；现有 `help/sim/SimEngine.tick()` 为战役回放引擎，签名与本端口不符，属
 *【前置件缺失：回合推进接缝未补】。本件留只读适配壳，不造推演结论。
 *
 * 边界：Store 不持 View、不 startActivity；状态不可变；副作用登记回调。
 */

/** 单条反事实分支：rationale 为依据，confidence 为置信度（0..1）。 */
data class CounterfactualBranch(
    val id: String,
    val title: String,
    val rationale: String?,
    val confidence: Double,
) {
    /** 可点条件：依据非空且置信度落在 [0,1]；否则置灰不可点。 */
    val enabled: Boolean
        get() = !rationale.isNullOrBlank() && confidence in 0.0..1.0
}

/** 不可变宿主状态。 */
data class CounterfactualState(
    val phase: TimelinePhase,
    val branches: List<CounterfactualBranch>,
    val disclaimer: String,
    val selected: String?,
    val error: String?,
) {
    companion object {
        /** 免责声明固定文案：任何态（含失败降级）都必须可见。 */
        const val DISCLAIMER: String = "这是推演不是史实"

        val EMPTY: CounterfactualState = CounterfactualState(
            phase = TimelinePhase.EMPTY,
            branches = emptyList(),
            disclaimer = DISCLAIMER,
            selected = null,
            error = null,
        )
    }
}

/** 宿主动作密封面。 */
sealed interface CounterfactualAction {
    data object Load : CounterfactualAction()
    data class Select(val branchId: String) : CounterfactualAction()
    data object Retry : CounterfactualAction()
}

/** FU-226 回合推进适配桥（U12 推演前置件）。 */
interface TurnEngineBridge {
    val available: Boolean
}

/** 前置件缺失时的只读默认壳。 */
internal object UnavailableTurnEngineBridge : TurnEngineBridge {
    override val available: Boolean = false
}

/** 宿主对外登记的副作用。 */
sealed interface CounterfactualSideEffect {
    data class BranchSelected(val branchId: String) : CounterfactualSideEffect()
    data object RetryRequested : CounterfactualSideEffect()
}

/**
 * 状态持有与副作用登记方。
 *
 * - 免责声明 [CounterfactualState.DISCLAIMER] 在空 / 加载 / 就绪 / 失败四态都随状态带出；
 * - 无依据或置信度越界的分支 [CounterfactualBranch.enabled] 为 false，选中被拒收；
 * - 桥不可用进失败降级，保留已有分支，免责声明不丢。
 */
class CounterfactualStore(
    private val bridge: TurnEngineBridge = UnavailableTurnEngineBridge,
) {
    var state: CounterfactualState = CounterfactualState.EMPTY
        private set

    private var sideEffectSink: ((CounterfactualSideEffect) -> Unit)? = null

    fun onSideEffect(sink: ((CounterfactualSideEffect) -> Unit)?) {
        sideEffectSink = sink
    }

    fun dispatch(action: CounterfactualAction) {
        when (action) {
            is CounterfactualAction.Load -> load()
            is CounterfactualAction.Select -> select(action.branchId)
            is CounterfactualAction.Retry -> retry()
        }
    }

    /** 推演分支由装配侧注入；桥不可用进失败降级。 */
    fun submitBranches(branches: List<CounterfactualBranch>) {
        if (!bridge.available) {
            state = state.copy(
                phase = TimelinePhase.FAILURE,
                error = "前置件缺失：FU-226 回合推进接缝未补",
            )
            return
        }
        state = if (branches.isEmpty()) {
            state.copy(
                phase = TimelinePhase.EMPTY,
                branches = emptyList(),
            )
        } else {
            state.copy(
                phase = TimelinePhase.READY,
                branches = branches,
            )
        }
    }

    private fun load() {
        state = state.copy(phase = TimelinePhase.LOADING)
    }

    private fun retry() {
        state = state.copy(phase = TimelinePhase.LOADING)
        emit(CounterfactualSideEffect.RetryRequested)
    }

    private fun select(branchId: String) {
        val branch = state.branches.firstOrNull { it.id == branchId } ?: return
        if (!branch.enabled) {
            return
        }
        state = state.copy(selected = branchId)
        emit(CounterfactualSideEffect.BranchSelected(branchId))
    }

    private fun emit(effect: CounterfactualSideEffect) {
        sideEffectSink?.invoke(effect)
    }
}
