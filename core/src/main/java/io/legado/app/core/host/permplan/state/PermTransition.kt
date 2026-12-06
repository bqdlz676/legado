package io.legado.app.core.host.permplan.state

/** 驱动权限状态机的事件分型；事件由接线层从平台授权结果翻译后落入。 */
enum class PermEvent {

    /** 本轮发起了申请（弹窗已出）。 */
    REQUESTED,

    /** 用户允许 / 系统侧已授权。 */
    GRANTED,

    /** 用户拒绝一次。 */
    DENIED,

    /** 再次拒绝。 */
    DENIED_AGAIN,

    /** 系统标记永久不再询问。 */
    PERMANENT_BLOCK,

    /** 复位：清回未问（如设置页改判后重新评估）。 */
    RESET,
}

/**
 * 一次转移的裁决结果。
 *
 * @property next 转移后的状态；非法转移时保持 [from] 不变。
 * @property accepted `true` 为合法转移（含合法的原地不动）；`false` 为非法转移。
 * @property reason 非法转移的原因标签；合法为 `null`。
 */
data class TransitionResult(
    val next: PermState,
    val accepted: Boolean,
    val reason: String?,
)

/**
 * 权限状态机：只放合法转移，非法转移不改状态、留原因、不抛错。
 *
 * 为什么显式列转移表而不是按事件推：状态口径要可回源——每个「能去哪」都写死在
 * 表里，单测逐条对照；以后加态只扩表，不在分支里藏隐式跳转。
 */
object PermTransition {

    /** 非法转移统一原因标签；接线层只认标签，不依赖文案措辞。 */
    const val ILLEGAL_REASON: String = "illegal-transition"

    fun transition(from: PermState, event: PermEvent): TransitionResult {
        val next: PermState? = when (from to event) {
            PermState.NOT_ASKED to PermEvent.REQUESTED -> PermState.NOT_ASKED
            PermState.NOT_ASKED to PermEvent.GRANTED -> PermState.GRANTED
            PermState.NOT_ASKED to PermEvent.DENIED -> PermState.DENIED_ONCE
            PermState.NOT_ASKED to PermEvent.PERMANENT_BLOCK -> PermState.PERMANENTLY_DENIED
            PermState.NOT_ASKED to PermEvent.RESET -> PermState.NOT_ASKED

            PermState.GRANTED to PermEvent.GRANTED -> PermState.GRANTED
            PermState.GRANTED to PermEvent.DENIED -> PermState.DENIED_ONCE
            PermState.GRANTED to PermEvent.PERMANENT_BLOCK -> PermState.PERMANENTLY_DENIED
            PermState.GRANTED to PermEvent.RESET -> PermState.NOT_ASKED

            PermState.DENIED_ONCE to PermEvent.GRANTED -> PermState.GRANTED
            PermState.DENIED_ONCE to PermEvent.DENIED -> PermState.DENIED_MULTIPLE
            PermState.DENIED_ONCE to PermEvent.DENIED_AGAIN -> PermState.DENIED_MULTIPLE
            PermState.DENIED_ONCE to PermEvent.PERMANENT_BLOCK -> PermState.PERMANENTLY_DENIED
            PermState.DENIED_ONCE to PermEvent.RESET -> PermState.NOT_ASKED

            PermState.DENIED_MULTIPLE to PermEvent.GRANTED -> PermState.GRANTED
            PermState.DENIED_MULTIPLE to PermEvent.DENIED -> PermState.PERMANENTLY_DENIED
            PermState.DENIED_MULTIPLE to PermEvent.DENIED_AGAIN -> PermState.PERMANENTLY_DENIED
            PermState.DENIED_MULTIPLE to PermEvent.PERMANENT_BLOCK -> PermState.PERMANENTLY_DENIED
            PermState.DENIED_MULTIPLE to PermEvent.RESET -> PermState.NOT_ASKED

            PermState.PERMANENTLY_DENIED to PermEvent.GRANTED -> PermState.GRANTED
            PermState.PERMANENTLY_DENIED to PermEvent.DENIED -> PermState.PERMANENTLY_DENIED
            PermState.PERMANENTLY_DENIED to PermEvent.DENIED_AGAIN -> PermState.PERMANENTLY_DENIED
            PermState.PERMANENTLY_DENIED to PermEvent.PERMANENT_BLOCK -> PermState.PERMANENTLY_DENIED
            PermState.PERMANENTLY_DENIED to PermEvent.RESET -> PermState.NOT_ASKED

            else -> null
        }
        if (next == null) {
            return TransitionResult(from, accepted = false, reason = ILLEGAL_REASON)
        }
        return TransitionResult(next, accepted = true, reason = null)
    }
}
