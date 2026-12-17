package io.legado.app.core.port

/**
 * FU-227 触发端口（core 纯 JVM 接缝；注册序确定性契约）。
 *
 * 为什么需要它：事件触发此前散在战役事件触发器、地图条件触发器、刷新防抖器三处，
 * 各自收集副作用清单；编排一旦直调具体触发件，换实现、打桩空事件都做不到，也无法在
 * 纯 JVM 单测里断言「副作用清单按处理器注册序排出」。本端口把「给定状态 + 事件，
 * 触发一批副作用」抽象出去。
 *
 * 编排锚点（grep 命中的既有真实件；本端口只做触发接缝，禁重写被调实现，R3）：
 *  - `app/src/main/java/io/legado/app/help/sim/EventTrigger.kt:33`
 *    `object EventTrigger {`；`:48` `fun fire(events, armies, turn): List<FiredEvent>` 战役事件触发。
 *  - `app/src/main/java/io/legado/app/ui/map/crossing/engine/TriggerEngine.kt:23`
 *    `object TriggerEngine {`；条件 AND 求值 + 一次性触发。
 *  - `core/src/main/java/io/legado/app/core/a2/refresh2/Trigger.kt:10`
 *    `enum class TriggerType` 刷新三型；`:41` `class TriggerDebouncer` 防抖器。
 *
 * 边界：
 *  - 触发顺序确定：副作用清单按处理器注册序逐条排出，不按触发时刻 / 字典序重排。
 *  - 只出副作用清单；条件求值、一次性去重、防抖归既有件，本层不补第二套判据。
 *  - 无处理器 / 无命中返回空清单，不抛异常穿透。
 *  - 零平台包 / ui 包依赖；不读系统时钟 / 随机。
 */
interface TriggerPort {

    /**
     * 触发一批副作用。
     *
     * @param state 触发前状态快照。
     * @param event 触发事件。
     * @return 副作用清单；顺序与处理器注册序一致。
     */
    fun fire(state: TriggerState, event: TriggerEvent): List<Effect>
}

/**
 * 触发前状态快照（纯 DTO）。
 *
 * @param registered 已登记处理器标识序；即注册序口径，供顺序契约对照。
 */
data class TriggerState(
    val registered: List<String> = emptyList(),
)

/**
 * 触发事件（纯 DTO）。
 *
 * @param name 事件标识。
 * @param detail 事件附带细节；null = 无附带细节。
 */
data class TriggerEvent(
    val name: String,
    val detail: String? = null,
)

/**
 * 一条副作用（纯 DTO，不携平台句柄）。
 *
 * @param kind 副作用类别标识。
 * @param target 作用目标标识；null = 全局 / 无目标。
 * @param payload 附带参数；空表表示无参数。
 */
data class Effect(
    val kind: String,
    val target: String?,
    val payload: Map<String, String> = emptyMap(),
)

/** 处理器缝：按注册序被组合端口逐条调用。 */
fun interface TriggerHandler {

    /**
     * @return 本处理器产出的副作用清单。
     */
    fun handle(state: TriggerState, event: TriggerEvent): List<Effect>
}

/**
 * 内存组合假件：按 [handlers] 注册序逐条调用，副作用顺序即注册序；非生产实现。
 */
class FakeTriggerPort(
    private val handlers: List<TriggerHandler>,
) : TriggerPort {

    override fun fire(state: TriggerState, event: TriggerEvent): List<Effect> =
        handlers.flatMap { it.handle(state, event) }
}
