package io.legado.app.core.text.layout.bookmark

/**
 * 删除回执。
 *
 * @property list 删除后的书签表；未命中时原样返回。
 * @property removed 删除成功。
 * @property notFound id 在表中不存在。
 * @property undoable 当前撤销槽已占用（可撤销最近一步）。
 * @property mark 被删书签；未命中为 null。
 */
data class RemoveResult(
    val list: List<Mark>,
    val removed: Boolean,
    val notFound: Boolean,
    val undoable: Boolean,
    val mark: Mark?,
)

/**
 * 撤销回执。
 *
 * @property list 撤销后的书签表；无可撤销步时原样返回。
 * @property restored 书签按记录下标插回。
 * @property nothingToUndo 撤销槽为空，无步可撤。
 */
data class UndoResult(
    val list: List<Mark>,
    val restored: Boolean,
    val nothingToUndo: Boolean,
)

/** 撤销槽：只留最近一步删除，记书签与删除前下标。 */
private data class UndoSlot(val mark: Mark, val index: Int)

/**
 * 删除 / 一步撤销会话：删除回带 (书签, 原下标)，撤销时按原下标插回。
 *
 * 为什么记原下标而不是追加末尾：追加到末尾会破坏章序，撤销前后列表错位；
 * 下标插回才能把书签放回读者当初看到的位置。撤销槽只留最近一步，新删除覆盖旧槽。
 */
class BookmarkUndo private constructor(private var slot: UndoSlot?) {

    /** 当前是否有可撤销步。 */
    val undoable: Boolean get() = slot != null

    /**
     * 删除一条书签；成功后把 (mark, index) 记入撤销槽，覆盖旧槽。
     *
     * @param list 既有书签表；原样读取，返回新表。
     * @param id 目标书签标识。
     * @param stats 可选记账。
     */
    fun remove(list: List<Mark>, id: String, stats: BookmarkStats? = null): RemoveResult {
        val index = list.indexOfFirst { it.id == id }
        if (index < 0) {
            stats?.recordNotFound()
            return RemoveResult(
                list = list.toList(),
                removed = false,
                notFound = true,
                undoable = undoable,
                mark = null,
            )
        }

        val mark = list[index]
        val next = list.toMutableList()
        next.removeAt(index)
        slot = UndoSlot(mark, index)

        stats?.recordUndoable()
        stats?.sample(next)
        return RemoveResult(
            list = next.toList(),
            removed = true,
            notFound = false,
            undoable = true,
            mark = mark,
        )
    }

    /**
     * 撤销最近一步删除：按记录下标插回；插回后清空撤销槽。
     *
     * @param list 当前书签表；原样读取，返回新表。
     * @param stats 可选记账。
     */
    fun undo(list: List<Mark>, stats: BookmarkStats? = null): UndoResult {
        val current = slot
        if (current == null) {
            stats?.recordNothingToUndo()
            return UndoResult(
                list = list.toList(),
                restored = false,
                nothingToUndo = true,
            )
        }

        val next = list.toMutableList()
        // 表在删除后可能又被增删；下标越界时钳到表尾，不追加到末尾之外。
        val insertAt = current.index.coerceIn(0, next.size)
        next.add(insertAt, current.mark)
        slot = null

        stats?.recordRestored()
        stats?.sample(next)
        return UndoResult(
            list = next.toList(),
            restored = true,
            nothingToUndo = false,
        )
    }

    companion object {
        /** 空撤销会话；无撤销步。 */
        val EMPTY: BookmarkUndo = BookmarkUndo(null)
    }
}
