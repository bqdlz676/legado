package io.legado.app.core.text.sortkey

/**
 * 排序后的分组结果：有序组名 + 组内已排好的条目。
 *
 * @param name 桶名（音序 / Unicode 为 A–Z 字母；笔画为「n画」；部首为「部首n」；无法归类与空值并入 `#`）
 * @param items 组内条目，已按 [KeyComparator] 排好；`null` 条目收在 `#` 桶末尾
 */
data class SortGroup(
    val name: String,
    val items: List<String?>,
)

/**
 * 首字分组器：按首字键分桶，返回桶名有序、桶内条目已排的分组列表。
 *
 * 〔桶序口径〕音序 / Unicode 按 A–Z 字母升序；笔画 / 部首按桶内数值升序；`#` 桶（缺键、
 * 非字母、空值）恒在最后。组内条目交 [KeyComparator] 排，本件不另立比较规则。
 *
 * @param keys 排序键构造器（持有注入回调，桶名提取与组内排序共用同一套口径）
 */
class SortGroups(private val keys: SortKeys) {

    /** 分组入口：空输入返空列表；不就地改写入参列表。 */
    fun group(texts: List<String?>, mode: SortMode): List<SortGroup> {
        val comparator = KeyComparator(keys, mode)
        val buckets = LinkedHashMap<String, MutableList<String?>>()
        for (text in texts) {
            buckets.getOrPut(bucketOf(text, mode)) { mutableListOf() }.add(text)
        }
        return buckets.map { (name, items) -> SortGroup(name, items.sortedWith(comparator)) }
            .sortedWith(groupComparator(mode))
    }

    /** 取条目所属桶名；`null` / 空白条目直接进 `#` 桶。 */
    private fun bucketOf(text: String?, mode: SortMode): String {
        if (text.isNullOrEmpty()) return "#"
        return when (mode) {
            SortMode.PINYIN -> pinyinBucket(text)
            SortMode.STROKE -> strokeBucket(text)
            SortMode.RADICAL -> radicalBucket(text)
            SortMode.UNICODE -> unicodeBucket(text)
        }
    }

    /** 音序桶：首字拼音首字母大写；缺拼音或首字母非 A–Z 归 `#`。 */
    private fun pinyinBucket(text: String): String {
        val head = keys.pinyinOf(firstChar(text))?.trim()?.firstOrNull() ?: return "#"
        val upper = head.uppercaseChar()
        return if (upper in 'A'..'Z') upper.toString() else "#"
    }

    /** 笔画桶：首字笔画数；缺笔画归 `#`。 */
    private fun strokeBucket(text: String): String {
        val n = keys.strokesOf(firstChar(text)) ?: return "#"
        return "${n}画"
    }

    /** 部首桶：首字部首序号；缺部首归 `#`。 */
    private fun radicalBucket(text: String): String {
        val n = keys.radicalOf(firstChar(text)) ?: return "#"
        return "部首$n"
    }

    /** Unicode 桶：首字符为 ASCII 字母则大写归桶；其余（含汉字 / 数字 / 符号）归 `#`。 */
    private fun unicodeBucket(text: String): String {
        val c = firstChar(text).firstOrNull() ?: return "#"
        return if (c in 'a'..'z' || c in 'A'..'Z') c.uppercaseChar().toString() else "#"
    }

    /** 桶间排序：`#` 桶恒殿后；字母桶按名，数值桶按抽出的数字。 */
    private fun groupComparator(mode: SortMode): Comparator<SortGroup> = when (mode) {
        SortMode.PINYIN, SortMode.UNICODE ->
            compareBy({ bucketTier(it.name) }, { it.name })
        SortMode.STROKE, SortMode.RADICAL ->
            compareBy({ bucketTier(it.name) }, { bucketNumber(it.name) })
    }

    /** 桶层级：`#` 桶为 1 殿后，其余为 0 在前。 */
    private fun bucketTier(name: String): Int = if (name == "#") 1 else 0

    /** 从数值桶名抽整数；抽不到给最大值，确保坏名排在合法数值桶之后、`#` 桶之前不串位。 */
    private fun bucketNumber(name: String): Int =
        name.filter { it.isDigit() }.toIntOrNull() ?: Int.MAX_VALUE

    /** 取首字（按码点，代理对不拆半）；调用前已判非空。 */
    private fun firstChar(text: String): String {
        val cp = text.codePointAt(0)
        return StringBuilder().appendCodePoint(cp).toString()
    }
}
