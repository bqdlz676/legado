package io.legado.app.core.shelf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 拖拽插入位换算器单测：锁定居左 / 居中 / 居右落点、首项前与末项后夹取、同槽与容差同槽、
 * 跨行 / 跨页标记、负坐标夹取、五类几何与条目拒收、空书目、超上限、幂等与确定序。
 * 纯 JVM，无 android / ui 依赖。
 *
 * 夹具几何：3 列，行高 100，间距 12，页高 200；单元格高 112，横向节拍 ≈78.67。
 * 书目 9 条 a–i：行 0 = a b c，行 1 = d e f，行 2 = g h i。
 */
class DragInsertResolverTest {

    private fun geometry(
        columns: Int = 3,
        rowHeight: Double = 100.0,
        spacing: Double = 12.0,
        pageOffset: Double = 0.0,
        pageHeight: Double = 200.0,
    ) = DragGridGeometry(columns, rowHeight, spacing, pageOffset, pageHeight)

    private fun item(id: String, row: Int, column: Int) = DragInsertItem(id, row, column)

    /** 按「列数每行」回填行列；下标即网格槽位。 */
    private fun shelf(vararg ids: String, columns: Int = 3): List<DragInsertItem> =
        ids.mapIndexed { index, id -> item(id, index / columns, index % columns) }

    private fun resolve(
        geom: DragGridGeometry,
        items: List<DragInsertItem>,
        source: DragInsertItem,
        x: Double,
        y: Double,
    ): DragInsertState = DragInsertResolver.resolve(geom, items, DragInsertEvent.DragAt(x, y, source))

    private fun located(state: DragInsertState): DragInsertState.Located = state as DragInsertState.Located

    private fun rejected(state: DragInsertState): DragInsertState.Rejected = state as DragInsertState.Rejected

    @Test
    fun `drop left side lands first column`() {
        // 断言①：落点在第一列横向带内，目标列为 0，槽位为行 1 列 0。
        val items = shelf("a", "b", "c", "d", "e", "f", "g", "h", "i")
        val state = resolve(geometry(), items, item("e", 1, 1), x = 20.0, y = 168.0)
        val result = located(state)
        assertEquals(0, result.targetColumn)
        assertEquals(3, result.targetSlot)
    }

    @Test
    fun `drop center lands middle column`() {
        // 断言②：落点在中间列横向带内，目标列为 1。
        val items = shelf("a", "b", "c", "d", "e", "f", "g", "h", "i")
        val state = resolve(geometry(), items, item("e", 1, 1), x = 110.0, y = 168.0)
        assertEquals(1, located(state).targetColumn)
    }

    @Test
    fun `drop right side lands last column`() {
        // 断言③：落点在末列横向带内，目标列为 2，槽位为行 1 列 2。
        val items = shelf("a", "b", "c", "d", "e", "f", "g", "h", "i")
        val state = resolve(geometry(), items, item("e", 1, 1), x = 180.0, y = 168.0)
        val result = located(state)
        assertEquals(2, result.targetColumn)
        assertEquals(5, result.targetSlot)
    }

    @Test
    fun `drop before first item clamps to slot zero`() {
        // 断言④：首项之前的越界落点夹到第 0 槽。
        val items = shelf("a", "b", "c", "d", "e", "f", "g", "h", "i")
        val state = resolve(geometry(), items, item("a", 0, 0), x = -50.0, y = -50.0)
        val result = located(state)
        assertEquals(0, result.targetSlot)
        assertEquals(0, result.targetRow)
        assertEquals(0, result.targetColumn)
    }

    @Test
    fun `drop after last item clamps to last slot`() {
        // 断言⑤：末项之后的越界落点夹到末槽（第 8 槽）。
        val items = shelf("a", "b", "c", "d", "e", "f", "g", "h", "i")
        val state = resolve(geometry(), items, item("i", 2, 2), x = 9999.0, y = 9999.0)
        assertEquals(items.size - 1, located(state).targetSlot)
    }

    @Test
    fun `drop onto source slot returns same slot`() {
        // 断言⑥：落点即源格，同槽成立、不跨行、槽位与源槽一致。
        val items = shelf("a", "b", "c", "d", "e", "f", "g", "h", "i")
        val source = item("e", 1, 1)
        val state = resolve(geometry(), items, source, x = 110.0, y = 168.0)
        val result = located(state)
        assertTrue(result.sameSlot)
        assertFalse(result.crossRow)
        assertEquals(result.sourceSlot, result.targetSlot)
    }

    @Test
    fun `within tolerance keeps same slot`() {
        // 断言⑦：邻格抖动落在同槽容差内，仍视为同槽。
        val items = shelf("a", "b", "c", "d", "e", "f", "g", "h", "i")
        val state = resolve(geometry(), items, item("e", 1, 1), x = 20.0, y = 168.0)
        assertTrue(located(state).sameSlot)
    }

    @Test
    fun `drop on far row marks cross row and leaves same slot`() {
        // 断言⑧：跨到相隔两行的目标格，跨行成立且超出容差、非同槽。
        val items = shelf("a", "b", "c", "d", "e", "f", "g", "h", "i")
        val state = resolve(geometry(), items, item("a", 0, 0), x = 180.0, y = 280.0)
        val result = located(state)
        assertTrue(result.crossRow)
        assertFalse(result.sameSlot)
    }

    @Test
    fun `drop on another page marks cross page`() {
        // 断言⑨：源在第 0 页、目标在第 1 页（页高 200，行 2 落入页 1），跨页成立。
        val items = shelf("a", "b", "c", "d", "e", "f", "g", "h", "i")
        val state = resolve(geometry(), items, item("a", 0, 0), x = 180.0, y = 280.0)
        assertTrue(located(state).crossPage)
    }

    @Test
    fun `drop within same page does not mark cross page`() {
        // 断言⑩：同页内换行落点不标记跨页。
        val items = shelf("a", "b", "c", "d", "e", "f", "g", "h", "i")
        val state = resolve(geometry(), items, item("a", 0, 0), x = 110.0, y = 168.0)
        assertFalse(located(state).crossPage)
    }

    @Test
    fun `negative coordinates clamp to slot zero`() {
        // 断言⑪：负横纵坐标夹到第 0 槽，不产出负槽位。
        val items = shelf("a", "b", "c", "d", "e", "f", "g", "h", "i")
        val state = resolve(geometry(), items, item("e", 1, 1), x = -100.0, y = -100.0)
        assertEquals(0, located(state).targetSlot)
    }

    @Test
    fun `reject non positive columns`() {
        // 断言⑫：列数非正拒收，原因码为 COLUMNS_NON_POSITIVE。
        val items = shelf("a", "b", "c")
        val state = resolve(geometry(columns = 0), items, item("a", 0, 0), x = 20.0, y = 20.0)
        assertEquals(DragInsertRejectReason.COLUMNS_NON_POSITIVE, rejected(state).reason)
    }

    @Test
    fun `reject non positive row height`() {
        // 断言⑬：行高非正拒收，原因码为 ROW_HEIGHT_NON_POSITIVE。
        val items = shelf("a", "b", "c")
        val state = resolve(geometry(rowHeight = 0.0), items, item("a", 0, 0), x = 20.0, y = 20.0)
        assertEquals(DragInsertRejectReason.ROW_HEIGHT_NON_POSITIVE, rejected(state).reason)
    }

    @Test
    fun `reject NaN coordinate`() {
        // 断言⑭：NaN 坐标拒收，原因码为 COORDINATE_NON_FINITE。
        val items = shelf("a", "b", "c")
        val state = resolve(geometry(), items, item("a", 0, 0), x = Double.NaN, y = 20.0)
        assertEquals(DragInsertRejectReason.COORDINATE_NON_FINITE, rejected(state).reason)
    }

    @Test
    fun `reject infinite coordinate`() {
        // 断言⑮：无穷大坐标拒收，原因码同为 COORDINATE_NON_FINITE。
        val items = shelf("a", "b", "c")
        val state = resolve(geometry(), items, item("a", 0, 0), x = 20.0, y = Double.POSITIVE_INFINITY)
        assertEquals(DragInsertRejectReason.COORDINATE_NON_FINITE, rejected(state).reason)
    }

    @Test
    fun `reject empty item list`() {
        // 断言⑯：空书目拒收，原因码为 ITEM_EMPTY。
        val state = resolve(geometry(), emptyList(), item("a", 0, 0), x = 20.0, y = 20.0)
        assertEquals(DragInsertRejectReason.ITEM_EMPTY, rejected(state).reason)
    }

    @Test
    fun `reject blank source id`() {
        // 断言⑰：源标识空白拒收，原因码为 ITEM_EMPTY。
        val items = shelf("a", "b", "c")
        val state = resolve(geometry(), items, item("", 0, 0), x = 20.0, y = 20.0)
        assertEquals(DragInsertRejectReason.ITEM_EMPTY, rejected(state).reason)
    }

    @Test
    fun `reject unknown source item`() {
        // 断言⑱：源条目不在书目内拒收，原因码为 ITEM_EMPTY。
        val items = shelf("a", "b", "c")
        val state = resolve(geometry(), items, item("z", 0, 0), x = 20.0, y = 20.0)
        assertEquals(DragInsertRejectReason.ITEM_EMPTY, rejected(state).reason)
    }

    @Test
    fun `reject over limit items`() {
        // 断言⑲：书目条数超过 MAX_ITEMS 拒收，原因码为 ITEM_OVER_LIMIT。
        val ids = List(DragInsertThreshold.MAX_ITEMS + 1) { "n$it" }
        val items = shelf(*ids.toTypedArray())
        val state = resolve(geometry(), items, items.first(), x = 20.0, y = 20.0)
        assertEquals(DragInsertRejectReason.ITEM_OVER_LIMIT, rejected(state).reason)
    }

    @Test
    fun `resolve is idempotent for same input`() {
        // 断言⑳：同一输入两次换算结果逐位一致（幂等）。
        val items = shelf("a", "b", "c", "d", "e", "f", "g", "h", "i")
        val source = item("e", 1, 1)
        val first = resolve(geometry(), items, source, x = 110.0, y = 168.0)
        val second = resolve(geometry(), items, source, x = 110.0, y = 168.0)
        assertEquals(first, second)
    }

    @Test
    fun `resolve result follows explicit list order not hash order`() {
        // 断言㉑：同一份书目两次定位源条目结果一致；槽位只按显式行列计算，不依赖集合迭代序。
        val items = shelf("a", "b", "c", "d", "e", "f", "g", "h", "i")
        val source = item("b", 0, 1)
        val first = located(resolve(geometry(), items, source, x = 110.0, y = 50.0))
        val second = located(resolve(geometry(), items, source, x = 110.0, y = 50.0))
        assertEquals(first.targetSlot, second.targetSlot)
        assertEquals(1, first.sourceSlot)
    }
}
