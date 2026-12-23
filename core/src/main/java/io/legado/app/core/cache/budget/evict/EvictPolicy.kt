package io.legado.app.core.cache.budget.evict

/**
 * 淘汰策略档位（不可变枚举，零平台依赖）。
 *
 * 为什么单列枚举件：策略档是接线层可配置的开关，淘汰规划器按档选排序键；枚举集中此处
 * 供展示与回源，不在分支里拼字符串。
 */
enum class EvictPolicy(val label: String) {

    /** 最近最少使用：按最近访问序号升序，最久未被访问的先淘汰。 */
    LRU("最近最少使用"),

    /** 命中率优先：按命中率升序，最不常命中的先淘汰；命中率相同再按 key 字典序兜底。 */
    HIT_RATE("命中率优先"),
}
