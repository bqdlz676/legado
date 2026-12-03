package io.legado.app.core.dict.ci

/**
 * 词级拼音反查索引：按读音找词条。
 *
 * 多音字同词多拼：词条拼音单元格可能并列多个读音（逗号 / 顿号 / 分号 / 空格分隔），
 * 列首位即主音。反查时主音命中的词条排在次音命中之前；同组内保持存储键序，不重排。
 * 本层只登记词级事实，缺读音不逐字合成（逐字兜底归运行时装配层）。
 */
class CiPinyinIndex private constructor(
    private val entries: List<CiEntry>,
) {

    /**
     * 按读音反查词条；[limit] 截断条数，≤0 返空表。主音命中优先于次音命中。
     */
    fun byPinyin(pinyin: String, limit: Int = Int.MAX_VALUE): List<CiEntry> {
        if (pinyin.isBlank() || limit <= 0) return emptyList()
        val wanted = pinyin.trim()
        val primary = ArrayList<CiEntry>()
        val secondary = ArrayList<CiEntry>()
        for (entry in entries) {
            val readings = readingsOf(entry.pinyin ?: continue)
            val hitIndex = readings.indexOf(wanted)
            when {
                hitIndex < 0 -> continue
                hitIndex == 0 -> primary.add(entry)
                else -> secondary.add(entry)
            }
        }
        return (primary + secondary).take(limit)
    }

    companion object {
        /** 由存储快照建索引；不复制条目，只持只读引用。 */
        fun from(store: CiStore): CiPinyinIndex = CiPinyinIndex(store.all())

        /** 读音单元格拆分：去空白、滤空、保序去重；供主 / 次音分组复用。 */
        internal fun readingsOf(cell: String): List<String> =
            cell.split(' ', ',', '，', ';', '；', '、')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
    }
}
