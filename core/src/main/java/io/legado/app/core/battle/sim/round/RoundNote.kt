package io.legado.app.core.battle.sim.round

/**
 * 回合汇总留痕枚举：每条留痕对应一次合并 / 聚合 / 计数规则命中，供上层审计汇总口径。
 * 为什么用枚举而非字符串：可枚举、可单测断言、防拼写漂移；留痕只增不删。
 */
enum class RoundNote {
    /** 多路战果已合并进同一回合汇总。 */
    MultiplePathsMerged,

    /** 战果已按阵营聚合为各方汇总条目。 */
    FactionAggregated,

    /** 留痕计数已记账到计数表。 */
    TraceCountRecorded,

    /** 空回合：无战果路径，给出明确空态而非缺省空列表。 */
    EmptyRoundState,

    /** 路径阵营标识为空白，记录被拒绝。 */
    BlankFactionId,

    /** 路径折损为负，记录被拒绝。 */
    NegativeLoss,

    /** 回合号为负，快照异常。 */
    InvalidRound,
}
