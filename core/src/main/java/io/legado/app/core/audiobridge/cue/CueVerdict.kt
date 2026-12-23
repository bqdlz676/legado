package io.legado.app.core.audiobridge.cue

/**
 * 音效触发裁决结论封闭族（纯 JVM）。
 *
 * 为什么存在：每个候选事件都要给出明确去向——放行发声、同事件去重压制、冷却期内
 * 压制、类别已停用、入参不可受理；各支带原因或剩余冷却毫秒，禁止崩溃或返回 null。
 */
sealed interface CueVerdict {

    /** 放行：本次事件触发音效；afterMs 为裁决时入参时间戳。 */
    data class Fired(val event: CueEvent, val afterMs: Long) : CueVerdict

    /** 同事件去重：同类同锚点刚放过，重复候选压制；带原因留痕。 */
    data class SuppressedDedup(val event: CueEvent, val reason: String) : CueVerdict

    /** 冷却期内压制：距上次同类触发未过冷却档；remainingMs 为剩余冷却毫秒。 */
    data class SuppressedCooldown(
        val event: CueEvent,
        val remainingMs: Long,
        val reason: String,
    ) : CueVerdict

    /** 类别停用：本类音效规则关闭，候选直接压制。 */
    data class Disabled(val event: CueEvent, val reason: String) : CueVerdict

    /** 不可受理：refId 为空或时间戳非法；原样拒绝不兜底。 */
    data class Rejected(val reason: String) : CueVerdict
}
