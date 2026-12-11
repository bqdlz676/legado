package io.legado.app.ui.book.read.ink

/**
 * 落文 · 横排目录模型（D20，长计划 N-018 的纯逻辑部分）。
 *
 * 为什么不直接复用旧壳的目录：旧目录是 ListView + Adapter，条目只带标题与 url，
 * 没有「同名章怎么区分」「长目录开在当前位置」「按词过滤」这三件事；横排目录三件都要，
 * 而这三件都是纯计算，与渲染无关，所以单独收在这里，UI 只消费 [InkTocEntry] 列表。
 *
 * 不持状态：本件不存"当前章"，当前章由调用方把 currentUrl 传进来，避免第二份进度镜像（R5）。
 */
data class InkTocEntry(
    /** 展示用标题：同名章会带「· 第N章」后缀，保证列表里两行可区分。 */
    val title: String,
    /** 章节定位 url，原样来自书源章节列表，不改写。 */
    val url: String,
    /** 在全书章节里的原始下标（0 起），跳转与进度计算都以它为准。 */
    val index: Int,
)

object InkTocBuilder {

    /**
     * 由章节标题与 url 两个平行列表构造目录。
     *
     * 兜底口径：
     * - 标题空白 → 用「第N章」占位（不丢条目，丢条目会让下标与全书错位）；
     * - url 空白 → 保留条目但 url 置空串，点击时由调用方按 index 回源（比直接丢掉安全）；
     * - 两个列表长度不一致 → 以较短者为准并截断，绝不越界读。
     */
    fun build(titles: List<String?>, urls: List<String?>): List<InkTocEntry> {
        val size = minOf(titles.size, urls.size)
        val raw = ArrayList<InkTocEntry>(size)
        for (i in 0 until size) {
            val title = titles[i]?.trim().takeUnless { it.isNullOrEmpty() } ?: "第${i + 1}章"
            raw.add(InkTocEntry(title = title, url = urls[i].orEmpty(), index = i))
        }
        return disambiguate(raw)
    }

    /**
     * 同名消歧：同名章节从第二处起追加「· 第N章」。
     * 为什么必须做：史书里「列传第一」「列传第二」常被书源写成同一个「列传」，
     * 目录里出现三行一模一样的字，用户点哪一行都像点错。
     */
    private fun disambiguate(entries: List<InkTocEntry>): List<InkTocEntry> {
        val seen = HashMap<String, Int>()
        return entries.map { entry ->
            val count = (seen[entry.title] ?: 0) + 1
            seen[entry.title] = count
            if (count == 1) entry else entry.copy(title = "${entry.title} · 第${entry.index + 1}章")
        }
    }

    /**
     * 当前章下标；找不到返回 -1（调用方据此不滚到任何一行，而不是滚到第 0 行骗人）。
     * url 为空时按 -1 处理：空串在多个书里都可能出现，按它匹配会把目录滚到错误位置。
     */
    fun currentIndex(entries: List<InkTocEntry>, currentUrl: String?): Int {
        if (currentUrl.isNullOrBlank()) return -1
        return entries.indexOfFirst { it.url == currentUrl }
    }

    /**
     * 打开目录时以当前章为中心的窗口；当前章未知（-1）时从头部开。
     * 为什么给窗口而不给全量：一千章的书一次铺一千行，首帧必掉；窗口 60 行足够上下拨。
     */
    fun window(entries: List<InkTocEntry>, centerIndex: Int, radius: Int = 30): List<InkTocEntry> {
        if (entries.isEmpty()) return emptyList()
        val r = radius.coerceAtLeast(1)
        val center = if (centerIndex in entries.indices) centerIndex else 0
        val from = (center - r).coerceAtLeast(0)
        val to = (center + r).coerceAtMost(entries.lastIndex)
        return entries.subList(from, to + 1)
    }

    /**
     * 目录内搜索：标题包含关键词（忽略大小写与首尾空白）。
     * 关键词空白时返回空列表而不是全量——空搜索框显示全量会让用户以为列表被重置。
     */
    fun search(entries: List<InkTocEntry>, keyword: String?): List<InkTocEntry> {
        val k = keyword?.trim().orEmpty()
        if (k.isEmpty()) return emptyList()
        return entries.filter { it.title.contains(k, ignoreCase = true) }
    }
}
