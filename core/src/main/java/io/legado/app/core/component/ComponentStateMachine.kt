package io.legado.app.core.component

/**
 * 组件七态状态机（core 纯 JVM 内核 · 功能侧冻结项，视觉接缝）。
 *
 * 〔为什么需要本文件〕切片-04:9-10 原文列「默认 / 悬浮 / 点击 / 禁用 / 加载 / 空状态 /
 * 离线状态」七态；既有 [ComponentInteractionContract] 解决的是「手势/业务布尔快照 → 唯一态」
 * 的归并优先级，本文件解决的是「态 × 事件 → 下一态」的合法迁移表：视觉侧只能发
 * [ComponentEvent]，迁移规则全部收口在 [reduce]，视觉侧不得自行改状态。
 *
 * 〔谁消费〕宿主壳 / 卡片宿主 / 各组件装配层在纯 JVM 单测与功能编排层调用；视觉渲染层
 * 只读 [TransitionResult.next] 画状态，不反向写迁移规则。
 *
 * 〔边界〕本文件只登记状态语义、事件集合与合法迁移表；配色、透明度、圆角、阴影、字体、
 * 字号、间距、动效曲线一律归视觉侧，core 不持有任何外观类型，也不 import
 * `android.*` / `androidx.*` / `io.legado.app.ui.*`（纯度闸
 * `data_scripts/check-core-purity.py` 机械判红）。本文件不出现色值、dp/sp 尺寸、Compose 类型。
 *
 * 〔纯净度承诺〕纯函数簇：无 IO、无 clock、无随机、无可变全局；同一 (state, event) 多次
 * 归并必得同一结果。非法迁移**不抛异常**，返回 [TransitionResult.legal]=false 且
 * [TransitionResult.next] 保持原态，由调用方决定是否记录被拦截事件。
 *
 * 〔与既有八态契约的关系〕[ComponentInteractionContract.ComponentInteractionState] 另含
 * SELECTED 选中档（已裁维持，见 docs/裁决-U1-SELECTED优先级-2026-11-30.md）；本状态机按
 * 切片-04 七态收口，选中结论由卡片 / 列表宿主在自己的 reducer 里维护，不进本机器。
 */
enum class ComponentState {
    /** 默认态：完整可用，允许事件。 */
    DEFAULT,

    /** 悬停态：指针悬停（桌面 / 触控悬停）。 */
    HOVERED,

    /** 按压态：按压瞬时（touchstart / mousedown）。 */
    PRESSED,

    /** 禁用态：禁止一切事件，降级终态（直到 Enable 解除）。 */
    DISABLED,

    /** 加载中：骨架 / 三点占位，阻止点击回调。 */
    LOADING,

    /** 空数据：兜底占位；允许点击回调。 */
    EMPTY,

    /** 离线：降级缓存 + 提示，阻止点击回调。 */
    OFFLINE,
}

/**
 * 状态迁移事件封闭集合；迁移器只认本集合，视觉侧把手势 / 业务回调翻译成这里的对象。
 *
 * 〔为什么用 sealed interface〕与 [io.legado.app.core.host.ReadingHost.HostAction]、
 * [CardHostContract.CardHostAction] 同一写法：封闭集合便于 when 穷尽，新增事件必须改本文件，
 * 不会出现漏分支的静默兜底。
 */
sealed interface ComponentEvent {

    /** 指针进入（桌面 / 触控悬停）。 */
    data object EnterHover : ComponentEvent

    /** 指针离开悬停区。 */
    data object ExitHover : ComponentEvent

    /** 按压开始（touchstart / mousedown）。 */
    data object PressDown : ComponentEvent

    /** 按压松开。 */
    data object PressRelease : ComponentEvent

    /** 数据层推入禁用。 */
    data object Disable : ComponentEvent

    /** 数据层解除禁用。 */
    data object Enable : ComponentEvent

    /** 开始加载（骨架屏 / 三点占位）。 */
    data object StartLoading : ComponentEvent

    /** 加载成功，回到默认可用态。 */
    data object LoadSucceeded : ComponentEvent

    /** 数据为空（加载返回空集 / 列表被清空）。 */
    data object MarkEmpty : ComponentEvent

    /** 网络断开，降级到缓存。 */
    data object GoOffline : ComponentEvent

    /** 网络恢复。 */
    data object GoOnline : ComponentEvent
}

/**
 * 迁移结果：下一态 + 是否合法 + 非法原因。
 *
 * @param next 迁移后的状态；非法迁移时保持 [reduce] 入参原态（不就地改写、不抛异常）
 * @param legal `true` 合法迁移；`false` 非法事件被拦截，状态原样
 * @param reason 非法时给出可读原因（哪个态收到哪个事件）；合法时为 null
 */
data class TransitionResult(
    val next: ComponentState,
    val legal: Boolean,
    val reason: String? = null,
)

/**
 * 组件七态迁移器（纯函数，归功能侧）。
 *
 * 迁移表（态 × 事件 → 态；未列组合一律非法拦截）：
 * - DEFAULT --EnterHover--> HOVERED；--PressDown--> PRESSED；--Disable--> DISABLED；
 *   --StartLoading--> LOADING；--MarkEmpty--> EMPTY；--GoOffline--> OFFLINE。
 * - HOVERED --ExitHover--> DEFAULT；--PressDown--> PRESSED；--Disable--> DISABLED；
 *   --StartLoading--> LOADING；--MarkEmpty--> EMPTY；--GoOffline--> OFFLINE。
 * - PRESSED --PressRelease--> DEFAULT；--Disable--> DISABLED；--StartLoading--> LOADING；
 *   --GoOffline--> OFFLINE。
 * - DISABLED --Enable--> DEFAULT（其余事件一律拦截：禁用终态不被手势带出）。
 * - LOADING --LoadSucceeded--> DEFAULT；--MarkEmpty--> EMPTY；--Disable--> DISABLED；
 *   --GoOffline--> OFFLINE。
 * - EMPTY --StartLoading--> LOADING（重试）；--Disable--> DISABLED；--GoOffline--> OFFLINE。
 * - OFFLINE --GoOnline--> DEFAULT；--Disable--> DISABLED。
 *
 * 〔拦截口径〕禁用 / 加载 / 离线三态不响应手势事件，与既有
 * [ComponentInteractionContract.ComponentInteractionState] 的 eventsAllowed=false 档位一致；
 * 空数据态允许事件（可触发重试 / 跳转）。
 */
object ComponentStateMachine {

    /** 合法迁移表：state → (event → next)；查表未命中即非法。 */
    private val legalTransitions: Map<ComponentState, Map<ComponentEvent, ComponentState>> = mapOf(
        ComponentState.DEFAULT to mapOf(
            ComponentEvent.EnterHover to ComponentState.HOVERED,
            ComponentEvent.PressDown to ComponentState.PRESSED,
            ComponentEvent.Disable to ComponentState.DISABLED,
            ComponentEvent.StartLoading to ComponentState.LOADING,
            ComponentEvent.MarkEmpty to ComponentState.EMPTY,
            ComponentEvent.GoOffline to ComponentState.OFFLINE,
        ),
        ComponentState.HOVERED to mapOf(
            ComponentEvent.ExitHover to ComponentState.DEFAULT,
            ComponentEvent.PressDown to ComponentState.PRESSED,
            ComponentEvent.Disable to ComponentState.DISABLED,
            ComponentEvent.StartLoading to ComponentState.LOADING,
            ComponentEvent.MarkEmpty to ComponentState.EMPTY,
            ComponentEvent.GoOffline to ComponentState.OFFLINE,
        ),
        ComponentState.PRESSED to mapOf(
            ComponentEvent.PressRelease to ComponentState.DEFAULT,
            ComponentEvent.Disable to ComponentState.DISABLED,
            ComponentEvent.StartLoading to ComponentState.LOADING,
            ComponentEvent.GoOffline to ComponentState.OFFLINE,
        ),
        ComponentState.DISABLED to mapOf(
            ComponentEvent.Enable to ComponentState.DEFAULT,
        ),
        ComponentState.LOADING to mapOf(
            ComponentEvent.LoadSucceeded to ComponentState.DEFAULT,
            ComponentEvent.MarkEmpty to ComponentState.EMPTY,
            ComponentEvent.Disable to ComponentState.DISABLED,
            ComponentEvent.GoOffline to ComponentState.OFFLINE,
        ),
        ComponentState.EMPTY to mapOf(
            ComponentEvent.StartLoading to ComponentState.LOADING,
            ComponentEvent.Disable to ComponentState.DISABLED,
            ComponentEvent.GoOffline to ComponentState.OFFLINE,
        ),
        ComponentState.OFFLINE to mapOf(
            ComponentEvent.GoOnline to ComponentState.DEFAULT,
            ComponentEvent.Disable to ComponentState.DISABLED,
        ),
    )

    /**
     * 纯函数迁移：当前态 + 事件 → 结果。
     *
     * 非法组合返回 [TransitionResult.legal]=false、[TransitionResult.next] 为原态、
     * reason 说明拦截原因；本函数不抛任何异常，也不读全局状态 / 平台 API。
     */
    fun reduce(state: ComponentState, event: ComponentEvent): TransitionResult {
        val next = legalTransitions[state]?.get(event)
        return if (next != null) {
            TransitionResult(next = next, legal = true)
        } else {
            TransitionResult(
                next = state,
                legal = false,
                reason = "非法迁移：$state 不接受事件 $event",
            )
        }
    }

    /** 供装配层 / 测试回读：某态当前合法可发的事件集合。 */
    fun allowedEvents(state: ComponentState): Set<ComponentEvent> =
        legalTransitions[state]?.keys.orEmpty()

    /** 全部七态（封闭枚举回读，便于测试穷举与文档生成）。 */
    fun allStates(): List<ComponentState> = ComponentState.entries

    /** 全部事件封闭集合（封闭回读；不走反射，避免 core 依赖 kotlin-reflect 运行期）。 */
    fun allEvents(): List<ComponentEvent> = listOf(
        ComponentEvent.EnterHover, ComponentEvent.ExitHover, ComponentEvent.PressDown,
        ComponentEvent.PressRelease, ComponentEvent.Disable, ComponentEvent.Enable,
        ComponentEvent.StartLoading, ComponentEvent.LoadSucceeded, ComponentEvent.MarkEmpty,
        ComponentEvent.GoOffline, ComponentEvent.GoOnline,
    )
}
