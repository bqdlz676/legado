package io.legado.app.core.text.layout.geo

/**
 * 地名对照一趟的统计口径快照。
 *
 * @property mentions 提及总条数（含未解析上的）。
 * @property resolved 可解析条数：裁决态为唯一命中或歧义（有有效对照分）。
 * @property ambiguous 其中标歧义的条数。
 * @property averageScore 可解析条目的首选平均分（0..1）；无可解析条目记 0。
 * @property topLevel 出现次数最多的提及级别；空输入为 null。
 */
data class GeoStatsSnapshot(
    val mentions: Int,
    val resolved: Int,
    val ambiguous: Int,
    val averageScore: Double,
    val topLevel: PlaceLevel?,
)

/**
 * 地名对照计数器：逐次喂入提及与消歧结论，出与输入逐项对账的快照。
 *
 * 〔口径〕计数器由调用方喂值，自身不持有检索句柄；快照与内部计数脱钩，后续累加不改快照。
 */
class GeoStats {

    private var mentions: Int = 0
    private var resolved: Int = 0
    private var ambiguous: Int = 0
    private var scoreSum: Double = 0.0
    private var scoredMentions: Int = 0
    private val levelCounts: MutableMap<PlaceLevel, Int> = mutableMapOf()

    /** 记录一次提及及其消歧结论；不改入参。 */
    fun record(mention: PlaceMention, resolution: Resolution) {
        mentions += 1
        levelCounts[mention.level] = (levelCounts[mention.level] ?: 0) + 1

        val verdict = resolution.verdict
        if (verdict is ResolutionVerdict.None) return
        val bestScore = resolution.ordered.firstOrNull()?.score ?: return
        resolved += 1
        if (verdict is ResolutionVerdict.Ambiguous) ambiguous += 1
        scoreSum += bestScore
        scoredMentions += 1
    }

    /** 取当前统计快照；返回值与内部计数脱钩。 */
    fun snapshot(): GeoStatsSnapshot {
        val average = if (scoredMentions > 0) scoreSum / scoredMentions else 0.0
        return GeoStatsSnapshot(
            mentions = mentions,
            resolved = resolved,
            ambiguous = ambiguous,
            averageScore = average.coerceIn(0.0, 1.0),
            topLevel = dominantLevel(),
        )
    }

    /** 众数级别；并列时按枚举声明顺序取先出现的那一项，保证结果确定。 */
    private fun dominantLevel(): PlaceLevel? {
        if (levelCounts.isEmpty()) return null
        return PlaceLevel.entries.maxByOrNull { level -> levelCounts[level] ?: 0 }
    }
}
