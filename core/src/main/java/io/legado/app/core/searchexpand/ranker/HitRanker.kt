package io.legado.app.core.searchexpand.ranker

/**
 * 命中排序纯 JVM 内核：词长加权 + 头部位次加分，同分先按词长破并列，
 * 再同分时按原始下标稳定保序；不引入随机 / 哈希次序。
 *
 * 〔排序口径〕
 * 1. 无效值钳制：命中起始下标、词长负值归 0；空白文面剔入留痕、不占位；
 * 2. 得分：`score = 词长 × LENGTH_WEIGHT + 位次加分`；位次加分仅前 [HEAD_POSITION] 位享受，
 *    每提前一位加 [POSITION_STEP] 分，靠前命中优先；
 * 3. 破并列：得分相同 → 词长降序（长词优先）→ 原始下标升序（稳定兜底，保首见次序）；
 * 4. 留痕：拿到位次加分的候选数、长度拆开的同分行数、下标保序的同分行数分别计数可回源。
 *
 * 〔边界〕空输入、全空白、负下标 / 负词长均有显式口径，不留空白态与崩溃路径。
 * 纯函数、不可变：同一输入两次调用结论逐字段一致；可并发调用。
 */
object HitRanker {

    /** 头部档位数：命中起始下标小于本值才享位次加分；集中一处，改口径只改这里。 */
    const val HEAD_POSITION: Int = 4

    /** 头部内每提前一位的加分数值；与 [HEAD_POSITION] 配合构成位次加权曲线。 */
    const val POSITION_STEP: Int = 2

    /** 词长权重：每字折合的分数；保证同分时长词优先有明确分值依据。 */
    const val LENGTH_WEIGHT: Int = 3

    /**
     * 排序入口：候选序列 → sealed 结论。
     *
     * @param candidates 上游召回的命中候选序列
     * @return [RankOutcome.Ranked] / [RankOutcome.Empty]
     */
    fun rank(candidates: List<RankCandidate>): RankOutcome {
        if (candidates.isEmpty()) {
            // 空输入直接落空态：无空白可剔，空白计数为 0。
            return RankOutcome.Empty(
                reason = "输入候选序列为空，无可排序命中",
                blankCount = 0,
            )
        }

        // 空白剔除：文面折叠后为空的候选进留痕清单，存活候选进入打分。
        val blanks = mutableListOf<RankCandidate>()
        val alive = mutableListOf<RankCandidate>()
        for (c in candidates) {
            if (foldBlank(c.surface).isEmpty()) blanks += c else alive += c
        }

        if (alive.isEmpty()) {
            // 全空白兜底：空白计数回传，便于上游核对脏数据。
            return RankOutcome.Empty(
                reason = "候选文面折叠后全部为空白，无可排序命中",
                blankCount = blanks.size,
            )
        }

        // 打分：负值先钳制，位次加分只给头部档；得分由确定分量构成，同输入必同分。
        val scored = alive.map { c ->
            val position = c.hitPosition.coerceAtLeast(0)
            val length = c.matchLength.coerceAtLeast(0)
            val boost = (HEAD_POSITION - position).coerceAtLeast(0) * POSITION_STEP
            val score = length * LENGTH_WEIGHT + boost
            Scored(candidate = c, position = position, length = length, score = score, boost = boost)
        }

        // 稳定排序：得分降 → 词长降 → 原始下标升；末键保证次序不依赖输入之外的任何因素。
        val sorted = scored.sortedWith(
            compareByDescending<Scored> { it.score }
                .thenByDescending { it.length }
                .thenBy { it.candidate.originalIndex },
        )

        // 并列统计：相邻同分对按是否被词长拆开分流计数，供画像与口径核对。
        var tieBrokenByLength = 0
        var stableTieKept = 0
        for (i in 1 until sorted.size) {
            val prev = sorted[i - 1]
            val cur = sorted[i]
            if (prev.score == cur.score) {
                if (prev.length != cur.length) tieBrokenByLength += 1 else stableTieKept += 1
            }
        }

        val items = sorted.mapIndexed { index, s ->
            RankedItem(
                originalIndex = s.candidate.originalIndex,
                surface = s.candidate.surface,
                score = s.score,
                position = s.position,
                matchLength = s.length,
                rank = index + 1,
            )
        }

        return RankOutcome.Ranked(
            items = items,
            trace = Trace(
                positionBoosted = scored.count { it.boost > 0 },
                tieBrokenByLength = tieBrokenByLength,
                stableTieKept = stableTieKept,
                blankCount = blanks.size,
            ),
        )
    }

    /** 文面空白折叠：半角 / 全角空白连续段压成单个空格，首尾裁掉；空串视为空白。 */
    private fun foldBlank(raw: String): String =
        raw.replace(Regex("[\\s\\u3000]+"), " ").trim()

    /** 打分中间态：候选与各打分分量随构造带出，不持外层可变映射。 */
    private data class Scored(
        val candidate: RankCandidate,
        val position: Int,
        val length: Int,
        val score: Int,
        val boost: Int,
    )
}
