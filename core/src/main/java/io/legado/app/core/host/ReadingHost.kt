package io.legado.app.core.host

/**
 * Host 类接口（视觉接缝）——边界：**交互契约在功能侧，渲染在视觉侧**。
 *
 * 口径（2026-11-30 用户最新口径，勿误读成「UI 也归用户」）：
 * - 我们自己做对、冻结在功能侧的是**交互**：手势与命中判定、状态迁移
 *   （点开/收起/返回/重入）、反馈时序（按压/加载/成功/失败/空态）、可达性与
 *   焦点、禁用与降级路径、返回栈、翻页与滚动手感。视觉侧不得自行改状态迁移。
 * - 使用者自己贴的是**外观素材**：配色审美、插画、字体设计、贴图、图标形态、
 *   动效曲线。core 不持有任何外观类型；视觉侧只负责把 [HostState] 画出来、
 *   把点击/拖拽翻译成 [HostAction]。
 *
 * 对应规范 §1.4：功能侧只声明 HostState（交互状态不可变快照）+ HostAction
 * （用户输入翻译出的动作）+ 交互契约（必存手势/命中区域、迁移规则、时序要求）；
 * 渲染实现归视觉侧，功能侧永远不 import 任何 ui 包。
 */
interface ReadingHost {

    /** 交互状态快照：不可变，视觉侧只读它来画，不得就地改状态。 */
    data class HostState(
        val chapterTitle: String,
        val progress: Float,
        val interaction: Interaction,
        val canPrev: Boolean,
        val canNext: Boolean
    ) {
        /** 反馈时序与降级路径上的交互状态；迁移规则见 [Contract]。 */
        enum class Interaction { Idle, Pressing, Loading, Empty, Disabled }
    }

    /** 用户输入被视觉侧翻译出的动作；迁移器只认这一封闭集合。 */
    sealed interface HostAction {
        data object Press : HostAction
        data object Release : HostAction
        data object PrevChapter : HostAction
        data object NextChapter : HostAction
    }

    /**
     * 交互契约声明（功能侧冻结项）：哪些手势/命中区域必须存在、状态之间怎么
     * 迁移、每步反馈的时序要求。视觉侧实现必须满足本契约；外观表现不受约束。
     */
    object Contract {
        /** 必须存在的命中区域（手势落点），视觉侧不得裁掉。 */
        val requiredHitAreas: List<String> = listOf("prev-chapter", "next-chapter")

        /**
         * 状态迁移规则（最小样例）：
         * Idle --Press--> Pressing --Release--> Loading；
         * Loading 成功回 Idle，无内容回 Empty；不可用回 Disabled。
         * 时序要求：按压态须在按压后即时呈现；加载/成功/失败/空态的先后顺序
         * 不许颠倒；Disabled 为降级终态，按压不得把它带出。
         */
        val transitions: String = "Idle→Pressing→Loading→Idle|Empty; Disabled 为降级终态"
    }
}

/**
 * 交互状态迁移器（纯函数，归功能侧）：当前快照 + 动作 → 下一个快照。
 *
 * 为什么归 core：迁移规则是零 android import 的纯 JVM 规则，与 Compute 同类，
 * 可在纯 JVM 下单测；视觉侧不许自己改状态，只能发动作，规则全部收口在这里。
 * 后续若状态机与具体功能单元绑定膨胀，可下沉 L2 feature 包，本对象只留
 * [ReadingHost.HostState] / [ReadingHost.HostAction] / [ReadingHost.Contract]
 * 类型契约（见实现报告 §架构判断）。
 *
 * 〔写法口径·勿回退〕本 object 实现 [ReadingHost]，但 Kotlin **不把接口内嵌套类型
 * 带进实现体作用域**：裸写 HostState / HostAction、或用 typealias 走 `别名.Press`
 * 都会 Unresolved（CI 两次实红于 46392879867 / 46393607105）。故实现体内一律用
 * 全限定名 ReadingHost.HostState / ReadingHost.HostAction.X，唯一正确写法。
 */
object ReadingHostReducer : ReadingHost {

    fun reduce(
        state: ReadingHost.HostState,
        action: ReadingHost.HostAction
    ): ReadingHost.HostState {
        return when (action) {
            ReadingHost.HostAction.Press ->
                // 降级终态：Disabled 不响应按压，保持原态。
                if (state.interaction == ReadingHost.HostState.Interaction.Disabled) state
                else state.copy(interaction = ReadingHost.HostState.Interaction.Pressing)

            ReadingHost.HostAction.Release ->
                if (state.interaction != ReadingHost.HostState.Interaction.Pressing) state
                else state.copy(interaction = ReadingHost.HostState.Interaction.Loading)

            ReadingHost.HostAction.PrevChapter ->
                if (!state.canPrev) state
                else state.copy(interaction = ReadingHost.HostState.Interaction.Idle)

            ReadingHost.HostAction.NextChapter ->
                if (!state.canNext) state
                else state.copy(interaction = ReadingHost.HostState.Interaction.Idle)
        }
    }
}
