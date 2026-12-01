package io.legado.app.core.host

/**
 * 宿主壳生命周期契约（core 纯 JVM 内核 · 功能侧冻结项，视觉接缝）。
 *
 * 〔为什么需要本文件〕既有 [ReadingHost] / [SheetHostContract] 管的是单次交互内的
 * 按压 / 加载 / 开合迁移；宿主壳本身还有一条独立的生命周期线：创建 → 可见 → 失焦 → 回收。
 * 本文件把这条线收成封闭四态 + 合法迁移纯函数，供阅读壳 / 地图壳 / 浮层宿主在功能编排层
 * 统一接线；视觉侧只能发 [HostLifecycleEvent]，不得自行改生命周期态。
 *
 * 〔谁消费〕宿主装配层（Fragment / 壳控制器）把系统生命周期回调翻译成事件喂给
 * [HostLifecycleMachine.reduce]；缓存挂起 / 恢复、命中层挂卸、返回栈归属都依据
 * [LifecycleResult.next] 决策；纯 JVM 可单测。
 *
 * 〔边界〕本文件不登记任何可见性数值、遮罩质感、动效时长；不 import
 * `android.*` / `androidx.*` / `io.legado.app.ui.*`。系统回调（onResume / onPause /
 * onDestroy 等）到事件的翻译归装配层，core 只认封闭事件集合。
 *
 * 〔与交互态的关系〕生命周期态是「壳是否在场」，交互态是「壳内组件当前反馈」，两条线
 * 互不替代：失焦不改变组件按压结论，回收也不等同于禁用。
 */
enum class HostLifecycleState {
    /** 已创建未上屏：实例在场，未占用交互层。 */
    CREATED,

    /** 可见 / 聚焦：前台在场，接收手势与命中。 */
    VISIBLE,

    /** 失焦：被覆盖 / 退到后台，保留内容与状态，不接收新手势。 */
    BLURRED,

    /** 回收：实例销毁终态；不可再发事件，复用须新建实例。 */
    RECYCLED,
}

/**
 * 生命周期事件封闭集合；装配层把系统回调翻译成本对象，迁移器只认本集合。
 */
sealed interface HostLifecycleEvent {

    /** 上屏 / 回到前台可见。 */
    data object Show : HostLifecycleEvent

    /** 退到后台 / 收起但不销毁。 */
    data object Hide : HostLifecycleEvent

    /** 失焦后重新获得焦点。 */
    data object Focus : HostLifecycleEvent

    /** 失去焦点（切后台 / 被浮层覆盖）。 */
    data object Blur : HostLifecycleEvent

    /** 回收销毁。 */
    data object Recycle : HostLifecycleEvent
}

/**
 * 生命周期迁移结果。
 *
 * @param next 迁移后的生命周期态；非法时保持入参原态
 * @param legal `true` 合法迁移；`false` 非法事件被拦截，状态原样
 * @param reason 非法原因可读描述；合法时为 null
 */
data class LifecycleResult(
    val next: HostLifecycleState,
    val legal: Boolean,
    val reason: String? = null,
)

/**
 * 宿主生命周期迁移器（纯函数，归功能侧）。
 *
 * 迁移表（态 × 事件 → 态；未列组合一律非法拦截，不抛异常）：
 * - CREATED --Show--> VISIBLE；--Recycle--> RECYCLED。
 * - VISIBLE --Blur--> BLURRED；--Hide--> CREATED；--Recycle--> RECYCLED。
 * - BLURRED --Focus--> VISIBLE；--Hide--> CREATED；--Recycle--> RECYCLED。
 * - RECYCLED 为销毁终态：Show / Hide / Focus / Blur / Recycle 一律非法。
 *
 * 〔回收终态口径〕RECYCLED 不提供「复活」事件：回收后再次在场属于新建实例，由装配层
 * 重新构造宿主，避免旧实例残留回调 / 监听（对应切片-21:44「切回成对恢复、无重复订阅、
 * 无残留回调」的边界口径）。
 */
object HostLifecycleMachine {

    private val legalTransitions: Map<HostLifecycleState, Map<HostLifecycleEvent, HostLifecycleState>> = mapOf(
        HostLifecycleState.CREATED to mapOf(
            HostLifecycleEvent.Show to HostLifecycleState.VISIBLE,
            HostLifecycleEvent.Recycle to HostLifecycleState.RECYCLED,
        ),
        HostLifecycleState.VISIBLE to mapOf(
            HostLifecycleEvent.Blur to HostLifecycleState.BLURRED,
            HostLifecycleEvent.Hide to HostLifecycleState.CREATED,
            HostLifecycleEvent.Recycle to HostLifecycleState.RECYCLED,
        ),
        HostLifecycleState.BLURRED to mapOf(
            HostLifecycleEvent.Focus to HostLifecycleState.VISIBLE,
            HostLifecycleEvent.Hide to HostLifecycleState.CREATED,
            HostLifecycleEvent.Recycle to HostLifecycleState.RECYCLED,
        ),
        HostLifecycleState.RECYCLED to emptyMap(),
    )

    /**
     * 纯函数迁移：当前态 + 事件 → 结果。非法组合返回 legal=false、原态、原因说明；
     * 不读全局状态、不调平台 API、不抛异常。
     */
    fun reduce(state: HostLifecycleState, event: HostLifecycleEvent): LifecycleResult {
        val next = legalTransitions[state]?.get(event)
        return if (next != null) {
            LifecycleResult(next = next, legal = true)
        } else {
            LifecycleResult(
                next = state,
                legal = false,
                reason = "非法生命周期迁移：$state 不接受事件 $event",
            )
        }
    }

    /** 某态合法可发的事件集合（装配层 / 测试回查用）。 */
    fun allowedEvents(state: HostLifecycleState): Set<HostLifecycleEvent> =
        legalTransitions[state]?.keys.orEmpty()

    /** 四态封闭回读。 */
    fun allStates(): List<HostLifecycleState> = HostLifecycleState.entries
}
