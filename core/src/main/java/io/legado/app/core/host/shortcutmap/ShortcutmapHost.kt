package io.legado.app.core.host.shortcutmap

/**
 * 按键映射迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 修饰位与键码合成稳定编码：(modifiers and 0xF) shl 16 or (keyCode and 0xFFFF)；
 * - 编码在表中命中：携带动作标识，[MapHit.HIT]；
 * - 编码不在表中：未绑定标记 [MapHit.UNBOUND]；
 * - 负键码 / 修饰位越界 / 空标识 / 负时刻：落非法态，不抛异常；
 * - 解绑查无此项：按乱序拒收；
 * - 四态 Ready / Degraded(出现未绑定命中) / Empty(无绑定样本) / Failed(非法入参)。
 *
 * 为什么这样做：编码合成、绑定表命中与解绑反查收口在本类，壳层只发绑定 / 匹配 / 解绑事件，
 * 不就地维护键位到动作的映射，避免各入口对同一绑定表各查一套；适用条件：不读系统时钟，nowMs 由外部入参透传，不碰平台类型。
 */
class ShortcutmapHost {

    /** 当前匹配快照（不可变，外部只读）。 */
    var state: MapState = MapState(
        code = 0,
        modifiers = 0,
        keyCode = 0,
        actionId = "",
        bound = false,
        hit = MapHit.UNBOUND,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: MapStage = MapStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: MapMark = MapMark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串）。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShortcutmapStats = ShortcutmapStats.Empty
        private set

    /** 编码 → 动作标识的绑定表；保序，便于解绑反查。 */
    private val bindings: MutableMap<Int, String> = LinkedHashMap()

    /** 是否完成过至少一次匹配。 */
    private var matchedOnce: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: MapEvent): MapState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is MapEvent.Bind -> onBind(event.modifiers, event.keyCode, event.actionId)
            is MapEvent.Match -> onMatch(event.modifiers, event.keyCode, event.nowMs)
            is MapEvent.Unbind -> onUnbind(event.actionId)
            MapEvent.Reset -> onReset()
        }
    }

    /** 直接绑定入口；非法入参不覆盖既有绑定。 */
    fun bind(modifiers: Int, keyCode: Int, actionId: String): MapState {
        if (!validModifiers(modifiers) || keyCode < 0 || actionId.trim().isEmpty()) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = MapMark.INVALID
            lastHint = "invalid-bind"
            stage = MapStage.Failed
            reason = "bind input out of range"
            return state
        }
        val code = codeOf(modifiers, keyCode)
        bindings[code] = actionId.trim()
        state = state.copy(
            code = code,
            modifiers = modifiers,
            keyCode = keyCode,
            actionId = actionId.trim(),
            bound = true,
            hit = MapHit.HIT,
        )
        stats = stats.copy(finishedCount = stats.finishedCount + 1)
        lastMark = MapMark.PLAIN
        lastHint = ""
        refreshStage()
        return state
    }

    private fun onBind(modifiers: Int, keyCode: Int, actionId: String): MapState =
        bind(modifiers, keyCode, actionId)

    private fun onMatch(modifiers: Int, keyCode: Int, nowMs: Long): MapState {
        if (!validModifiers(modifiers) || keyCode < 0 || nowMs < 0L) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = MapMark.INVALID
            lastHint = "invalid-match"
            stage = MapStage.Failed
            reason = "match input out of range"
            return state
        }
        val code = codeOf(modifiers, keyCode)
        matchedOnce = true
        if (bindings.containsKey(code)) {
            val boundAction = bindings.getValue(code)
            state = state.copy(
                code = code,
                modifiers = modifiers,
                keyCode = keyCode,
                actionId = boundAction,
                bound = true,
                hit = MapHit.HIT,
            )
            stats = stats.copy(hitCount = stats.hitCount + 1)
            lastMark = MapMark.HIT
            lastHint = ""
        } else {
            state = state.copy(
                code = code,
                modifiers = modifiers,
                keyCode = keyCode,
                actionId = "",
                bound = false,
                hit = MapHit.UNBOUND,
            )
            stats = stats.copy(unboundCount = stats.unboundCount + 1)
            lastMark = MapMark.UNBOUND
            lastHint = "unbound-code"
        }
        refreshStage()
        return state
    }

    private fun onUnbind(actionId: String): MapState {
        if (actionId.trim().isEmpty()) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = MapMark.INVALID
            lastHint = "invalid-unbind"
            stage = MapStage.Failed
            reason = "unbind action id is blank"
            return state
        }
        val target = actionId.trim()
        val iterator = bindings.entries.iterator()
        var removed = false
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (entry.value == target) {
                iterator.remove()
                removed = true
            }
        }
        if (!removed) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = MapMark.REJECTED
            lastHint = "unbind-missing"
            return state
        }
        lastMark = MapMark.PLAIN
        lastHint = ""
        refreshStage()
        return state
    }

    private fun onReset(): MapState {
        state = MapState(
            code = 0,
            modifiers = 0,
            keyCode = 0,
            actionId = "",
            bound = false,
            hit = MapHit.UNBOUND,
        )
        bindings.clear()
        matchedOnce = false
        // 累计 hitCount 不清零：Reset 只复位 state/绑定表/阶段，命中留存。
        stage = MapStage.Empty
        reason = ""
        lastMark = MapMark.PLAIN
        lastHint = ""
        return state
    }

    /** 稳定编码：修饰位左移 16 位，键码截低 16 位，按位或合成。 */
    private fun codeOf(modifiers: Int, keyCode: Int): Int =
        ((modifiers and 0xF) shl 16) or (keyCode and 0xFFFF)

    /** 修饰位只允许低 4 位：Ctrl / Alt / Shift / Meta。 */
    private fun validModifiers(modifiers: Int): Boolean =
        modifiers >= 0 && modifiers <= 0xF

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == MapStage.Failed) return
        stage = when {
            stats.unboundCount > 0 -> MapStage.Degraded
            bindings.isEmpty() && !matchedOnce -> MapStage.Empty
            else -> MapStage.Ready
        }
    }
}
