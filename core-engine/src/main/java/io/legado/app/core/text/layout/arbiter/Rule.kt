package io.legado.app.core.text.layout.arbiter

/**
 * 规则种类：一页排不下时，版式层同时喊要版面空间的六类诉求。
 *
 * 〔为什么分 kind〕仲裁只按 priority / cost 排序，kind 仅作上层回贴与排障标签；
 * 同一种 kind 在不同页可重复命中，仲裁不按 kind 合并规则。
 */
enum class RuleKind {

    /** 章题 / 小标题与下一行同页，不被页缝拆开。 */
    KEEP_WITH_NEXT,

    /** 图 / 表整块不跨页切分。 */
    BLOCK_ATOMIC,

    /** 注区 / 脚注留够高度。 */
    NOTE_AREA,

    /** 孤行回拉一行：避免页首孤行、页尾寡行。 */
    WIDOW_PULL,

    /** 表格合计行绑末行等成组绑定。 */
    GROUP_BIND,

    /** 区块最少保留行数。 */
    MIN_LINES,
}

/**
 * 一条排版规则。
 *
 * [priority] 数值越大越先满足；同一冲突集内先保高 priority。
 * [cost] 让步代价（满足这条规则的版式价值）：被挤下时 cost 小的先让步，
 * 高价值规则不在第一轮被牺牲；同 priority 决胜时 cost 大者保住。
 */
data class Rule(
    val id: String,
    val kind: RuleKind,
    val priority: Int,
    val cost: Int,
)
