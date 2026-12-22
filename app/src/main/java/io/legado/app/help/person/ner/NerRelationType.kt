package io.legado.app.help.person.ner

/**
 * KNOW-NER-01 · 段内动词 → 关系类型判定（纯函数，可单测）。
 *
 * 规格列举的现代文关系词：爱 / 恨 / 杀 / 救 / 追 / 求婚 / 背叛 / 陷害 / 保护 / 照顾；
 * 另保留古籍史传既有关系词（征伐 / 会盟 / 出奔 / 辅佐 / 亲属 / 交游…），
 * 使现代文与古籍两条链路共用同一张关系词表出口。
 *
 * 判定口径：取两人名之间的片段，长词优先（「求婚」先于「求」），命中即收口；
 * 未命中回落 [COOCCUR]「同现」，不猜关系。
 */
object NerRelationType {

    /** 同现兜底标签：段内共现但判不出关系动词。 */
    const val COOCCUR: String = "同现"

    /** 敌对类标签集合：关系图按朱砂虚线契约出边（见 EnmityStyle）。 */
    val HOSTILE_LABELS: Set<String> = setOf("敌对", "仇怨", "背叛", "陷害", "征伐")

    /**
     * 词表：关键词 → 关系标签。按词长降序参与匹配，避免「求婚」被「求」截断。
     * 现代文情感 / 动作关系在前，史传关系词在后。
     */
    private val PATTERNS: List<Pair<String, String>> = listOf(
        // 现代文情感与动作（规格 §6.1 列举词）
        "求婚" to "求婚",
        "背叛" to "背叛",
        "陷害" to "陷害",
        "保护" to "保护",
        "照顾" to "照顾",
        "爱慕" to "爱慕",
        "喜欢" to "爱慕",
        "爱" to "爱慕",
        "恨" to "仇怨",
        "仇视" to "仇怨",
        "追杀" to "敌对",
        "杀害" to "敌对",
        "打死" to "敌对",
        "杀" to "敌对",
        "救" to "救助",
        "搭救" to "救助",
        "追求" to "追求",
        "追" to "追求",
        // 史传既有关系（沿用 PersonGraphExtractor 词表，不另起口径）
        "弑" to "敌对", "诛" to "敌对", "戮" to "敌对", "斩" to "敌对",
        "伐" to "征伐", "攻" to "征伐", "侵" to "征伐", "袭" to "征伐", "围" to "征伐",
        "奔" to "出奔", "逃" to "出奔", "亡" to "出奔",
        "盟" to "会盟", "会" to "会盟", "遇" to "会盟",
        "朝" to "朝聘", "聘" to "朝聘",
        "立" to "拥立", "纳" to "拥立", "废" to "废立",
        "使" to "遣使", "遣" to "遣使",
        "事" to "事奉", "相" to "辅佐", "佐" to "辅佐", "傅" to "辅佐",
        "父" to "亲属", "母" to "亲属", "兄" to "亲属", "弟" to "亲属",
        "子" to "亲属", "女" to "亲属", "妻" to "亲属", "孙" to "亲属",
        "友" to "交游", "善" to "交游", "怨" to "交恶", "恶" to "交恶",
    ).sortedByDescending { it.first.length }

    /** 判定两人名之间片段的关系类型；未命中回落 [COOCCUR]。 */
    fun label(between: String): String {
        if (between.isBlank()) return COOCCUR
        val head = between.take(8)
        for ((kw, label) in PATTERNS) {
            if (head.contains(kw)) return label
        }
        return COOCCUR
    }

    /** 该关系标签是否敌对：敌对类走朱砂虚线契约。 */
    fun isHostile(label: String): Boolean = label in HOSTILE_LABELS
}
