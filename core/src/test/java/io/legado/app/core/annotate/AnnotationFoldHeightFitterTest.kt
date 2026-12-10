package io.legado.app.core.annotate

import io.legado.app.core.annotate.AnnotationFoldHeightState.Fitted
import io.legado.app.core.annotate.AnnotationFoldHeightState.MAX_FOLD_INPUT_COUNT
import io.legado.app.core.annotate.AnnotationFoldHeightState.RejectedCountOverflow
import io.legado.app.core.annotate.AnnotationFoldHeightState.RejectedEmptyCount
import io.legado.app.core.annotate.AnnotationFoldHeightState.RejectedMaxHeightNonPositive
import io.legado.app.core.annotate.AnnotationFoldHeightState.RejectedMinVisibleUnsupported
import io.legado.app.core.annotate.AnnotationFoldHeightState.RejectedRowHeightNonPositive
import io.legado.app.core.annotate.AnnotationFoldHeightState.RejectedZeroFoldedHeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [AnnotationFoldHeightFitter] 批注折叠窗高度适配单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：全显 / 折叠两族、可见条数受高度容量约束、省略条数 = 总条数 − 可见条数、
 * 窗高 = 可见条数 × 行高、六类拒绝分支各自封闭、同输入幂等；每条用例标注「改坏哪条生产规则会让它红」。
 */
class AnnotationFoldHeightFitterTest {

    @Test
    fun `全部条目可容纳时不折叠且省略条数为零`() {
        // 红点：可容纳条目被误判折叠，或全显态仍计省略条数。
        val state = AnnotationFoldHeightFitter.fit(count = 5, rowHeight = 40, maxHeight = 400, minVisibleCount = 2)
        val fitted = state as Fitted
        assertEquals(5, fitted.totalCount)
        assertEquals(5, fitted.visibleCount)
        assertEquals(0, fitted.omittedCount)
        assertEquals(200L, fitted.windowHeight)
        assertFalse(fitted.collapsed)
    }

    @Test
    fun `超出窗高时折叠并按容量折算可见条数`() {
        // 红点：折叠态可见条数超过高度容量，或省略条数与可见条数对账不平。
        val state = AnnotationFoldHeightFitter.fit(count = 10, rowHeight = 40, maxHeight = 200, minVisibleCount = 2)
        val fitted = state as Fitted
        assertTrue(fitted.collapsed)
        assertEquals(5, fitted.visibleCount)
        assertEquals(5, fitted.omittedCount)
        assertEquals(200L, fitted.windowHeight)
    }

    @Test
    fun `总高度恰等于最大窗高判定为全显`() {
        // 红点：边界相等被误判折叠（总高 ≤ 窗高即全显，含相等）。
        val state = AnnotationFoldHeightFitter.fit(count = 5, rowHeight = 40, maxHeight = 200, minVisibleCount = 1)
        val fitted = state as Fitted
        assertFalse(fitted.collapsed)
        assertEquals(5, fitted.visibleCount)
        assertEquals(0, fitted.omittedCount)
    }

    @Test
    fun `总高度超出一行即按容量省略`() {
        // 红点：向下取整口径错位，容量多算一行导致窗高超出最大高度。
        val state = AnnotationFoldHeightFitter.fit(count = 6, rowHeight = 40, maxHeight = 200, minVisibleCount = 1)
        val fitted = state as Fitted
        assertEquals(5, fitted.visibleCount)
        assertEquals(1, fitted.omittedCount)
        assertEquals(200L, fitted.windowHeight)
    }

    @Test
    fun `省略条数等于总条数减可见条数`() {
        // 红点：省略计数漏算或重复计，total = visible + omitted 对账不平。
        val state = AnnotationFoldHeightFitter.fit(count = 8, rowHeight = 30, maxHeight = 120, minVisibleCount = 1)
        val fitted = state as Fitted
        assertEquals(4, fitted.visibleCount)
        assertEquals(4, fitted.omittedCount)
        assertEquals(fitted.visibleCount + fitted.omittedCount, fitted.totalCount)
    }

    @Test
    fun `折叠态可见条数不低于最小显示条数`() {
        // 红点：保底行数被容量折算压穿，可见条数低于 minVisibleCount。
        val state = AnnotationFoldHeightFitter.fit(count = 10, rowHeight = 40, maxHeight = 280, minVisibleCount = 3)
        val fitted = state as Fitted
        assertEquals(7, fitted.visibleCount)
        assertTrue(fitted.visibleCount >= 3)
    }

    @Test
    fun `折叠窗高度等于可见条数乘单条行高`() {
        // 红点：窗高按总条数或容量外取值，未随可见条数折算。
        val state = AnnotationFoldHeightFitter.fit(count = 9, rowHeight = 30, maxHeight = 150, minVisibleCount = 1)
        val fitted = state as Fitted
        assertEquals(5, fitted.visibleCount)
        assertEquals(150L, fitted.windowHeight)
        assertEquals(fitted.visibleCount.toLong() * 30, fitted.windowHeight)
    }

    @Test
    fun `同一输入两次调用结果一致幂等`() {
        // 红点：结果依赖外部状态或调用次序，两次同输入产出不一致。
        val first = AnnotationFoldHeightFitter.fit(count = 7, rowHeight = 35, maxHeight = 140, minVisibleCount = 2)
        val second = AnnotationFoldHeightFitter.fit(count = 7, rowHeight = 35, maxHeight = 140, minVisibleCount = 2)
        assertEquals(first, second)
    }

    @Test
    fun `全显态窗高等于总条数乘单条行高`() {
        // 红点：全显窗高未按总条数折算，或混入折叠态容量口径。
        val state = AnnotationFoldHeightFitter.fit(count = 4, rowHeight = 25, maxHeight = 200, minVisibleCount = 1)
        val fitted = state as Fitted
        assertEquals(100L, fitted.windowHeight)
        assertEquals(4L * 25, fitted.windowHeight)
    }

    @Test
    fun `条数为零走空条数拒绝态`() {
        // 红点：空条数被静默兜底成全显空窗，未落拒绝分支。
        val state = AnnotationFoldHeightFitter.fit(count = 0, rowHeight = 40, maxHeight = 200, minVisibleCount = 1)
        val rejected = state as RejectedEmptyCount
        assertNotNull(rejected.reason)
        assertTrue(rejected.reason.isNotBlank())
    }

    @Test
    fun `行高为零走行高非正拒绝态`() {
        // 红点：零行高被当作可折算口径，触发除零或静默降级。
        val state = AnnotationFoldHeightFitter.fit(count = 5, rowHeight = 0, maxHeight = 200, minVisibleCount = 1)
        val rejected = state as RejectedRowHeightNonPositive
        assertEquals(0, rejected.rowHeight)
        assertTrue(rejected.reason.isNotBlank())
    }

    @Test
    fun `行高为负走行高非正拒绝态`() {
        // 红点：负行高未被闸住，进入高度折算分支。
        val state = AnnotationFoldHeightFitter.fit(count = 5, rowHeight = -8, maxHeight = 200, minVisibleCount = 1)
        val rejected = state as RejectedRowHeightNonPositive
        assertEquals(-8, rejected.rowHeight)
    }

    @Test
    fun `最大高度为零走窗高非正拒绝态`() {
        // 红点：零窗高被兜底成全显或零高度适配，未落拒绝分支。
        val state = AnnotationFoldHeightFitter.fit(count = 5, rowHeight = 40, maxHeight = 0, minVisibleCount = 1)
        val rejected = state as RejectedMaxHeightNonPositive
        assertEquals(0, rejected.maxHeight)
        assertTrue(rejected.reason.isNotBlank())
    }

    @Test
    fun `最大高度为负走窗高非正拒绝态`() {
        // 红点：负窗高未被闸住，进入容量折算分支。
        val state = AnnotationFoldHeightFitter.fit(count = 5, rowHeight = 40, maxHeight = -30, minVisibleCount = 1)
        val rejected = state as RejectedMaxHeightNonPositive
        assertEquals(-30, rejected.maxHeight)
    }

    @Test
    fun `最小显示条数大于总条数走拒绝态`() {
        // 红点：min > count 被静默压成 min = count，未落拒绝分支。
        val state = AnnotationFoldHeightFitter.fit(count = 5, rowHeight = 40, maxHeight = 200, minVisibleCount = 6)
        val rejected = state as RejectedMinVisibleUnsupported
        assertEquals(6, rejected.minVisibleCount)
        assertEquals(5, rejected.totalCount)
        assertEquals(null, rejected.capacity)
    }

    @Test
    fun `最小显示条数为零走拒绝态`() {
        // 红点：零保底行数被当作合法口径，可见条数可被压到 0。
        val state = AnnotationFoldHeightFitter.fit(count = 5, rowHeight = 40, maxHeight = 200, minVisibleCount = 0)
        val rejected = state as RejectedMinVisibleUnsupported
        assertEquals(0, rejected.minVisibleCount)
    }

    @Test
    fun `单条行高超过窗高走零高度拒绝态`() {
        // 红点：一行都容不下时被兜底成零可见条数全显，未落零高度拒绝分支。
        val state = AnnotationFoldHeightFitter.fit(count = 5, rowHeight = 40, maxHeight = 30, minVisibleCount = 1)
        val rejected = state as RejectedZeroFoldedHeight
        assertEquals(40, rejected.rowHeight)
        assertEquals(30, rejected.maxHeight)
        assertTrue(rejected.reason.isNotBlank())
    }

    @Test
    fun `条数超上限走上限拒绝态`() {
        // 红点：超上限被窗内静默截断，未整批拒绝并回报上限口径。
        val state = AnnotationFoldHeightFitter.fit(
            count = MAX_FOLD_INPUT_COUNT + 1,
            rowHeight = 40,
            maxHeight = 400,
            minVisibleCount = 1,
        )
        val rejected = state as RejectedCountOverflow
        assertEquals(MAX_FOLD_INPUT_COUNT + 1, rejected.count)
        assertEquals(MAX_FOLD_INPUT_COUNT, rejected.maxCount)
    }

    @Test
    fun `高度容量装不下最小显示条数走拒绝态`() {
        // 红点：容量不足保底行数时被压穿保底口径，落出可见条数 < min 的适配态。
        val state = AnnotationFoldHeightFitter.fit(count = 10, rowHeight = 40, maxHeight = 80, minVisibleCount = 3)
        val rejected = state as RejectedMinVisibleUnsupported
        assertEquals(3, rejected.minVisibleCount)
        assertEquals(2, rejected.capacity)
    }

    @Test
    fun `入窗条数上限与列表条目上限口径一致`() {
        // 红点：本件另立第二档条数上限，同包出现两套截断口径。
        assertEquals(AnnotationListState.MAX_ENTRY_COUNT, MAX_FOLD_INPUT_COUNT)
        assertTrue(MAX_FOLD_INPUT_COUNT > 0)
    }
}
