package io.legado.app.core.lexicon.rhyme2

/**
 * 平水韵 106 韵条目快照：韵目代表字 → 韵部编号。
 *
 * @property title 韵目代表字（如「东」）
 * @property section 声部卷次：上平 / 下平 / 上声 / 去声 / 入声
 * @property ordinal 本声部内序号（一东 = 1）
 * @property rhymeNo 全局韵部编号 1..106，按上平、下平、上声、去声、入声连排
 */
data class RhymeEntry(
    val title: String,
    val section: String,
    val ordinal: Int,
    val rhymeNo: Int,
)

/**
 * 平水韵韵目表（106 韵口径：上平 15、下平 15、上声 29、去声 30、入声 17）。
 *
 * 判定口径：
 * - 只收韵目代表字；韵内其余归属字不在本件猜，查不到一律 [entryOf] 返 null。
 * - 空串、纯空白、多字串、非韵目字同样返 null，不做形近 / 同音兜底。
 * - 表目沿用《佩文诗韵》所承平水 106 韵；入声 17 韵中「铎」并入「药」，不另立目。
 */
object Pingshui {

    private val sections: List<Pair<String, List<String>>> = listOf(
        "上平" to listOf(
            "东", "冬", "江", "支", "微", "鱼", "虞", "齐",
            "佳", "灰", "真", "文", "元", "寒", "删",
        ),
        "下平" to listOf(
            "先", "萧", "肴", "豪", "歌", "麻", "阳", "庚",
            "青", "蒸", "尤", "侵", "覃", "盐", "咸",
        ),
        "上声" to listOf(
            "董", "肿", "讲", "纸", "尾", "语", "麌", "荠",
            "蟹", "贿", "轸", "吻", "阮", "旱", "潸", "铣",
            "筱", "巧", "皓", "哿", "马", "养", "梗", "迥",
            "有", "寝", "感", "俭", "豏",
        ),
        "去声" to listOf(
            "送", "宋", "绛", "寘", "未", "御", "遇", "霁",
            "泰", "卦", "队", "震", "问", "愿", "翰", "谏",
            "霰", "啸", "效", "号", "箇", "祃", "漾", "敬",
            "径", "宥", "沁", "勘", "艳", "陷",
        ),
        "入声" to listOf(
            "屋", "沃", "觉", "质", "物", "月", "曷", "黠",
            "屑", "药", "陌", "锡", "职", "缉", "合", "叶", "洽",
        ),
    )

    private val byTitle: Map<String, RhymeEntry> = buildMap {
        var no = 0
        sections.forEach { (section, titles) ->
            titles.forEachIndexed { index, title ->
                no++
                put(title, RhymeEntry(title, section, index + 1, no))
            }
        }
    }

    /** 查韵目；未收录返 null（miss，不猜）。 */
    fun entryOf(title: String): RhymeEntry? = byTitle[title]

    /** 全部 106 条目，顺序即全局编号。 */
    fun all(): List<RhymeEntry> = sections.flatMap { (section, titles) ->
        titles.mapIndexed { index, title ->
            byTitle.getValue(title).copy(section = section, ordinal = index + 1)
        }
    }
}
