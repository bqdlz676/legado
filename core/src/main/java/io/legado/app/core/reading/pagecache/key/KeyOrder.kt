package io.legado.app.core.reading.pagecache.key

/**
 * 页键全序：先章后页，与正文物理先后一致，供排序、二分查找与去重。
 *
 * 〔比较序为何章先于页〕
 * 阅读推进方向本身就是外层容器先于内层定位：章是外层容器，页是章内最内层；
 * 外层不同时内层数字没有可比性（第 2 章第 0 页恒在第 1 章末页之后）。
 * 故字典序依次为 [chapter] → [page]，与既有 [ReadPosition] 比较序同系。
 *
 * 〔非法键排位〕非法键排在所有合法键之后，非法键彼此相等；合法判定只认 [PageKey.valid]。
 */
object KeyOrder {

    /** 全序比较：负 表示 a 在前，正 表示 a 在后，0 表示同位。 */
    fun compare(a: PageKey, b: PageKey): Int {
        if (a.valid && !b.valid) return -1
        if (!a.valid && b.valid) return 1
        if (!a.valid && !b.valid) return 0
        a.chapter.compareTo(b.chapter).let { if (it != 0) return it }
        return a.page.compareTo(b.page)
    }

    fun isBefore(a: PageKey, b: PageKey): Boolean = compare(a, b) < 0

    fun isAfter(a: PageKey, b: PageKey): Boolean = compare(a, b) > 0

    /** 同位判定：两端均合法且章、页相同；非法键互不相同位。 */
    fun same(a: PageKey, b: PageKey): Boolean =
        a.valid && b.valid && a.chapter == b.chapter && a.page == b.page

    /** 按全序升序排序；不入参 null，元素为非法键时排在末尾。 */
    fun sorted(keys: List<PageKey>): List<PageKey> =
        keys.sortedWith(Comparator { x, y -> compare(x, y) })

    /** 排序后相邻去重；保留首次出现顺序位置（升序后的首次）。 */
    fun distinct(keys: List<PageKey>): List<PageKey> {
        val out = ArrayList<PageKey>()
        for (key in sorted(keys)) {
            if (out.isEmpty() || !same(out.last(), key)) out.add(key)
        }
        return out
    }
}
