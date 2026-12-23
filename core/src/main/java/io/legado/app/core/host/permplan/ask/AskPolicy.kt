package io.legado.app.core.host.permplan.ask

/**
 * 申请决策封闭分型：本轮该不该弹权限申请，结论落在枚举里，不抛异常、不读系统状态。
 */
enum class AskDecision {

    /** 本轮弹申请。 */
    PROMPT,

    /** 已问过且拒绝过一次，本次又不是用户主动触发：不再重复弹。 */
    SKIPPED_DENIED,

    /** 已允许：无需再弹。 */
    SKIPPED_GRANTED,

    /** 时机未到（尚未首次用到 / 没有明确用户手势）：本轮不弹。 */
    SKIPPED_NOT_REACHED,

    /** 被拒两次及以上（含永久拒绝）：不再直接弹，转设置页建议。 */
    SETTINGS_SUGGEST,
}

/**
 * 同类权限不重复弹的裁决规则。
 *
 * 为什么用原始布尔入参而不依赖状态机包：ask 子包保持叶子，状态机在 state 子包；
 * 历史结论由接线层把状态机快照翻成布尔传入，避免两子包成环。
 *
 * 裁决顺序（靠前的先收口）：
 * 1. 已拒两次及以上 / 永久拒绝 → [AskDecision.SETTINGS_SUGGEST]；
 * 2. 已允许 → [AskDecision.SKIPPED_GRANTED]；
 * 3. 拒绝过一次：用户主动触发可再问一次，否则 [AskDecision.SKIPPED_DENIED]；
 * 4. 未问过：进页面即问档直接弹；用到才问 / 主动点才问两档，要有用户手势才弹；
 * 5. 其余历史（如上次取消）：有手势再问，否则时机未到。
 */
object AskPolicy {

    fun decide(
        timing: AskTiming,
        askedBefore: Boolean,
        granted: Boolean,
        deniedOnce: Boolean,
        deniedRepeated: Boolean,
        triggeredByUser: Boolean,
    ): AskDecision {
        if (deniedRepeated) return AskDecision.SETTINGS_SUGGEST
        if (granted) return AskDecision.SKIPPED_GRANTED
        if (deniedOnce) {
            return if (triggeredByUser) AskDecision.PROMPT else AskDecision.SKIPPED_DENIED
        }
        if (!askedBefore) {
            return when (timing) {
                AskTiming.ON_PAGE_ENTER -> AskDecision.PROMPT
                AskTiming.FIRST_USE,
                AskTiming.ON_USER_ACTION ->
                    if (triggeredByUser) AskDecision.PROMPT else AskDecision.SKIPPED_NOT_REACHED
            }
        }
        // 上次取消 / 无结论：等下一次明确手势再问。
        return if (triggeredByUser) AskDecision.PROMPT else AskDecision.SKIPPED_NOT_REACHED
    }
}
