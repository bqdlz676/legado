package io.legado.app.core.battle.sim.force

/**
 * 兵力结算留痕枚举：每条留痕对应一次系数 / 钳零 / 兜底规则命中，供上层审计结算口径。
 * 为什么用枚举而非字符串：可枚举、可单测断言、防拼写漂移；留痕只增不删。
 */
enum class ForceNote {
    /** 攻方伤亡已按防御系数扣减。 */
    AttackCasualtyApplied,

    /** 守方伤亡已按攻击系数扣减。 */
    DefenseCasualtyApplied,

    /** 结算后兵力已钳零（不为负）。 */
    ForceClampedToZero,

    /** 占比分母为 0，安全比例返 0。 */
    ZeroDenominatorRatio,

    /** 伤亡系数越界，记录被拒绝。 */
    InvalidCoefficient,

    /** 初始兵力为负，记录被拒绝。 */
    NegativeStrength,
}
