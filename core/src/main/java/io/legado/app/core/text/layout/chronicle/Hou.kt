package io.legado.app.core.text.layout.chronicle

/**
 * 一候（七十二候之一）。
 *
 * @property termIndex 所属节气序位 0–23（立春起）。
 * @property houIndex 节气内候位 0 初候 / 1 次候 / 2 末候。
 * @property name 候名原文；缺失为 null，由 [label] 占位。
 * @property label 落定候名：原文或「第 N 候」占位。
 * @property unnamed 候名缺失，使用占位名。
 * @property startOffset 节气内起始日序偏移（含）。
 * @property endOffset 节气内结束日序偏移（不含）；每候五日，末候亦五日。
 */
data class Hou(
    val termIndex: Int,
    val houIndex: Int,
    val name: String?,
    val label: String,
    val unnamed: Boolean,
    val startOffset: Int,
    val endOffset: Int,
)

/** 候查询结论；越界时 [hou] 为 null。 */
data class HouMatch(val hou: Hou?, val invalid: Boolean)

/** 每候五日；一节气三候共十五日。 */
private const val HOU_DAYS = 5

/** 七十二候名表，序位与 [Terms] 对齐：立春起逐节气、初候 / 次候 / 末候。 */
private val HOU_NAMES: List<List<String>> = listOf(
    listOf("东风解冻", "蛰虫始振", "鱼陟负冰"),
    listOf("獭祭鱼", "候雁北", "草木萌动"),
    listOf("桃始华", "仓庚鸣", "鹰化为鸠"),
    listOf("玄鸟至", "雷乃发声", "始电"),
    listOf("桐始华", "田鼠化为鴽", "虹始见"),
    listOf("萍始生", "鸣鸠拂其羽", "戴胜降于桑"),
    listOf("蝼蝈鸣", "蚯蚓出", "王瓜生"),
    listOf("苦菜秀", "靡草死", "麦秋至"),
    listOf("螳螂生", "鵙始鸣", "反舌无声"),
    listOf("鹿角解", "蜩始鸣", "半夏生"),
    listOf("温风至", "蟋蟀居壁", "鹰始鸷"),
    listOf("腐草为萤", "土润溽暑", "大雨时行"),
    listOf("凉风至", "白露生", "寒蝉鸣"),
    listOf("鹰乃祭鸟", "天地始肃", "禾乃登"),
    listOf("鸿雁来", "玄鸟归", "群鸟养羞"),
    listOf("雷始收声", "蛰虫坯户", "水始涸"),
    listOf("鸿雁来宾", "雀入大水为蛤", "菊有黄华"),
    listOf("豺乃祭兽", "草木黄落", "蛰虫咸俯"),
    listOf("水始冰", "地始冻", "雉入大水为蜃"),
    listOf("虹藏不见", "天气上升地气下降", "闭塞而成冬"),
    listOf("鹖鴠不鸣", "虎始交", "荔挺出"),
    listOf("蚯蚓结", "麋角解", "水泉动"),
    listOf("雁北乡", "鹊始巢", "雉始雊"),
    listOf("鸡始乳", "征鸟厉疾", "水泽腹坚"),
)

/**
 * 候名落定：原文为空时用「第 N 候」占位并标 unnamed。
 *
 * 为什么占位名带序位：候名缺失不影响候位编排，下游排版仍能按序位落版，不留空白态。
 */
fun resolveLabel(name: String?, houIndex: Int): Pair<String, Boolean> {
    if (name == null) return "第 ${houIndex + 1} 候" to true
    return name to false
}

/**
 * 取指定节气内的一候；节气序位或候位越界判 [HouMatch.invalid]，不抛异常。
 */
fun houOf(termIndex: Int, houIndex: Int): HouMatch {
    if (termIndex < 0 || termIndex >= HOU_NAMES.size) return HouMatch(hou = null, invalid = true)
    if (houIndex < 0 || houIndex >= 3) return HouMatch(hou = null, invalid = true)
    val rawName = HOU_NAMES[termIndex][houIndex]
    val (label, unnamed) = resolveLabel(rawName, houIndex)
    val start = houIndex * HOU_DAYS
    return HouMatch(
        hou = Hou(
            termIndex = termIndex,
            houIndex = houIndex,
            name = rawName,
            label = label,
            unnamed = unnamed,
            startOffset = start,
            endOffset = start + HOU_DAYS,
        ),
        invalid = false,
    )
}
