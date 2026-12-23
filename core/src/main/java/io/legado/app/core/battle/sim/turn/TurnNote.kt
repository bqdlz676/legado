package io.legado.app.core.battle.sim.turn

/**
 * 回合排程留痕枚举：每条留痕对应一次规则命中，供上层审计「本回合序怎么排出来的」。
 * 为什么用枚举而非字符串：可枚举、可单测断言、防拼写漂移；留痕只增不删。
 */
enum class TurnNote {
    /** 行动序已按速度降序排定。 */
    OrderedBySpeed,

    /** 同速行动方已按名称典序升序打破平局。 */
    TieBrokenByName,

    /** 回合号已达上限，不再排新行动序。 */
    RoundLimitReached,

    /** 行动方标识为空白，记录被拒绝。 */
    BlankActorId,

    /** 行动方名称为空白，记录被拒绝。 */
    BlankActorName,

    /** 速度为负，记录被拒绝。 */
    NegativeSpeed,

    /** 行动方标识重复登记，记录被拒绝。 */
    DuplicateActorId,

    /** 回合号为负，快照异常。 */
    InvalidRound,

    /** 回合上限非法（<1），快照异常。 */
    InvalidMaxRounds,

    /** 行动序列为空，无方可排。 */
    EmptyActors,
}
