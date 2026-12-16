package io.legado.app.core.text.layout.geo

/**
 * 五个对照特征：名称完全匹配、别名匹配、级别相合、朝代区间覆盖、上下文含上级政区名。
 * 特征固定为这五项；新增特征必须先扩权重表，禁止在打分件里硬编码加分。
 */
enum class PlaceFeature {
    NAME_EXACT,
    ALIAS,
    LEVEL,
    DYNASTY,
    CONTEXT_PARENT,
}

/**
 * 各项特征权重；全部非负，调用方可整体注入覆盖做手感标定。
 *
 * 〔默认口径〕名称完全匹配最重，别名次之；级别 / 朝代 / 上下文为佐证分。
 * 权重之和为 1 仅作默认便利，打分侧按实际权重之和归一，权值大小本身不要求归一。
 */
data class PlaceWeights(
    val nameExact: Double = 0.40,
    val alias: Double = 0.20,
    val level: Double = 0.15,
    val dynasty: Double = 0.15,
    val context: Double = 0.10,
) {
    /** 权重总和；全 0 时打分侧输出全 0 分，不做除零。 */
    val total: Double get() = nameExact + alias + level + dynasty + context
}

/**
 * 单项特征留痕：是否命中、归一后贡献分量（0..1）。
 *
 * @property feature 命中的特征项。
 * @property hit 该特征是否成立；信息缺失按未成立处理。
 * @property contribution 计入总分的分量；未命中为 0。
 */
data class ScoreReason(
    val feature: PlaceFeature,
    val hit: Boolean,
    val contribution: Double,
)

/**
 * 单条对照打分结果：[score] 落在 0..1，[reasons] 逐项可回源。
 */
data class ScoreResult(
    val score: Double,
    val reasons: List<ScoreReason>,
)

/**
 * 古今地名对照打分器：吃一条提及与一个今地名候选，出 0..1 总分与逐项理由。
 *
 * 〔职责边界〕只算分，不做候选检索、不做排序裁决、不查网络；坐标不参与本件分值，
 * 经纬度缺失照常出分。全部纯函数，不改入参。
 */
class PlaceScorer(
    private val weights: PlaceWeights = PlaceWeights(),
) {

    /**
     * 给 [mention] 与 [place] 算对照分。
     *
     * 归一方式：Σ(权重 × 命中) / 权重总和；权重总和为 0 时总分 0。
     */
    fun score(mention: PlaceMention, place: ModernPlace): ScoreResult {
        val raw = normalize(mention.raw)
        val nameHit = raw.isNotEmpty() && raw == normalize(place.name)
        // 完全匹配与别名互斥：已同名命中不再重复计别名，避免一个名字拿两次名称分。
        val aliasHit = !nameHit && place.aliases.any { normalize(it) == raw }
        val levelHit = mention.level != PlaceLevel.UNKNOWN && mention.level == place.level
        val dynastyHit = dynastyCovered(mention, place)
        val contextHit = contextMentionsParent(mention, place)

        val hits = listOf(nameHit, aliasHit, levelHit, dynastyHit, contextHit)
        val featureOrder = PlaceFeature.entries
        val rawWeights = listOf(
            weights.nameExact,
            weights.alias,
            weights.level,
            weights.dynasty,
            weights.context,
        )
        val total = weights.total
        val reasons = featureOrder.mapIndexed { i, feature ->
            val hit = hits[i]
            val contribution = if (total > 0.0) (rawWeights[i] * if (hit) 1.0 else 0.0) / total else 0.0
            ScoreReason(feature, hit, contribution)
        }
        val score = if (total > 0.0) {
            reasons.sumOf { it.contribution }.coerceIn(0.0, 1.0)
        } else {
            0.0
        }
        return ScoreResult(score, reasons)
    }

    /**
     * 朝代区间覆盖：优先锚年落区间；区间缺一边时退回朝代标签相等；两边都缺记未覆盖。
     */
    private fun dynastyCovered(mention: PlaceMention, place: ModernPlace): Boolean {
        val anchor = mention.anchorYear
        val start = place.eraStart
        val end = place.eraEnd
        if (anchor != null && start != null && end != null) {
            return anchor in start..end
        }
        val dynasty = mention.dynasty?.trim().orEmpty()
        if (dynasty.isNotEmpty()) {
            return dynasty == place.dynastyLabel?.trim().orEmpty()
        }
        return false
    }

    /** 上下文是否含候选的上级政区名（省名或区县名）；上下文为空串记未命中。 */
    private fun contextMentionsParent(mention: PlaceMention, place: ModernPlace): Boolean {
        val context = mention.context.trim()
        if (context.isEmpty()) return false
        val province = place.province.trim()
        val district = place.district.trim()
        if (province.isNotEmpty() && context.contains(province)) return true
        if (district.isNotEmpty() && context.contains(district)) return true
        return false
    }

    /** 名称归一：去首尾空白；不做繁简 / 全半角折叠，那归上层归一器。 */
    private fun normalize(text: String): String = text.trim()
}
