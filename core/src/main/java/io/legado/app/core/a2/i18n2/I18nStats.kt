package io.legado.app.core.a2.i18n2

/**
 * 多语层统计快照。
 *
 * @param direct 直接命中次数
 * @param zhFallback 中文回退次数
 * @param enFallback 英文回退次数
 * @param keyFallback 落键名次数
 * @param invalidLocale 非法 locale 收口次数
 * @param bundleCount 解析过的文案键条数（含重复解析同键）
 * @param tagDistribution 三态标记各自条数，键为标记枚举名
 */
data class I18nStatsSnapshot(
    val direct: Int,
    val zhFallback: Int,
    val enFallback: Int,
    val keyFallback: Int,
    val invalidLocale: Int,
    val bundleCount: Int,
    val tagDistribution: Map<String, Int>,
) {
    /** 空基线：各项归零、分布为空映射；供新会话对账起点。 */
    companion object {
        val EMPTY = I18nStatsSnapshot(0, 0, 0, 0, 0, 0, emptyMap())
    }
}

/**
 * 多语层统计记录仪；按回退档位分别留痕，供上层判断语言包完整度。
 *
 * 为什么分档计数而不是只记缺键数：直接命中与各级回退的占比，决定上层该补哪一
 * 档语言；混在一起只能看出「有回退」，定位不到缺口语言。
 */
class I18nStatsRecorder {

    private var direct = 0
    private var zh = 0
    private var en = 0
    private var key = 0
    private var invalid = 0
    private var bundles = 0
    private val tagCounts = mutableMapOf<String, Int>()

    /** 记一次解析到文案键；每个键解析前调用一次。 */
    fun recordBundle() { bundles++ }

    /** 记一次直接命中，连带累计其三态标记分布。 */
    fun recordDirect(tag: EntryTag = EntryTag.ASSUMED) {
        direct++
        bump(tag)
    }

    /** 记一次中文回退，标记为 CLAMPED。 */
    fun recordZhFallback() { zh++; bump(EntryTag.CLAMPED) }

    /** 记一次英文回退，标记为 CLAMPED。 */
    fun recordEnFallback() { en++; bump(EntryTag.CLAMPED) }

    /** 记一次落键名，标记为 INVALID。 */
    fun recordKeyFallback() { key++; bump(EntryTag.INVALID) }

    /** 记一次非法 locale 收口，标记为 INVALID。 */
    fun recordInvalidLocale() { invalid++; bump(EntryTag.INVALID) }

    /** 累计一条三态标记分布。 */
    private fun bump(tag: EntryTag) {
        tagCounts[tag.name] = tagCounts.getOrDefault(tag.name, 0) + 1
    }

    /** 取当前快照；分布映射复制出去，不暴露可变内部状态。 */
    fun snapshot(): I18nStatsSnapshot = I18nStatsSnapshot(
        direct = direct,
        zhFallback = zh,
        enFallback = en,
        keyFallback = key,
        invalidLocale = invalid,
        bundleCount = bundles,
        tagDistribution = tagCounts.toMap(),
    )
}
