package io.legado.app.core.text.sortkey

/**
 * 条目字符串比较器：先算 [SortKeys.key] 再按键字典序比；`null` 条目一律排最后。
 *
 * 〔空值口径〕`null` 不参与键比较、不插到有值条目中间——空值插中段会把同一分组劈成两半，
 * 折叠 / 吸顶分组都会错位；双侧 `null` 并列，次序交上层稳定兜底。
 *
 * @param keys 排序键构造器（持有注入的拼音 / 笔画 / 部首回调）
 * @param mode 当前排序模式
 */
class KeyComparator(
    private val keys: SortKeys,
    private val mode: SortMode,
) : Comparator<String?> {

    override fun compare(a: String?, b: String?): Int {
        if (a == null && b == null) return 0
        if (a == null) return 1   // null 排后
        if (b == null) return -1
        return keys.key(a, mode).compareTo(keys.key(b, mode))
    }
}
