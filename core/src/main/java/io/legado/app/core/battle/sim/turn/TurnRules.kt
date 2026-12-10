package io.legado.app.core.battle.sim.turn

/**
 * 回合行动序纯规则集（无副作用：不读时钟、不随机、不碰平台类型）。
 *
 * 为什么集中在此：排序口径与回合上限常量若散落到调度器里，各调用方容易改出不同口径；
 * 本件只做纯比较与纯校验，便于单测逐条钉死规则。
 */
internal object TurnRules {

    /** 默认回合上限：推演剧本常见 30 回合收口；上层可按剧本覆盖，非法上限由调度器闸门拒绝。 */
    const val DEFAULT_MAX_ROUNDS: Int = 30

    /** 速度下限：速度为负属录入异常，不按 0 静默兜底，落阻断分支。 */
    const val MIN_SPEED: Int = 0

    /**
     * 行动序比较器：速度高者先动；同速按行动方名称典序（String.compareTo 字典序）升序。
     * 为什么同速必须按名字典序：同速若按录入顺序，两次重放结果可能不同；典序确定可复算。
     */
    fun compare(a: TurnPlan.ActTicket, b: TurnPlan.ActTicket): Int {
        if (b.speed != a.speed) return b.speed.compareTo(a.speed)
        // 典序打破平局：名字靠前的先动；空白名已在闸门拦截，这里不会拿空串比较。
        // 本包口径为 UTF-16 码元序（String.compareTo），不走天干序数 / 拼音归并。
        return a.actorName.compareTo(b.actorName)
    }

    /** 排序返回新列表：不就地改入参（入参列表可能被上层复用，纯函数不得产生副作用）。 */
    fun order(acts: List<TurnPlan.ActTicket>): List<TurnPlan.ActTicket> =
        acts.sortedWith(::compare)

    /** 回合号合法性：负回合号属快照异常；为什么不钳到 0——钳零会掩盖上游坏数据。 */
    fun isValidRound(round: Int): Boolean = round >= 0

    /** 回合上限合法性：上限必须 ≥1；0 或负数没有可推进的回合区间。 */
    fun isValidMaxRounds(maxRounds: Int): Boolean = maxRounds >= 1

    /** 回合是否已触上限：达到上限即不再排新行动序；含等号——第 maxRounds 回合已是末回合。 */
    fun reachedLimit(round: Int, maxRounds: Int): Boolean = round >= maxRounds
}
