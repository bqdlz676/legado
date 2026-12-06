package io.legado.app.core.battle.sim.force

/**
 * 兵力结算纯规则集（无副作用：不读时钟、不随机、不碰平台类型）。
 *
 * 为什么集中在此：伤亡系数、钳零与安全比例口径若散落到结算器里，前后调用容易不一致；
 * 本件只做纯数值变换，便于单测逐条钉死。
 */
internal object ForceRules {

    /** 默认攻击伤亡系数：攻方每单位兵力对守方造成的折损比例；按剧本可覆盖，越界由闸门拒绝。 */
    const val DEFAULT_ATTACK_COEF: Double = 0.3

    /** 默认防御伤亡系数：守方每单位兵力对攻方造成的折损比例。 */
    const val DEFAULT_DEFENSE_COEF: Double = 0.2

    /** 系数合法区间上界：伤亡比例不能超过 1（含 1）；大于 1 属录入异常。 */
    const val COEF_MAX: Double = 1.0

    /**
     * 兵力钳零：结算后兵力不为负。为什么集中钳零而不是散在调用点——
     * 保证任何路径出口都不会把负数兵力带进汇总层。
     */
    fun clampNonNegative(value: Double): Double = if (value < 0.0) 0.0 else value

    /**
     * 安全比例：分母 ≤ 0 时返 0。为什么不返 NaN / 不抛除零——空编制或被打残的队伍
     * 参与占比计算时，0 是可解释的兜底，NaN 会污染整条汇总链。
     */
    fun safeRatio(numerator: Double, denominator: Double): Double =
        if (denominator <= 0.0) 0.0 else numerator / denominator

    /** 系数合法性：必须在 0..1；负系数会把伤亡算成增兵，属录入异常。 */
    fun isValidCoef(coef: Double): Boolean = coef >= 0.0 && coef <= COEF_MAX

    /** 兵力合法性：初始兵力不得为负；负兵力不进结算，落阻断分支。 */
    fun isValidStrength(strength: Double): Boolean = strength >= 0.0
}
