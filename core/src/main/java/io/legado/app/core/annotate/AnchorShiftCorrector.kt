package io.legado.app.core.annotate

import io.legado.app.core.annotate.AnchorShiftState.AnchorRange
import io.legado.app.core.annotate.AnchorShiftState.ShiftEvent.Delete
import io.legado.app.core.annotate.AnchorShiftState.ShiftEvent.Insert
import io.legado.app.core.annotate.AnchorShiftState.InvalidationReason.RangeCollapsed
import io.legado.app.core.annotate.AnchorShiftState.InvalidationReason.RangeDeletedWhole
import io.legado.app.core.annotate.AnchorShiftState.MAX_COORDINATE
import io.legado.app.core.annotate.AnchorShiftState.MAX_EVENT_SPAN
import io.legado.app.core.annotate.AnchorShiftState.RejectReason.EventIllegal
import io.legado.app.core.annotate.AnchorShiftState.RejectReason.RangeIllegal
import io.legado.app.core.annotate.AnchorShiftState.ShiftEvent
import io.legado.app.core.annotate.AnchorShiftState.ShiftState
import io.legado.app.core.annotate.AnchorShiftState.ShiftState.Invalidated
import io.legado.app.core.annotate.AnchorShiftState.ShiftState.Rejected
import io.legado.app.core.annotate.AnchorShiftState.ShiftState.ShiftedRight
import io.legado.app.core.annotate.AnchorShiftState.ShiftState.Shrunk
import io.legado.app.core.annotate.AnchorShiftState.ShiftState.Untouched
import io.legado.app.core.annotate.AnchorShiftState.ShiftEvent.Delete

/**
 * 批注锚点偏移校正器：给定批注区间与一次正文编辑事件，按坐标算术出五态封闭结果的纯函数内核。
 *
 * 纯函数：不读时钟、不抛运行时异常、不就地改动入参；模型与阈值见 [AnchorShiftState]。
 * 本件只做坐标平移 / 收缩 / 失效判定，片段身份找回、跨版重锚归 [AnnotationAnchor] 与
 * `AnchorRelocator`，有效性相似度判定归 [AnnotationValidity]，交互与回显归接线层。
 *
 * 〔单次校正口径〕半开区间 `[start, end)`，坐标为编辑前旧坐标：
 * - 插入在区间前（`pos < start`）或区间后（`pos >= end`）：两端同向右移 [length]。
 * - 插入落在区间内（`start <= pos < end`）：止端右移 [length]、起点固定，原片段完整留在起点侧。
 * - 删除完全在区间前（`deleteEnd <= start`）：两端同向左移删除长度；完全在区间后不影响。
 * - 删除完整覆盖区间：失效（[RangeDeletedWhole]）；部分覆盖：收缩并给新止，塌缩为空再失效
 *   （[RangeCollapsed]）。
 * - 起点 ≥ 止点、坐标为负、位置 / 长度非法、跨度超上限：拒绝态携带原因，不静默兜底。
 *
 * 〔累积与幂等〕[correctAll] 按事件原序逐条喂入前一次结果；到达失效 / 拒绝终止态即短路，
 * 后续事件不再套用。所有入口纯函数，同一区间同一事件重复调用结果相等，不持有内部可变状态。
 */
object AnchorShiftCorrector {

    /**
     * 单次校正入口：先验区间合法性，再按事件类型分流；一次调用只处理一个编辑事件。
     *
     * @param range 批注原始区间
     * @param event 单次编辑事件（插入 / 删除）
     */
    fun correct(range: AnchorRange, event: ShiftEvent): ShiftState {
        validateRange(range)?.let { return it }
        return when (event) {
            is Insert -> applyInsert(range, event)
            is Delete -> applyDelete(range, event)
        }
    }

    /**
     * 累积校正入口：按 [events] 原序逐条套用前一次校正结果，多次连续编辑累计位移。
     *
     * @param range 批注原始区间
     * @param events 编辑事件序列；空序列返回 [Untouched]
     * @return 最终状态；中途失效 / 拒绝即短路返回该终止态，不再处理后续事件
     */
    fun correctAll(range: AnchorRange, events: List<ShiftEvent>): ShiftState {
        validateRange(range)?.let { return it }

        var working = range
        var last: ShiftState = Untouched
        for (event in events) {
            val next = correct(working, event)
            when (next) {
                is Untouched -> Unit
                is ShiftedRight -> {
                    working = next.range
                    last = next
                }
                is Shrunk -> {
                    working = next.range
                    last = next
                }
                is Invalidated, is Rejected -> return next
            }
        }
        return last
    }

    /** 区间合法性校验：坐标非负、起点 ≤ 止点、未超坐标上界；空区间（起点 == 止点）合法。 */
    private fun validateRange(range: AnchorRange): Rejected? {
        val illegal = range.start < 0 || range.end < 0 ||
            range.start > range.end ||
            range.start > MAX_COORDINATE || range.end > MAX_COORDINATE
        return if (illegal) {
            Rejected(
                reason = RangeIllegal,
                message = "批注区间 [${range.start}, ${range.end}) 非法：坐标为负、起点大于止点或超出上界 $MAX_COORDINATE",
            )
        } else {
            null
        }
    }

    /** 插入事件分流：区间前 / 后整体右移，区间内只动止端；0 长度为空操作。 */
    private fun applyInsert(range: AnchorRange, insert: Insert): ShiftState {
        val spanIllegal = insert.pos < 0 || insert.length < 0 ||
            insert.pos > MAX_COORDINATE || insert.length > MAX_EVENT_SPAN
        if (spanIllegal) {
            return Rejected(
                reason = EventIllegal,
                message = "插入事件非法：位置 ${insert.pos}、长度 ${insert.length} 为负或超出上限（位置 $MAX_COORDINATE / 跨度 $MAX_EVENT_SPAN）",
            )
        }
        if (insert.length == 0) return Untouched

        return when {
            insert.pos < range.start -> shiftBoth(range, insert.length)
            insert.pos >= range.end -> shiftBoth(range, insert.length)
            else -> {
                val newEnd = range.end + insert.length
                Shrunk(
                    newStart = range.start,
                    newEnd = newEnd,
                    range = range.copy(start = range.start, end = newEnd),
                )
            }
        }
    }

    /** 删除事件分流：区间前整体左移，区间后不受影响，全覆盖失效，部分覆盖收缩。 */
    private fun applyDelete(range: AnchorRange, delete: Delete): ShiftState {
        val span = delete.end - delete.start
        val spanIllegal = delete.start < 0 || delete.end < 0 ||
            delete.start > delete.end ||
            delete.start > MAX_COORDINATE || delete.end > MAX_COORDINATE ||
            span > MAX_EVENT_SPAN
        if (spanIllegal) {
            return Rejected(
                reason = EventIllegal,
                message = "删除事件非法：区间 [${delete.start}, ${delete.end}) 起止倒置、坐标为负、超上界或跨度超出 $MAX_EVENT_SPAN",
            )
        }

        return when {
            delete.end <= range.start -> shiftBoth(range, -span)
            delete.start >= range.end -> Untouched
            delete.start <= range.start && delete.end >= range.end ->
                Invalidated(reason = RangeDeletedWhole, original = range)
            else -> shrinkAfterDelete(range, delete, span)
        }
    }

    /** 两端同向平移：[delta] 正为右移、负为左移；返回携带增量的平移态。 */
    private fun shiftBoth(range: AnchorRange, delta: Int): ShiftedRight {
        val newStart = range.start + delta
        val newEnd = range.end + delta
        return ShiftedRight(
            delta = delta,
            range = range.copy(start = newStart, end = newEnd),
        )
    }

    /** 部分删除收缩：前缀被删则起点内移到删除起点；删到止端则新止取删除起点，否则止端内移删除长度。 */
    private fun shrinkAfterDelete(range: AnchorRange, delete: Delete, span: Int): ShiftState {
        val newStart = if (delete.start <= range.start) delete.start else range.start
        val newEnd = when {
            delete.end >= range.end -> delete.start
            else -> range.end - span
        }
        if (newStart >= newEnd) {
            return Invalidated(reason = RangeCollapsed, original = range)
        }
        return Shrunk(
            newStart = newStart,
            newEnd = newEnd,
            range = range.copy(start = newStart, end = newEnd),
        )
    }
}
