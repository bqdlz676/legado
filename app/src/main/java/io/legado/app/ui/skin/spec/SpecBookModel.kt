package io.legado.app.ui.skin.spec

/**
 * 装帧规格展览 · 纯 JVM 视图模型。
 *
 * 职责边界：规格快照由 [SpecBookBridge] 逐条调 core 回读；本类只做搜索归一、分组归类与
 * 空态 / 异常态文案收口，不重复实现 core 的度量规则。搜索匹配命中条目名 / 稳定 id /
 * core Host 类名 / 族名；空查询回全量，无命中上屏「未找到匹配」空态文案。
 */

/**
 * 展览视图态（不可变，外部只读）。
 *
 * @property entries 经搜索过滤后的规格条目。
 * @property query 当前搜索词（归一前原文）。
 * @property emptyReason 无命中时的空态 / 异常文案；有命中为 null。
 */
data class SpecBookView(
    val entries: List<SpecEntry>,
    val query: String,
    val emptyReason: String?,
)

class SpecBookModel(
    private val bridge: SpecBookBridge = SpecBookBridge(),
) {

    /** 首屏全量规格快照（构造时经 bridge 调 core 一次）。 */
    private val entries: List<SpecEntry> = bridge.load()

    /** 全量条目（未过滤）。 */
    fun allEntries(): List<SpecEntry> = entries

    /** 按搜索词过滤；空查询回全量，无命中给空态文案。 */
    fun search(query: String): SpecBookView {
        val q = query.trim().lowercase()
        if (entries.isEmpty()) {
            return SpecBookView(emptyList(), query, "暂无装帧规格数据")
        }
        if (q.isEmpty()) {
            return SpecBookView(entries, query, null)
        }
        val matched = entries.filter { entry -> matches(entry, q) }
        val reason = if (matched.isEmpty()) "未找到匹配「${query.trim()}」的装帧规格" else null
        return SpecBookView(matched, query, reason)
    }

    /** 条目是否命中搜索词：条目名 / 稳定 id / Host 类名 / 族名任一包含。 */
    private fun matches(entry: SpecEntry, q: String): Boolean {
        if (entry.label.lowercase().contains(q)) return true
        if (entry.key.lowercase().contains(q)) return true
        if (entry.hostName.lowercase().contains(q)) return true
        val familyLabel = SpecFamily.entries.firstOrNull { it.id == entry.familyId }?.label
        return familyLabel?.lowercase()?.contains(q) == true
    }
}
