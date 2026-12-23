package io.legado.app.core.bookidentity.merge

import io.legado.app.core.bookidentity.match.CandidateScore
import io.legado.app.core.bookidentity.match.Threshold

/**
 * 归组规划：依据评分矩阵把过阈值的记录并入最高分对应组，未过阈值保持独立。
 * 评分矩阵约定：scores[i][j] 为记录 i 对记录 j 的相似度；对角线不参与比较。
 */
object Planner {

    /** 找 i 对其他记录的最高分候选；无过阈值候选返回 null。 */
    private fun bestMatch(
        i: Int,
        scores: List<List<CandidateScore>>,
        min: Float
    ): Pair<Int, CandidateScore>? {
        val row = scores[i]
        var bestIndex = -1
        var bestScore: CandidateScore? = null
        row.forEachIndexed { j, score ->
            if (i == j) return@forEachIndexed // 自身与自身的评分不参与归组
            if (!Threshold.accept(score, min)) return@forEachIndexed
            val current = bestScore
            if (current == null || score.score > current.score) {
                bestScore = score
                bestIndex = j
            }
        }
        val winner = bestScore ?: return null
        return bestIndex to winner
    }

    /**
     * 规划入口：每条记录归到其最高分且过阈值候选所在的组；未过阈值不产生方案。
     * 锚点沿候选所在组解析，保证同一组并入同一个保留项；dropIndexes 最终排序输出。
     */
    fun plan(scores: List<List<CandidateScore>>, min: Float = 0.75f): List<MergePlan> {
        val anchor = IntArray(scores.size) { it } // 记录当前组保留项；未建组时锚点为自身
        val drops = LinkedHashMap<Int, MutableList<Int>>()
        val reasons = HashMap<Int, String>()

        for (i in scores.indices) {
            val best = bestMatch(i, scores, min) ?: continue
            val (j, score) = best
            val keep = anchor[j] // j 所在组的现有锚点，保证并入同一保留项
            if (keep == i) continue // 自环防御：避免把锚点自己并入自己
            anchor[i] = keep
            drops.getOrPut(keep) { mutableListOf() }.add(i)
            reasons[keep] = "best match $j score=${score.score}"
        }

        return drops.map { (keep, list) ->
            MergePlan(
                keepIndex = keep,
                dropIndexes = list.sorted(),
                reason = reasons[keep] ?: ""
            )
        }
    }
}
