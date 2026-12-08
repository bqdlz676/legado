package io.legado.app.core.shelfpin.pin

/**
 * 解除固定。
 */
object PinRelease {

    // 移除：bookId 不存在时原样返回且不改顺序（避免无谓复制列表，调用方可直接比对原实例）
    fun remove(entries: List<PinEntry>, bookId: String): List<PinEntry> {
        if (entries.none { it.bookId == bookId }) return entries
        return entries.filterNot { it.bookId == bookId }
    }
}
