package io.legado.app.ui.map.globe.astro.cosmo

/**
 * 附录 M · 国学 deity 接入前的史源 / 红线过滤（纯 JVM，平台无关）。
 *
 * 〔史源过滤〕只收上古神话、宗教、民间信仰来源；小说、历史演义 / 史传来源的神祇不进国学宇宙观层，
 * 避免把小说人物当神明供奉。
 *
 * 〔红线词〕名称 / 司职 / 备注一旦命中吉凶、宜忌、起断卦、纳音、祈福供奉、灵验许愿保佑、算命占卜
 * 等占卜吉凶话术，一律拦下；国学层只讲礼制、月令、五行、星官，不做吉凶断语。
 *
 * 〔口径〕过滤在接入前收口：被拦条目不进星官 / 神位注册表，渲染层只看到通过过滤的清单。
 */
data class DeityEntry(
    val id: String,
    val name: String,
    /** 来源谱系：上古 / 民间 / 道教 / 佛教 / 小说 / 历史 … */
    val pantheon: String,
    /** 司职 / 领域描述。 */
    val domain: String,
    /** 来源书名 / 史料锚点。 */
    val sourceBook: String,
    val note: String,
)

object DeitySourceFilter {

    /** 允许接入的谱系。 */
    private val ALLOWED_PANTHEON = setOf("上古", "民间", "道教", "佛教", "神话", "礼制")

    /** 拒绝接入的史源谱系（小说 / 演义 / 史传人物）。 */
    private val REJECTED_PANTHEON = setOf("小说", "历史", "史传", "演义", "虚构")

    /** 占卜吉凶红线词；命中任一即拦下。 */
    private val REDLINE_WORDS = listOf(
        "吉凶", "宜忌", "起卦", "断卦", "解卦", "测字", "纳音",
        "祈福", "供奉", "灵验", "许愿", "保佑", "算命", "占卜", "求签", "签文",
    )

    /**
     * 条目是否允许接入。
     */
    fun allowed(entry: DeityEntry): Boolean = rejectReason(entry) == null

    /**
     * 返回拒绝原因；通过为 null。
     * 先看谱系，再扫红线词，原因可读，供登记 / 日志留痕。
     */
    fun rejectReason(entry: DeityEntry): String? {
        if (entry.pantheon in REJECTED_PANTHEON) {
            return "史源谱系「${entry.pantheon}」不接入国学层"
        }
        if (entry.pantheon !in ALLOWED_PANTHEON) {
            return "谱系「${entry.pantheon}」不在允许清单"
        }
        val haystack = "${entry.name} ${entry.domain} ${entry.note}"
        val hit = REDLINE_WORDS.firstOrNull { it in haystack }
        if (hit != null) return "命中红线词「$hit」"
        return null
    }

    /** 批量过滤：只留通过项。 */
    fun filter(entries: List<DeityEntry>): List<DeityEntry> = entries.filter { allowed(it) }
}
