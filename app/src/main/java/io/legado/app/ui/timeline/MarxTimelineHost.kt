package io.legado.app.ui.timeline

/**
 * FU-242 马克思时间轴宿主（乙-4 马克思轴，挂载 D18）。
 *
 * 规格：`docs/规格/乙-宿主界面-详细-20261205.md` §FU-242。
 * 契约：消费甲-4 `MarxTable.parseLines`；`MarxState(entries, selected)`；
 * 三态：无数据 → “数据未就绪”卡片 + 重试；加载 → 轴骨架；失败 → 保留已解析部分 + 角标告警。
 *
 * 依赖现状（2026-12-05 工作树核查）：甲-4 FU-243 `core/.../core/timeline/MarxTable.kt`
 * 在本工作树零命中，属【甲件缺失】。本件不造任何条目数据；桥接默认取不可用实现，
 * 待甲交付后由装配侧注入 [MarxTableBridge] 实现，Host 内部不改。
 *
 * 边界：Store 只持有不可变状态与副作用登记回调；不持 View、不 startActivity、不碰 assets。
 */

/** 单条马克思生平条目，字段口径对齐甲-4 FU-243 `MarxEntry`。 */
data class MarxEntry(
    val dateText: String,
    val year: Int?,
    val place: String?,
    val event: String,
    val source: String,
    val quote: String?,
)

/** 甲-4 解析结果的宿主侧镜像：条目 + 解析告警（缺列 / 非法年份等进 warnings，不丢行）。 */
data class MarxParseResult(
    val entries: List<MarxEntry>,
    val warnings: List<String>,
)

/**
 * 甲-4 适配桥。桥不可用时 Store 进入失败降级态，不触发解析、不造数据。
 * 甲交付后：由装配侧提供实现，`parse` 内部转发 `MarxTable.parseLines`。
 */
interface MarxTableBridge {
    val available: Boolean

    fun parse(lines: Sequence<String>): MarxParseResult
}

/** 甲件缺失时的只读默认壳：不可用，调用即抛受控异常。 */
internal object UnavailableMarxTableBridge : MarxTableBridge {
    override val available: Boolean = false

    override fun parse(lines: Sequence<String>): MarxParseResult =
        throw IllegalStateException("甲件缺失：FU-243 MarxTable.parseLines 未交付")
}

/** 不可变宿主状态。 */
data class MarxState(
    val phase: TimelinePhase,
    val entries: List<MarxEntry>,
    val selected: Int?,
    val warnings: List<String>,
    val error: String?,
) {
    /** 无数据态空态文案（规格要求“数据未就绪”卡片）。 */
    val emptyHint: String get() = "数据未就绪"

    companion object {
        val EMPTY: MarxState = MarxState(
            phase = TimelinePhase.EMPTY,
            entries = emptyList(),
            selected = null,
            warnings = emptyList(),
            error = null,
        )
    }
}

/** 宿主动作密封面。 */
sealed interface MarxAction {
    /** 发起装载（进入加载骨架态）。 */
    data object Load : MarxAction()

    /** 失败 / 空态下重试。 */
    data object Retry : MarxAction()

    /** 选中第 index 条；传 null 表示取消选中。 */
    data class Select(val index: Int?) : MarxAction()
}

/** 宿主对外登记的副作用（不直接路由 View / Activity）。 */
sealed interface MarxSideEffect {
    data class EntrySelected(val index: Int) : MarxSideEffect()
    data object RetryRequested : MarxSideEffect()
}

/**
 * 状态持有与副作用登记方。
 *
 * - 不持 View、不 startActivity；
 * - 状态不可变：每次迁移产出新 [MarxState]；
 * - 副作用经 [onSideEffect] 回调登记，Store 不自行投递到平台。
 */
class MarxStore(
    private val bridge: MarxTableBridge = UnavailableMarxTableBridge,
) {
    var state: MarxState = MarxState.EMPTY
        private set

    private var sideEffectSink: ((MarxSideEffect) -> Unit)? = null

    /** 登记副作用回调；传 null 解绑。 */
    fun onSideEffect(sink: ((MarxSideEffect) -> Unit)?) {
        sideEffectSink = sink
    }

    fun dispatch(action: MarxAction) {
        when (action) {
            is MarxAction.Load -> load()
            is MarxAction.Retry -> retry()
            is MarxAction.Select -> select(action.index)
        }
    }

    /** 文本行由装配侧注入；桥不可用 → 失败降级，保留已持有部分。 */
    fun submitLines(lines: Sequence<String>) {
        if (!bridge.available) {
            state = state.copy(
                phase = TimelinePhase.FAILURE,
                error = "甲件缺失：MarxTable.parseLines 未交付",
            )
            return
        }
        runCatching { bridge.parse(lines) }
            .onSuccess { result ->
                val nextPhase = if (result.entries.isEmpty()) TimelinePhase.EMPTY else TimelinePhase.READY
                state = state.copy(
                    phase = nextPhase,
                    entries = result.entries,
                    warnings = result.warnings,
                    error = null,
                )
            }
            .onFailure { error ->
                state = state.copy(
                    phase = TimelinePhase.FAILURE,
                    error = error.message ?: "马克思条目解析失败",
                )
            }
    }

    private fun load() {
        state = state.copy(phase = TimelinePhase.LOADING)
    }

    private fun retry() {
        state = state.copy(phase = TimelinePhase.LOADING)
        emit(MarxSideEffect.RetryRequested)
    }

    private fun select(index: Int?) {
        if (index != null && (index < 0 || index >= state.entries.size)) {
            return
        }
        state = state.copy(selected = index)
        if (index != null) {
            emit(MarxSideEffect.EntrySelected(index))
        }
    }

    private fun emit(effect: MarxSideEffect) {
        sideEffectSink?.invoke(effect)
    }
}
