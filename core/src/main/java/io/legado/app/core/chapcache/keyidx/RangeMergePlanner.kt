package io.legado.app.core.chapcache.keyidx

/**
 * 章序区间重叠归一规划器（纯函数内核，纯 JVM，零平台依赖，可纯 JVM 单测）。
 *
 * 为什么归 core：「哪些缓存段其实是同一段连续章号、该并成哪几键」是由区间端点推出的规则
 * 判定；本件只出归一后的区间清单与留痕计数，不持有缓存实例、不读时钟、不真正写入表。
 * 件内不 import `android.*`、`androidx.*`、`java.io.*`、`java.time.*`、
 * `kotlinx.coroutines.*`，不记日志、不取随机数。
 *
 * 〔归一口径〕
 * - 相交（有公共章号）或相邻（恰好隔一章）都并入同一段；相离段各自保留。
 * - 输出按起点升序；起点相同时按终点升序兜底，保证同输入两次归一逐序一致（确定性，
 *   不依赖哈希表迭代序）。
 * - 空区间（start > endInclusive）或负章号一律拒绝留痕，不参与合并。
 * - 入参列表在件内复制后排序扫描，调用方原集合不被改写。
 *
 * 〔集合口径〕只用 `List` / `mutableListOf` 做线性扫描与累加，不引入映射表；
 * 标准库列表在此处仅作有序容器，排序兜底键显式写死为端点数值。
 */
object RangeMergePlanner {

    /**
     * 归一一轮区间清单；非法输入走 [RangeVerdict.Rejected]，合法空输入返空清单。
     */
    fun normalize(ranges: List<ChapterRange>): RangeVerdict {
        // ① 非法区间先行剔出：空区间或负章号的端点口径无意义，先留痕首个非法件。
        val bad = ranges.firstOrNull { !it.valid }
        if (bad != null) {
            return RangeVerdict.Rejected(
                reason = "非法区间 start=${bad.start} end=${bad.endInclusive}：空区间或负章号",
                start = bad.start,
                endInclusive = bad.endInclusive,
            )
        }

        // 入参复制：后续排序 / 合并不碰调用方原集合。
        val ordered = ranges
            .map { it.copy() }
            .sortedWith(compareBy({ it.start }, { it.endInclusive }))

        if (ordered.isEmpty()) {
            return RangeVerdict.Normalized(merged = emptyList(), inputCount = 0, mergedCount = 0)
        }

        // 线性扫描合并：当前段与下一段可连接则扩张右端点，否则落盘开新段。
        val merged = mutableListOf<ChapterRange>()
        var current = ordered[0]
        for (next in ordered.drop(1)) {
            if (current.connects(next)) {
                current = ChapterRange(
                    start = current.start,
                    endInclusive = maxOf(current.endInclusive, next.endInclusive),
                )
            } else {
                merged += current
                current = next
            }
        }
        merged += current

        return RangeVerdict.Normalized(
            merged = merged.toList(),
            inputCount = ranges.size,
            mergedCount = merged.size,
        )
    }
}
