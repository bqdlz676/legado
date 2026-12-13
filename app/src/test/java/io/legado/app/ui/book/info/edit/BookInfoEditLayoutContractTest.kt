package io.legado.app.ui.book.info.edit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书信息编辑页布局契约单测（纯 JVM，只用 org.junit + Kotlin 原生值类型，不引 Compose / Android）。
 *
 * 对账口径：旧 `activity_book_info_edit.xml` 逐槽位 —— 字段列 0dp/weight=1/marginStart=10dp/
 * 单行；动作行三槽位 weight=1/minHeight=48dp/maxLines=1/gravity=center/ellipsize=end/
 * autoSize uniform 10–14sp 步长 1；简介 minLines=4/gravity=top|start/逻辑方向间距。
 */
class BookInfoEditLayoutContractTest {

    private val contract = BookInfoEditLayoutContract.CURRENT

    @Test
    fun `字段列权重起始边距单行口径对齐旧XML`() {
        val column = contract.fieldColumn
        assertEquals(1f, column.weight, 0f)
        assertEquals(10, column.marginStartDp)
        assertTrue(column.singleLine)
    }

    @Test
    fun `动作行等分权重48dp单行截断居中缩字口径对齐旧XML`() {
        val row = contract.actionRow
        assertEquals(3, row.slotCount)
        assertEquals(1f, row.shareWeight, 0f)
        assertEquals(48, row.minHeightDp)
        assertEquals(1, row.maxLines)
        assertEquals("center", row.gravity)
        assertEquals("end", row.ellipsize)
        val autoSize = row.autoSize
        assertTrue(autoSize.enabled)
        assertEquals(10, autoSize.minTextSizeSp)
        assertEquals(14, autoSize.maxTextSizeSp)
        assertEquals(1, autoSize.stepGranularitySp)
    }

    @Test
    fun `简介四行预留顶部起始对齐逻辑方向口径对齐旧XML`() {
        val intro = contract.intro
        assertEquals(4, intro.minLines)
        assertEquals("top|start", intro.gravity)
        assertTrue(intro.logicalDirection)
    }
}
