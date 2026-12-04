package io.legado.app.core.text.layout.thinout

import kotlin.math.hypot

/**
 * 保留标记：核心保留（minKeep）/ 分数补足 / 被合并淘汰。
 */
enum class KeepTag { KEPT_MIN, FILLED, MERGED }

/**
 * 一条抽稀条目：存活要素或被合并淘汰要素 + 保留分 + 标记 + 留痕。
 *
 * @property mergedIds 存活者吸收的要素 id 列表（高分者留痕，可回源核对谁被并掉）。
 * @property mergedInto 被合并者归属的保留者 id；存活者为 null，[KeepTag.MERGED] 条目必填。
 */
data class SelectedFeature(
    val feature: Feature,
    val score: Double,
    val tag: KeepTag,
    val mergedIds: List<String> = emptyList(),
    val mergedInto: String? = null,
)

/**
 * 抽稀结果：存活要素 + 被合并淘汰清单 + 各阶段计数留痕 + 分桶结果（供统计层对账）。
 *
 * @property keptMinCount 核心保留条数（[KeepTag.KEPT_MIN]）。
 * @property filledCount 分数补足条数（[KeepTag.FILLED]）。
 * @property mergedCount 被合并淘汰的要素总数（含被二次吸收者）。
 * @property mergedGroupCount 发生过合并的存活者组数（带非空 [SelectedFeature.mergedIds]）。
 * @property capRaised 容量是否被抬升到核心要素总数（宁可超也不丢核心）。
 */
data class SelectResult(
    val kept: List<SelectedFeature>,
    val merged: List<SelectedFeature>,
    val keptMinCount: Int,
    val filledCount: Int,
    val mergedCount: Int,
    val mergedGroupCount: Int,
    val capRaised: Boolean,
    val buckets: BucketResult,
)

/**
 * 要素抽稀：格网分桶 → 核心保留 → 分数补足到容量 → 最小间距合并。
 *
 * 〔两阶段补足〕每桶（全局口径）先保 [Feature.minKeep] 要素；其余按保留分降序补到
 * 容量上限，平手按 id 升序兜底成全序。〔间距合并〕距离小于 spacingPx 的两点只留高分者，
 * 被并者 id 记入保留者；两个核心要素相邻都不并。〔容量抬升〕cap ≤0 或小于核心要素
 * 总数时抬到核心总数，标 [SelectResult.capRaised]。全程确定性排序，同输入两次调用
 * 逐项一致。
 */
object Select {

    /** 默认格网边长（px）：上层未注入画布尺寸时的名义兜底，真实画布归接线层覆盖。 */
    const val DEFAULT_CELL_PX = 64.0
    /** 默认画布宽（px），同上名义兜底。 */
    const val DEFAULT_GRID_W = 1080.0
    /** 默认画布高（px），同上名义兜底。 */
    const val DEFAULT_GRID_H = 1920.0

    /** 打分后的工作条目；absorbedIds 为合并期可变留痕，出结果时固化为不可变列表。 */
    private data class Working(
        val scored: Scored,
        val tag: KeepTag,
        val absorbedIds: MutableList<String>,
    )

    private data class Scored(val feature: Feature, val score: Double)

    /** 三参入口：用默认名义格网分桶；画布尺寸确定后应由接线层走四参入口注入。 */
    fun select(features: List<Feature>, cap: Int, spacingPx: Double): SelectResult {
        val buckets = Bucket.bucket(features, DEFAULT_CELL_PX, DEFAULT_GRID_W, DEFAULT_GRID_H)
        return select(features, cap, spacingPx, buckets)
    }

    /** 四参入口：复用上层已算好的分桶结果，便于几何参数与抽稀解耦对账。 */
    fun select(
        features: List<Feature>,
        cap: Int,
        spacingPx: Double,
        buckets: BucketResult,
    ): SelectResult {
        val valid = buckets.cells.flatMap { it.features }
        val minKeepCount = valid.count { it.minKeep }

        // 容量抬升：cap ≤0 或小于核心要素总数时抬到核心总数；核心要素一条不丢。
        val capRaised = cap <= 0 || cap < minKeepCount
        val effectiveCap = if (capRaised) minKeepCount else cap

        val bucketOf = HashMap<String, BucketCell>()
        for (cell in buckets.cells) {
            for (feature in cell.features) bucketOf[feature.id] = cell
        }
        val scored = valid.map { feature ->
            Scored(feature, Score.score(feature, bucketOf.getValue(feature.id)))
        }

        // 第一阶段：核心保留要素先入列，标 KEPT_MIN。
        val keptMin = scored.filter { it.feature.minKeep }
        val fillPool = scored.filterNot { it.feature.minKeep }
            .sortedWith(compareByDescending<Scored> { it.score }.thenBy { it.feature.id })

        val alive = mutableListOf<Working>()
        for (s in keptMin) alive += Working(s, KeepTag.KEPT_MIN, mutableListOf())

        // 第二阶段：按分数降序补足到容量；池尽或满额即止。
        for (s in fillPool) {
            if (alive.size >= effectiveCap) break
            alive += Working(s, KeepTag.FILLED, mutableListOf())
        }

        // 第三阶段：最小间距合并。遍历序：核心先（id 升序），其余分数降序、id 升序。
        val spacing = if (spacingPx > 0.0) spacingPx else 0.0
        val survivors = mutableListOf<Working>()
        val dropped = mutableListOf<SelectedFeature>()
        var mergedCount = 0
        val ordered = alive.sortedWith(
            compareBy({ it.tag.ordinal }, { it.scored.feature.id })
        )
        for (candidate in ordered) {
            var absorbed = false
            val iterator = survivors.iterator()
            while (iterator.hasNext()) {
                val existing = iterator.next()
                if (spacing <= 0.0) break
                // 两个核心要素相邻都不并：minKeep 全链路永不被抽掉。
                if (existing.scored.feature.minKeep && candidate.scored.feature.minKeep) continue
                val distance = hypot(
                    candidate.scored.feature.x - existing.scored.feature.x,
                    candidate.scored.feature.y - existing.scored.feature.y,
                )
                if (distance < spacing) {
                    val winner = pickWinner(candidate, existing)
                    if (winner === candidate) {
                        // 现有者被候选吸收：候选接过其已吸收清单；被吸收者此前已记账，这里只补记现有者本人。
                        candidate.absorbedIds += existing.scored.feature.id
                        candidate.absorbedIds += existing.absorbedIds
                        dropped += SelectedFeature(
                            existing.scored.feature, existing.scored.score,
                            KeepTag.MERGED, mergedInto = candidate.scored.feature.id,
                        )
                        mergedCount += 1
                        iterator.remove()
                    } else {
                        existing.absorbedIds += candidate.scored.feature.id
                        dropped += SelectedFeature(
                            candidate.scored.feature, candidate.scored.score,
                            KeepTag.MERGED, mergedInto = existing.scored.feature.id,
                        )
                        mergedCount += 1
                        absorbed = true
                        break
                    }
                }
            }
            if (!absorbed) survivors += candidate
        }

        val finalList = survivors.sortedWith(
            compareBy({ it.tag.ordinal }, { it.scored.feature.id })
        )
        val kept = finalList.map {
            SelectedFeature(
                it.scored.feature, it.scored.score, it.tag, it.absorbedIds.toList(),
            )
        }
        val mergedList = dropped.sortedBy { it.feature.id }
        val mergedGroupCount = kept.count { it.mergedIds.isNotEmpty() }
        return SelectResult(
            kept = kept,
            merged = mergedList,
            keptMinCount = kept.count { it.tag == KeepTag.KEPT_MIN },
            filledCount = kept.count { it.tag == KeepTag.FILLED },
            mergedCount = mergedCount,
            mergedGroupCount = mergedGroupCount,
            capRaised = capRaised,
            buckets = buckets,
        )
    }

    /**
     * 合并胜者：核心要素优先于非核心；同级比保留分，再比重要度，平手比 id 升序。
     * 两核心相遇在调用方已跳过，不走本比较。
     */
    private fun pickWinner(a: Working, b: Working): Working = when {
        a.scored.feature.minKeep && !b.scored.feature.minKeep -> a
        b.scored.feature.minKeep && !a.scored.feature.minKeep -> b
        a.scored.score > b.scored.score -> a
        b.scored.score > a.scored.score -> b
        a.scored.feature.priority > b.scored.feature.priority -> a
        b.scored.feature.priority > a.scored.feature.priority -> b
        else -> if (a.scored.feature.id <= b.scored.feature.id) a else b
    }
}
