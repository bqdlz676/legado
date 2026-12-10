package io.legado.app.core.headinglevel.toc

// 目录偏移修复：抽取乱序时就地夹平到前一条合法偏移，不排序、不丢条目，保证跳转坐标单调
object TocRepair {

    // repair：返回修复后列表与修复条数；首条偏移无可参照基准，保持原值不计入修复
    fun repair(entries: List<TocEntryDraft>): Pair<List<TocEntryDraft>, Int> {
        var prev: Int? = null // 上一条已确认的偏移，作为夹平基准
        var repaired = 0
        val result = entries.map { entry ->
            val base = prev
            when {
                base == null -> {
                    prev = entry.offset // 首条作为基准，不参与修复计数
                    entry
                }
                entry.offset < base -> {
                    // 偏移倒退：夹成前一值，保证后续目录坐标不回退；条目本身保留不删除
                    repaired += 1
                    prev = base
                    entry.copy(offset = base)
                }
                else -> {
                    prev = entry.offset // 偏移不小于前值，维持原值并更新基准
                    entry
                }
            }
        }
        return result to repaired
    }
}
