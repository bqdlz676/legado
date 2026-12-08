package io.legado.app.core.tagboard.heat

import io.legado.app.core.text.order.LabelOrder

/**
 * 热度降级纯 JVM 内核：冷 / 温 / 热三档阈值可调；同计数并列按标签字典序兜底；
 * 无数据（计数 ≤0）归冷档；不编造热度、不落库。
 *
 * 〔定级口径〕
 * 1. 标签归一：`null` 按空串；全角空白折半角，连续空白压成单个空格，首尾裁掉；
 *    归一后为空的条目剔入留痕、不占位；
 * 2. 阈值归一：温档阈值不低于 0；热档阈值不低于温档，倒挂时自动抬热档，
 *    保证三档区间不重叠、不出现「温档高于热档」的非法配置；
 * 3. 分档：计数 ≤0 归冷档并计零值留痕；低于温档阈值为冷，达到温档未达热档为温，
 *    达到热档为热；
 * 4. 同标签合并：重复出现的同标签保留最大计数与首见下标，多余条目计入合并留痕；
 * 5. 并列排序：出榜按热 → 温 → 冷；档内按标签字典序升序，标签仍并列按首见下标升序，
 *    确定性排序，不引入随机 / 哈希次序。
 *
 * 〔边界〕空序列、全空白均有显式分支，不留空白态与崩溃路径。
 * 纯函数、不可变：同一输入两次定级结论逐字段一致；不联网、不读时钟、不就地修改入参。
 */
object HeatDegrader {

    /** 温档默认阈值：计数达到本值进入温档。集中一处，调口径只改这里。 */
    const val DEFAULT_WARM_THRESHOLD: Int = 10

    /** 热档默认阈值：计数达到本值进入热档。集中一处，调口径只改这里。 */
    const val DEFAULT_HOT_THRESHOLD: Int = 30

    /**
     * 定级入口：标签计数序列 → sealed 结论。
     *
     * @param inputs 待定级条目；顺序即首见序
     * @param warmThreshold 温档阈值；<0 回落 0
     * @param hotThreshold 热档阈值；低于温档阈值时自动抬到温档阈值
     */
    fun rank(
        inputs: List<HeatInput>,
        warmThreshold: Int = DEFAULT_WARM_THRESHOLD,
        hotThreshold: Int = DEFAULT_HOT_THRESHOLD,
    ): HeatOutcome {
        if (inputs.isEmpty()) {
            return HeatOutcome.Empty("定级序列为空，无可定级标签", emptyList())
        }

        // 空白剔除：逐条折叠，归一后为空的进留痕清单，存活条目保留归一后标签。
        val blanks = mutableListOf<BlankDropped>()
        val alive = mutableListOf<HeatInput>()
        for (inp in inputs) {
            val folded = foldBlank(inp.tag)
            if (folded.isEmpty()) {
                blanks += BlankDropped(inp.originalIndex, inp.tag)
            } else {
                alive += inp.copy(tag = folded)
            }
        }

        if (alive.isEmpty()) {
            return HeatOutcome.Empty("剔除空白后无任何存活标签", blanks.toList())
        }

        // 阈值归一：温档不为负；热档不低于温档，倒挂自动抬热档，区间保证不重叠。
        val warm = maxOf(0, warmThreshold)
        val hot = maxOf(warm, hotThreshold)

        // 同标签合并：保留最大计数与首见下标；多余条目计入合并留痕，避免同标签占多档。
        val merged = LinkedHashMap<String, HeatInput>()
        var duplicateCount = 0
        for (inp in alive) {
            val tag = inp.tag ?: ""
            val existing = merged[tag]
            if (existing == null) {
                merged[tag] = inp
            } else {
                duplicateCount += 1
                merged[tag] = if (inp.count > existing.count) inp else existing
            }
        }

        var zeroCount = 0
        val ranks = merged.values.map { inp ->
            val tier = when {
                inp.count <= 0 -> {
                    zeroCount += 1
                    HeatTier.COLD
                }
                inp.count < warm -> HeatTier.COLD
                inp.count < hot -> HeatTier.WARM
                else -> HeatTier.HOT
            }
            HeatRank(tag = inp.tag ?: "", count = inp.count, tier = tier, originalIndex = inp.originalIndex)
        }

        // 并列计数：同一计数出现 ≥2 次的组内条目全部计入，供上层核对兜底口径。
        val tieTags = ranks.groupBy { it.count }
            .filter { it.value.size >= 2 }
            .values
            .flatten()
            .map { it.tag }
            .toSet()
        val tieCount = ranks.count { it.tag in tieTags }

        // 出榜次序：热 → 温 → 冷；档内标签字典序升序，并列首见下标升序。
        val tierOrder = listOf(HeatTier.HOT, HeatTier.WARM, HeatTier.COLD)
        val sorted = ranks.sortedWith(
            compareBy<HeatRank>({ tierOrder.indexOf(it.tier) })
                .thenComparator { a, b -> LabelOrder.compare(a.tag, b.tag) }
                .thenBy { it.originalIndex },
        )
        val tiers = tierOrder.associateWith { tier -> sorted.filter { it.tier == tier } }

        return HeatOutcome.Ranked(
            ranks = sorted,
            tiers = tiers,
            trace = Trace(
                droppedBlanks = blanks.toList(),
                zeroCount = zeroCount,
                tieCount = tieCount,
                mergedDuplicateCount = duplicateCount,
            ),
        )
    }

    /** 标签折叠：`null` 按空串；全角空格折半角，连续空白压单空格，首尾裁掉。 */
    internal fun foldBlank(raw: String?): String {
        if (raw == null) return ""
        val halfWidth = raw.map { if (it == '　') ' ' else it }.joinToString("")
        return halfWidth.replace(Regex("[\\s]+"), " ").trim()
    }
}
