package io.legado.app.port

import io.legado.app.core.port.Effect
import io.legado.app.core.port.TriggerPort

/**
 * [TriggerPort] 的生产默认实现（app 接线层；本类是该端口唯一实现类，R4）。
 *
 * 职责边界：只做触发缝的委托与副作用清单透出，不重写条件求值 / 一次性去重 / 防抖（R3）。
 * 被调件锚点（grep 命中的真实件）：
 *  - `app/src/main/java/io/legado/app/help/sim/EventTrigger.kt:33`
 *    `object EventTrigger {`；`:48` `fun fire(events, armies, turn): List<FiredEvent>`；
 *  - `app/src/main/java/io/legado/app/ui/map/crossing/engine/TriggerEngine.kt:23`
 *    `object TriggerEngine {` 条件 AND 求值 + 一次性触发；
 *  - `core/src/main/java/io/legado/app/core/a2/refresh2/Trigger.kt:10`
 *    `enum class TriggerType`；`:41` `class TriggerDebouncer` 刷新防抖器。
 *
 * 降级口径：无已登记处理器时返回空清单显式失败态，不抛异常穿透。
 *
 * TODO(R3)：既有触发件输出 FiredEvent / TriggerOutcome，尚未归并到统一 [Effect] 清单；
 * 注册序编排槽待后续接线单落实，本件不就地自造条件判定。
 */
class TriggerPortAdapter(
    private val delegate: TriggerPort,
) : TriggerPort by delegate {

    /** 副作用清单透出；顺序口径与端口一致（注册序）。 */
    fun effectsOf(result: List<Effect>): List<Effect> = result

    /** 是否空清单透出；`true` 对应无处理器 / 无命中的显式失败态。 */
    fun isEmpty(result: List<Effect>): Boolean = result.isEmpty()
}
