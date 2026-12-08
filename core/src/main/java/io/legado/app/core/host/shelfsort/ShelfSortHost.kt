package io.legado.app.core.host.shelfsort

import io.legado.app.core.host.shelfsort.SortableBook
import io.legado.app.core.host.shelfsort.SortEvent
import io.legado.app.core.host.shelfsort.SortKey
import io.legado.app.core.host.shelfsort.SortOrder
import io.legado.app.core.host.shelfsort.SortState
import io.legado.app.core.host.shelfsort.ShelfSortStatsRecorder

/**
 * 排序态显式四态：Ready / Degraded / Empty / Failed。
 *
 * Degraded = 当前键位上存在缺失字段的书；缺失书排末尾且不参与比较。
 */
sealed interface SortHostState {

    /** 数据齐备：[sorted] 为当前键位 + 方向下的有序列表。 */
    data class Ready(
        val state: SortState,
        val sorted: List<SortableBook>,
        val missing: Int,
        val clamped: Int,
    ) : SortHostState

    /** 有缺失字段记录；[missing] 为缺失条数，列表仍给出可排序部分。 */
    data class Degraded(
        val state: SortState,
        val sorted: List<SortableBook>,
        val missing: Int,
        val clamped: Int,
    ) : SortHostState

    /** 零书：列表为空，数据链路正常。 */
    data class Empty(
        val state: SortState,
        val sorted: List<SortableBook>,
        val missing: Int,
        val clamped: Int,
    ) : SortHostState

    /** 数据缺失：携带可读原因。 */
    data class Failed(
        val reason: String,
    ) : SortHostState
}

/** 回执标记：OK 通过；CLAMPED 有进度越界被钳制；INVALID 终端态驳回。 */
enum class SortMark {

    OK,
    CLAMPED,
    INVALID,
}

/**
 * 排序状态机回执。
 *
 * @param state 迁移后的排序态
 * @param mark 判定标记
 * @param reason 拦截原因；正常通过为 null
 */
data class SortResult(
    val state: SortHostState,
    val mark: SortMark,
    val reason: String?,
)

/** 带原始下标的排序项：等值元素按下标次序兜底，保证稳定排序。 */
private data class Indexed(
    val index: Int,
    val book: SortableBook,
)

/**
 * 书架排序状态机（纯 JVM，无渲染）。
 *
 * 迁移口径：
 * - 稳定排序：等值元素保持输入序；次序键为原始下标，不依赖 sortBy 稳定性。
 * - 缺失字段一律排末尾，不论升降序，不参与比较；条数计入 missing。
 * - progress 越界钳到 [0,1]，不滤掉；钳制数计入 clamped。
 * - Failed 态为终端语义：除 DataReady / DataMissing 外事件驳回不动。
 */
class ShelfSortHost {

    private var books: List<SortableBook> = emptyList()
    private var sortState: SortState = SortState(SortKey.NAME, SortOrder.ASC)
    private var missing: Int = 0
    private var clamped: Int = 0
    private var state: SortHostState = SortHostState.Empty(
        sortState,
        emptyList(),
        missing = 0,
        clamped = 0,
    )
    private val recorder = ShelfSortStatsRecorder()

    /** 投递一个排序事件，返回迁移回执。 */
    fun accept(event: SortEvent): SortResult {
        recorder.recordEvent()
        return when (event) {
            is SortEvent.DataReady -> onDataReady(event.books)
            is SortEvent.DataMissing -> onDataMissing(event.reason)
            is SortEvent.SetKey -> onSetKey(event.key)
            is SortEvent.ToggleOrder -> onToggleOrder()
            is SortEvent.Reset -> onReset()
        }
    }

    /** 当前累计统计只读快照。 */
    fun stats(): ShelfSortStats = recorder.snapshot()

    private fun onDataReady(books: List<SortableBook>): SortResult {
        this.books = books
        rebuild()
        return result()
    }

    private fun onDataMissing(reason: String): SortResult {
        state = SortHostState.Failed(reason)
        return SortResult(state, SortMark.OK, reason)
    }

    private fun onSetKey(key: SortKey): SortResult {
        failedGuard()?.let { return it }
        // 最近阅读按规格默认降序（新读在前）；其余键位默认升序。
        val order = if (key == SortKey.RECENT_READ) SortOrder.DESC else SortOrder.ASC
        sortState = SortState(key, order)
        rebuild()
        return result()
    }

    private fun onToggleOrder(): SortResult {
        failedGuard()?.let { return it }
        val flipped = if (sortState.order == SortOrder.ASC) SortOrder.DESC else SortOrder.ASC
        sortState = sortState.copy(order = flipped)
        rebuild()
        return result()
    }

    private fun onReset(): SortResult {
        sortState = SortState(SortKey.NAME, SortOrder.ASC)
        rebuild()
        return result()
    }

    private fun failedGuard(): SortResult? {
        if (state !is SortHostState.Failed) return null
        recorder.recordInvalid()
        recorder.recordRejected()
        return SortResult(state, SortMark.INVALID, "数据缺失态，事件被驳回")
    }

    private fun result(): SortResult {
        val mark = when {
            state is SortHostState.Failed -> SortMark.INVALID
            clamped > 0 -> SortMark.CLAMPED
            else -> SortMark.OK
        }
        return SortResult(state, mark, null)
    }

    private fun rebuild() {
        missing = books.count { !hasValue(it) }
        clamped = books.count { val p = it.progress; p != null && (p < 0f || p > 1f) }
        if (clamped > 0) recorder.recordClamped()
        val sorted = sortBooks()
        val next = when {
            books.isEmpty() -> SortHostState.Empty(sortState, sorted, missing, clamped)
            missing > 0 -> {
                recorder.recordDegraded()
                SortHostState.Degraded(sortState, sorted, missing, clamped)
            }
            else -> SortHostState.Ready(sortState, sorted, missing, clamped)
        }
        state = next
    }

    private fun hasValue(book: SortableBook): Boolean = when (sortState.key) {
        SortKey.NAME -> book.name.isNotEmpty()
        SortKey.RECENT_READ -> book.lastReadAt != null
        SortKey.PROGRESS -> book.progress != null
        SortKey.SIZE -> book.sizeBytes != null
    }

    private fun sortBooks(): List<SortableBook> {
        val indexed = books.mapIndexed { index, book -> Indexed(index, book) }
        val present = indexed.filter { hasValue(it.book) }
        val absent = indexed.filter { !hasValue(it.book) }
        val base = comparatorFor(sortState.key)
        val comparator = if (sortState.order == SortOrder.DESC) base.reversed() else base
        val ordered = present.sortedWith(comparator.thenBy { it.index })
        return ordered.map { it.book } + absent.map { it.book }
    }

    private fun comparatorFor(key: SortKey): Comparator<Indexed> = Comparator { a, b ->
        when (key) {
            SortKey.NAME -> compareCodePoints(a.book.name, b.book.name)
            SortKey.RECENT_READ -> compareNullableLong(a.book.lastReadAt, b.book.lastReadAt)
            SortKey.PROGRESS -> clampedProgress(a.book).compareTo(clampedProgress(b.book))
            SortKey.SIZE -> compareNullableLong(a.book.sizeBytes, b.book.sizeBytes)
        }
    }

    /** 缺失项已在排序前滤到末尾；此处仅做防御性兜底，null 按相等处理。 */
    private fun compareNullableLong(x: Long?, y: Long?): Int {
        if (x == null || y == null) return 0
        return x.compareTo(y)
    }

    private fun clampedProgress(book: SortableBook): Float {
        val progress = book.progress ?: return 0f
        return when {
            !progress.isFinite() -> 0f
            progress < 0f -> 0f
            progress > 1f -> 1f
            else -> progress
        }
    }

    private fun compareCodePoints(x: String, y: String): Int {
        val xp = codePoints(x)
        val yp = codePoints(y)
        val common = minOf(xp.size, yp.size)
        for (i in 0 until common) {
            if (xp[i] != yp[i]) return xp[i] - yp[i]
        }
        return xp.size - yp.size
    }

    private fun codePoints(text: String): List<Int> {
        val out = ArrayList<Int>()
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            out.add(cp)
            i += if (Character.isSupplementaryCodePoint(cp)) 2 else 1
        }
        return out
    }
}
