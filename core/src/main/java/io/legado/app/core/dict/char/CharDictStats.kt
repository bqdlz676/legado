package io.legado.app.core.dict.char

/**
 * 字书索引对账统计：总字数、多音字数、有异体字数、有说文条目数。
 *
 * 口径：多音字 = 读音列表 ≥ 2；异体字 = 异体列表非空；说文条目数取 [ShuowenIndex] 入账条数。
 * 统计只读快照，不回写索引；缺索引按 0 计，不抛。
 */
data class CharDictStats(
    val totalChars: Int,
    val polyphonicChars: Int,
    val variantChars: Int,
    val shuowenEntries: Int,
)

object CharDictStatsResolver {
    /** 由字典索引与可选说文索引汇总；用法条数不进本统计（用例量归 UsageIndex 自报）。 */
    fun from(dict: CharDictIndex, shuowen: ShuowenIndex? = null): CharDictStats {
        var polyphonic = 0
        var variant = 0
        dict.all().forEach { entry ->
            if (entry.pinyin.size >= 2) polyphonic++
            if (entry.variants.isNotEmpty()) variant++
        }
        return CharDictStats(
            totalChars = dict.size(),
            polyphonicChars = polyphonic,
            variantChars = variant,
            shuowenEntries = shuowen?.size() ?: 0,
        )
    }
}
