package io.legado.app.core.emptystate.skeleton.shape

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 骨架布局纯 JVM 校验（只用 org.junit）：块数补行与整块裁切、网格列数分档、固定比例序列
 * 可复现。每条用例标注改坏哪条规则会让它红。
 */
class SkeletonShapeTest {

    @Test
    fun `按可用高与字号档推算可容纳行数`() {
        // 红点：行高 / 行距未按档取，或容量算错，本用例红。
        assertEquals(3, BoneFit.rowsThatFit(100, BoneTextTier.Medium))
        assertEquals(5, BoneFit.rowsThatFit(100, BoneTextTier.Small))
    }

    @Test
    fun `高度不足一行兜底一行不返零行`() {
        // 红点：负高或不足一行返 0 行，骨架会出空白栏，本用例红。
        assertEquals(1, BoneFit.rowsThatFit(1, BoneTextTier.Medium))
        assertEquals(1, BoneFit.rowsThatFit(-40, BoneTextTier.Large))
    }

    @Test
    fun `块数不足填满时接续补整行`() {
        // 红点：不足时不补行，或补出行行序 / 块型错乱，本用例红。
        val blocks = BoneLayout.plan(300, 260, 2, BoneTextTier.Medium)
        val fitted = BoneFit.fit(blocks, capacity = 5, availableWidth = 300, tier = BoneTextTier.Medium)
        assertEquals(5, fitted.size)
        assertEquals(BoneKind.BodyLine, fitted[2].kind)
        assertEquals(2, fitted[2].row)
        assertEquals(4, fitted[4].row)
    }

    @Test
    fun `补行块宽落在最小宽与可用宽之间`() {
        // 红点：补行宽跌破最小宽画成细线残块，或超出可用宽，本用例红。
        val blocks = BoneLayout.plan(300, 260, 1, BoneTextTier.Medium)
        val fitted = BoneFit.fit(blocks, capacity = 4, availableWidth = 300, tier = BoneTextTier.Medium)
        fitted.drop(1).forEach { b ->
            assertTrue(b.width >= BoneLayout.MIN_BLOCK_WIDTH)
            assertTrue(b.width <= 300)
        }
    }

    @Test
    fun `块数超出时裁掉末尾整块不留半块`() {
        // 红点：超出时切出半块，或保留的不是前 N 整块，本用例红。
        val blocks = BoneLayout.plan(300, 300, 7, BoneTextTier.Medium)
        val fitted = BoneFit.fit(blocks, capacity = 4, availableWidth = 300, tier = BoneTextTier.Medium)
        assertEquals(4, fitted.size)
        assertEquals(0, fitted[0].row)
        assertEquals(3, fitted[3].row)
        assertTrue(fitted.all { it.row < 4 })
    }

    @Test
    fun `块数与容量相等原样返回`() {
        val blocks = BoneLayout.plan(300, 200, 3, BoneTextTier.Medium)
        val fitted = BoneFit.fit(blocks, capacity = 3, availableWidth = 300, tier = BoneTextTier.Medium)
        assertEquals(blocks, fitted)
    }

    @Test
    fun `网格列数按可用宽分档`() {
        // 红点：分档边界错位，窄屏挤三列或宽屏只两列，本用例红。
        assertEquals(2, BoneGrid.columnsForWidth(300))
        assertEquals(3, BoneGrid.columnsForWidth(480))
        assertEquals(4, BoneGrid.columnsForWidth(700))
        assertEquals(2, BoneGrid.columnsForWidth(0))
    }

    @Test
    fun `列表排布恒为单列通栏`() {
        // 红点：列表被排进多列，条目卡错位，本用例红。
        val cells = BoneGrid.arrange(5, BoneArrangement.List, 300, 48)
        assertEquals(5, cells.size)
        assertTrue(cells.all { it.col == 0 })
        assertEquals(300, cells[0].width)
        assertEquals(4, cells[4].row)
    }

    @Test
    fun `网格格宽扣固定列间距后均分`() {
        // 红点：格宽未扣列间距，或均分除错列数，本用例红。
        val cells = BoneGrid.arrange(4, BoneArrangement.Grid, 300, 48)
        assertEquals(2, BoneGrid.columnsForWidth(300))
        assertEquals(144, cells[0].width)
    }

    @Test
    fun `网格行列按序号归属`() {
        // 红点：行列归属算反，格落错位置，本用例红。
        val cells = BoneGrid.arrange(4, BoneArrangement.Grid, 300, 48)
        assertEquals(1, cells[3].row)
        assertEquals(1, cells[3].col)
        assertEquals(0, cells[2].col)
    }

    @Test
    fun `同输入两次布局完全一致可复现`() {
        // 红点：宽度混入随机，两次布局漂移，本用例红。
        val first = BoneLayout.plan(320, 240, 4, BoneTextTier.Medium)
        val second = BoneLayout.plan(320, 240, 4, BoneTextTier.Medium)
        assertEquals(first, second)
    }

    @Test
    fun `首行标题条其余为正文行`() {
        val blocks = BoneLayout.plan(300, 200, 4, BoneTextTier.Medium)
        assertEquals(BoneKind.TitleBar, blocks[0].kind)
        assertTrue(blocks.drop(1).all { it.kind == BoneKind.BodyLine })
    }

    @Test
    fun `非法行数返回空表`() {
        assertTrue(BoneLayout.plan(300, 200, 0).isEmpty())
        assertTrue(BoneLayout.plan(300, 200, -3).isEmpty())
    }
}
