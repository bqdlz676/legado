package io.legado.app.core.stats.rank.order

import io.legado.app.core.stats.rank.agg.BookStat

/**
 * 并列名次口径：本件固定采用「并列同名次」（competition ranking，1-2-2-4 式），
 * 不提供「并列按字典序展开」档——展开序已由 [RankOrder] 第三层兜底在排序阶段处理，
 * 名次编号这里只按主档数值是否相同分组。
 *
 * 编号规则：主档数值相同者同名次；下一名次跳过被并列占住的名次（两本并列第 1，其后
 * 一本为第 3）。入参须已按 [RankOrder] 排好序；未排序时按列表现序编号。
 */
object RankTie {

    /**
     * 一条带名次的榜单记录。
     *
     * @param stat 书维统计快照。
     * @param rank 名次（1 起）；并列同名次共享同一编号。
     */
    data class Ranked(
        val stat: BookStat,
        val rank: Int,
    )

    /**
     * 按固定口径给榜单编号。
     *
     * @param stats 已排序榜单。
     * @param key 并列判定所依据的档位；同档数值相同即并列。
     */
    fun assign(stats: List<BookStat>, key: RankKey): List<Ranked> {
        val out = mutableListOf<Ranked>()
        var i = 0
        while (i < stats.size) {
            val cur = stats[i]
            var j = i
            while (j + 1 < stats.size && key.measureOf(stats[j + 1]) == key.measureOf(cur)) {
                j++
            }
            val rank = i + 1
            for (k in i..j) out += Ranked(stats[k], rank)
            i = j + 1
        }
        return out
    }
}
