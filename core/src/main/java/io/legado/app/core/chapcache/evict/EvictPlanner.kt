package io.legado.app.core.chapcache.evict

/**
 * 章节缓存双阈值淘汰规划器（纯函数内核，纯 JVM，零平台依赖，可纯 JVM 单测）。
 *
 * 为什么归 core：「占用越线时该先丢哪几章、哪些章受保护、本轮丢几条腾多少」是由访问时刻 +
 * 体积 + 保护距离 + 预算档位推出的规则判定；本件只出淘汰清单与计数回报，不持有缓存实例、
 * 不读时钟、不真正释放对象。件内不 import `android.*`、`androidx.*`、`java.io.*`、
 * `java.time.*`、`kotlinx.coroutines.*`，不记日志、不取随机数。
 *
 * 〔淘汰口径〕
 * - 双阈值：空闲时长 > [EvictThresholds.idleThresholdMs] 记冷章；字节 ≥
 *   [EvictThresholds.heavyThresholdBytes] 记大章。冷热判定只对照入参 nowMs，不读系统钟。
 * - 保护当前章：当前章及其前后 [EvictThresholds.protectNeighbors] 章一律不进淘汰队列。
 * - 排序优先级：冷章先于热章；同级内大章先丢（腾位快）；再按最近访问时刻升序；并列按章号
 *   升序兜底，保证同输入两次淘汰顺序逐序一致（确定性，不依赖哈希表迭代序）。
 * - 淘汰触发：初始占用 > 硬预算才开始淘汰，降到占用 ≤ 预算即停；可淘汰项清完仍超预算时
 *   照常返回全清清单，不另造异常分支。
 *
 * 〔集合口径〕只用 `List` / `mutableListOf` 做线性扫描、排序与累加，不引入映射表；
 * 标准库列表在此处仅作有序容器，排序兜底键显式写死为访问时刻与章号。
 */
object EvictPlanner {

    /**
     * 评估一轮淘汰；[nowMs] 为本次决策时刻（毫秒），由接线层注入；非法输入走
     * [EvictReport.Rejected]。
     */
    fun plan(
        entries: List<EvictEntry>,
        thresholds: EvictThresholds,
        currentChapter: Int,
        nowMs: Long,
    ): EvictReport {
        // ① 档位非法：阈值 / 预算口径不成立，后续比较都无意义。
        if (!thresholds.valid) {
            return EvictReport.Rejected("淘汰档位非法：阈值 / 预算 / 保护邻章数越界")
        }
        // ② 决策时刻为负：冷判定的时间差无从算起。
        if (nowMs < 0L) {
            return EvictReport.Rejected("决策时刻为负：$nowMs")
        }
        // ③ 当前章号为负：保护距离锚点失真。
        if (currentChapter < 0) {
            return EvictReport.Rejected("当前章号为负：$currentChapter")
        }
        // ④ 候选字节为负：占用合计与腾位口径都无意义。
        val badBytes = entries.firstOrNull { it.bytes < 0L }
        if (badBytes != null) {
            return EvictReport.Rejected("候选章 ${badBytes.chapterIndex} 字节为负：${badBytes.bytes}")
        }
        // ⑤ 候选访问时刻为负：冷热排序键失真。
        val badTime = entries.firstOrNull { it.lastAccessMs < 0L }
        if (badTime != null) {
            return EvictReport.Rejected("候选章 ${badTime.chapterIndex} 访问时刻为负：${badTime.lastAccessMs}")
        }
        // ⑥ 候选章号为负：与保护距离、回源展示都失去锚点。
        val badIndex = entries.firstOrNull { it.chapterIndex < 0 }
        if (badIndex != null) {
            return EvictReport.Rejected("候选章号为负：${badIndex.chapterIndex}")
        }

        // 入参复制：后续筛选 / 排序不碰调用方原集合。
        val items = entries.map { it.copy() }
        val protectN = thresholds.protectNeighbors

        // 保护判定：与当前章距离不超过 N；距离取绝对值，前后向同口径。
        fun isProtected(entry: EvictEntry): Boolean =
            abs(entry.chapterIndex - currentChapter) <= protectN

        val protectedCount = items.count { isProtected(it) }

        // 冷热大标记：冷判定时间差为负（时刻晚于 nowMs 快照）时不算冷。
        fun isCold(entry: EvictEntry): Boolean =
            nowMs - entry.lastAccessMs > thresholds.idleThresholdMs

        fun isHeavy(entry: EvictEntry): Boolean =
            entry.bytes >= thresholds.heavyThresholdBytes

        // 可淘汰项按优先级排序：冷 → 大 → 时刻旧 → 章号小。
        val evictable = items
            .filter { !isProtected(it) }
            .sortedWith(
                compareBy(
                    { if (isCold(it)) 0 else 1 },
                    { -it.bytes },
                    { it.lastAccessMs },
                    { it.chapterIndex },
                ),
            )
            .toMutableList()

        var occupied = items.sumOf { it.bytes }
        val evicted = mutableListOf<EvictReport.DroppedEntry>()

        // 占用 ≤ 硬预算：不触发淘汰，空清单回传。
        while (occupied > thresholds.budgetBytes && evictable.isNotEmpty()) {
            val victim = evictable.removeAt(0)
            val cold = isCold(victim)
            val heavy = isHeavy(victim)
            occupied -= victim.bytes
            evicted += EvictReport.DroppedEntry(
                chapterIndex = victim.chapterIndex,
                bytes = victim.bytes,
                reason = if (cold) EvictReport.DropReason.COLD else EvictReport.DropReason.OVER_BUDGET,
                cold = cold,
                heavy = heavy,
            )
        }

        val freed = evicted.sumOf { it.bytes }
        return EvictReport.Freed(
            evicted = evicted.toList(),
            occupiedBytesAfter = occupied,
            evictedCount = evicted.size,
            freedBytes = freed,
            protectedCount = protectedCount,
            coldEvicted = evicted.count { it.cold },
            heavyEvicted = evicted.count { it.heavy },
        )
    }

    /** 章号距离绝对值；内联避免在保护判定处引入额外开销。 */
    private fun abs(value: Int): Int = if (value < 0) -value else value
}
