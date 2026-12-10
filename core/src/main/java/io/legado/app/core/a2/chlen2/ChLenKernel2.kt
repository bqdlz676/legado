package io.legado.app.core.a2.chlen2

/**
 * 章节长度均衡内核：按字数权重均衡切点、边界回退到段末、最短章约束、残章合并。
 *
 * 纯函数、不可变入参出参；不读文件、不联网、不持线程、无可变全局。
 * 切点只落在段落之间，不在段内断章；本层不解析标题、不渲染目录。
 */
object ChLenKernel2 {

    /**
     * 按段落字数权重产出均衡成章方案。
     *
     * 流程：
     * 1. 贪心装章：当前章再装下一段就超过 [targetWeight] 时，在该段之前落切点（段末边界）。
     * 2. 超重章统计：单章权重 > 目标章长记超重，标 [ChLen2Probe2.CLAMPED]。
     * 3. 最短章约束：权重低于 [minWeight] 的章向前并入下一章；末章偏短则并入前一章；
     *    反复收口直到只剩一章或全部达标，合并次数记 [ChLen2Probe2.ASSUMED]。
     *
     * 非法口径（空段表 / 目标非正 / 最短约束为负 / 段重为负）返回空方案，标
     * [ChLen2Probe2.INVALID]，权重参数收口到非负后原样回写。
     */
    fun split(weights: List<Int>, targetWeight: Int, minWeight: Int): ChLen2Plan2 {
        if (weights.isEmpty() || targetWeight <= 0 || minWeight < 0 || weights.any { it < 0 }) {
            return ChLen2Plan2(
                chapters = emptyList(),
                targetWeight = targetWeight.coerceAtLeast(0),
                minWeight = minWeight.coerceAtLeast(0),
                oversizedCount = 0,
                mergedRemainderCount = 0,
                mark = ChLen2Probe2.INVALID,
            )
        }

        // 第一遍：贪心装章，切点回退到段末边界。
        val raw = mutableListOf<ChLen2Chapter2>()
        var start = 0
        var acc = 0
        weights.forEachIndexed { i, w ->
            if (acc > 0 && acc + w > targetWeight) {
                raw.add(ChLen2Chapter2(start, i - 1, acc, i - start))
                start = i
                acc = w
            } else {
                acc += w
            }
        }
        raw.add(ChLen2Chapter2(start, weights.size - 1, acc, weights.size - start))

        val oversized = raw.count { it.weight > targetWeight }

        // 第二遍：最短章约束合并；末章偏短并入前一章（残章合并）。
        var chapters: List<ChLen2Chapter2> = raw
        var mergedRemainder = 0
        var changed = true
        while (changed && chapters.size > 1) {
            changed = false
            val next = mutableListOf<ChLen2Chapter2>()
            var i = 0
            while (i < chapters.size) {
                val ch = chapters[i]
                if (ch.weight < minWeight) {
                    if (i < chapters.size - 1) {
                        next.add(mergeChapters(ch, chapters[i + 1]))
                        mergedRemainder++
                        i += 2
                    } else {
                        val prev = next.removeLast()
                        next.add(mergeChapters(prev, ch))
                        mergedRemainder++
                        i += 1
                    }
                    changed = true
                } else {
                    next.add(ch)
                    i += 1
                }
            }
            chapters = next
        }

        val mark = when {
            oversized > 0 -> ChLen2Probe2.CLAMPED
            mergedRemainder > 0 -> ChLen2Probe2.ASSUMED
            else -> ChLen2Probe2.PLAIN
        }
        return ChLen2Plan2(chapters, targetWeight, minWeight, oversized, mergedRemainder, mark)
    }

    /** 合并相邻两章：区间取并，权重与段落数累加。 */
    private fun mergeChapters(a: ChLen2Chapter2, b: ChLen2Chapter2): ChLen2Chapter2 =
        ChLen2Chapter2(
            startIndex = a.startIndex,
            endIndex = b.endIndex,
            weight = a.weight + b.weight,
            paragraphCount = a.paragraphCount + b.paragraphCount,
        )
}
