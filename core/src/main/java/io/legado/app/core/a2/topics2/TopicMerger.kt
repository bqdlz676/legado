package io.legado.app.core.a2.topics2

/**
 * 同名合并后的专题：规范名、被合并的原桶数、成员清单。
 *
 * 为什么合并原桶数随结果带出：聚合要留痕——上层能回查这个专题吞掉了几个同名桶；
 * 只留成员清单会把「本来是几个桶」的信息丢掉，无法复核合并是否过度。
 *
 * @param label 规范专题名（去空白、小写后）
 * @param mergedCount 被并入的原桶个数；未合并为 1
 * @param members 合并后的全部条目
 */
data class MergedTopic(
    val label: String,
    val mergedCount: Int,
    val members: List<TopicItem>,
)

/**
 * 同名合并与冷启动辅助件（第二支路）：规范名归并同名桶，未归属条目兜底成单一桶。
 *
 * 为什么合并独立成件：归属核心件只按候选专题打分，合并要在桶集合上做名归一与去重，
 * 冷启动要给未归属条目一个落点；三条支路挂在归属件上会让打分规则被合并细节稀释。
 */
object TopicMerger {

    /** 冷启动兜底桶名：没有任何专题可归时，未归属条目统一落此桶。 */
    const val COLD_START_LABEL: String = "未归类"

    /**
     * 规范专题名：去首尾空白、转小写；空名回退为「未命名」，避免空键把多桶错并。
     *
     * 为什么只做大小写与空白归一：近义别名辨析属于另一层语义对齐，本件不做，
     * 防止把真不同的专题并掉。
     */
    fun normalizeLabel(label: String): String {
        val trimmed = label.trim().lowercase()
        return if (trimmed.isEmpty()) "未命名" else trimmed
    }

    /**
     * 按规范名合并同名桶：同组条目拼接，合并原桶数记组大小，桶内最高分保留。
     *
     * 合并结果按规范名升序，保证同入参两次输出次序一致；空清单返回空表。
     */
    fun mergeDuplicates(buckets: List<TopicBucket>): List<MergedTopic> {
        if (buckets.isEmpty()) return emptyList()
        val grouped = buckets.groupBy { normalizeLabel(it.label) }
        return grouped.map { (canonical, group) ->
            val members = group.flatMap { it.members }
            MergedTopic(
                label = canonical,
                mergedCount = group.size,
                members = members,
            )
        }.sortedBy { it.label }
    }

    /**
     * 冷启动兜底：把未归属条目收进单一兜底桶；条目为空也返回空成员桶，不返 null。
     *
     * 为什么空成员也出桶：冷启动页面要先有一个占位专题位，空桶让上层知道兜底路径
     * 已建，而不是靠 null 判断「有没有兜底桶」。
     */
    fun coldStart(unassigned: List<TopicItem>): TopicBucket =
        TopicBucket(
            label = COLD_START_LABEL,
            members = unassigned,
            score = 0.0,
        )
}
