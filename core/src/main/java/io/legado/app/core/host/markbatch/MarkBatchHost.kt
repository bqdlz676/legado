package io.legado.app.core.host.markbatch

/**
 * 书签批量操作迁移器（纯 JVM，可单测；无 IO / 协程 / 日志 / 随机 / 平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - [load] 按 [keyOf] 去重、保留先到者与原始顺序；重复装载全量替换并清空旧勾选；
 * - [toggle] 翻转单条勾选，返回翻转后是否选中；键不存在为无效动作，返回 false；
 * - [selectAll] 勾全量；[clear] 仅清勾选，不动条目；
 * - [selected] 按装载原序回告勾选项；[applyDelete] 返回被删项并从集合移除，
 *   空选返回空表不抛，删后勾选一并清空；
 * - [applyRetag] 对已勾选项批量改标；tag 空白记 0、不变更；
 * - [exportLines] 每条一行 `章||区间||批注`，批注为空写 [NOTE_PLACEHOLDER]。
 */
class MarkBatchHost {

    /** 只读累计统计，不参与判定。 */
    var stats: MarkBatchStats = MarkBatchStats.Empty
        private set

    /** 装载条目，保持装载顺序。 */
    private var items: List<BatchItem> = emptyList()

    /** 已勾选键集合；用 LinkedHashSet 保持勾选先后，回告时仍按条目原序排。 */
    private val selectedKeys: MutableSet<String> = LinkedHashSet()

    /** 全量条目副本（原序），供壳层渲染与测试核对。 */
    fun all(): List<BatchItem> = items.toList()

    /** 当前条目总数。 */
    fun size(): Int = items.size

    /** 全量装载：按键去重、保序；旧勾选与旧条目一并替换。 */
    fun load(loaded: List<BatchItem>) {
        val seen = HashSet<String>()
        val kept = ArrayList<BatchItem>()
        for (item in loaded) {
            val key = keyOf(item)
            if (seen.add(key)) kept.add(item)
        }
        items = kept
        selectedKeys.clear()
        stats = stats.bumpLoaded(kept.size)
    }

    /** 翻转单条勾选；返回翻转后是否选中。键不存在不动作，返回 false。 */
    fun toggle(key: String): Boolean {
        if (items.none { keyOf(it) == key }) return false
        return if (selectedKeys.remove(key)) {
            false
        } else {
            selectedKeys.add(key)
            stats = stats.bumpSelected(1)
            true
        }
    }

    /** 全选当前条目；返回新勾中的条数。 */
    fun selectAll(): Int {
        val before = selectedKeys.size
        items.forEach { selectedKeys.add(keyOf(it)) }
        val added = selectedKeys.size - before
        if (added > 0) stats = stats.bumpSelected(added)
        return added
    }

    /** 清空勾选，不动条目集合。 */
    fun clear() {
        selectedKeys.clear()
    }

    /** 已勾选项，按装载原序回告。 */
    fun selected(): List<BatchItem> =
        items.filter { selectedKeys.contains(keyOf(it)) }

    /**
     * 删除已勾选项：返回被删项（原序）并从集合移除；空选返回空表不抛。
     * 删后勾选清空；未勾选项原样保留。
     */
    fun applyDelete(): List<BatchItem> {
        val chosen = selected()
        if (chosen.isEmpty()) return emptyList()
        val chosenKeys = chosen.map { keyOf(it) }.toHashSet()
        items = items.filterNot { chosenKeys.contains(keyOf(it)) }
        selectedKeys.clear()
        stats = stats.bumpDeleted(chosen.size)
        return chosen
    }

    /**
     * 对已勾选项批量改标：把批注覆写为 [tag]，返回受影响条数。
     * [tag] 去空白后为空则记 0、不变更任何条目。
     */
    fun applyRetag(tag: String): Int {
        if (tag.trim().isEmpty()) return 0
        val chosen = selected()
        if (chosen.isEmpty()) return 0
        val chosenKeys = chosen.map { keyOf(it) }.toHashSet()
        items = items.map { item ->
            if (chosenKeys.contains(keyOf(item))) item.copy(note = tag) else item
        }
        stats = stats.bumpRetagged(chosen.size)
        return chosen.size
    }

    /** 导出文本行：每条 `章||区间||批注`；批注为空写 [NOTE_PLACEHOLDER]。 */
    fun exportLines(): List<String> = items.map { item ->
        val note = item.note.ifEmpty { NOTE_PLACEHOLDER }
        item.chapterIndex.toString() + "||" + item.start + "-" + item.end + "||" + note
    }
}
