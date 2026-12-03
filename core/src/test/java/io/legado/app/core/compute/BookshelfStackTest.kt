package io.legado.app.core.compute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BookshelfStack] 书架书脊排布与虚拟卷数单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：单行排布、多行换行、末行左对齐、厚度随页数增、厚度上限、
 * 多卷合成一叠、叠内偏移递增、按最近打开插入、排不下给滚动区间、书数 0、书脊厚 0 拒绝、
 * 行宽 0 拒绝、卷数 0 拒绝、插入位置越界、字号非法、压缩态、分页态、字号加成、确定性；
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class BookshelfStackTest {

    /** 单卷夹具：默认给定显式脊厚，避免页数估算干扰几何断言。 */
    private fun vol(id: String, explicit: Float? = null, pages: Int = 200): ShelfVolume =
        ShelfVolume(volumeId = id, pageCount = pages, explicitThicknessCells = explicit)

    /** 书目夹具：openedAt 大 = 最近打开；卷次可变。 */
    private fun book(id: String, openedAt: Long, vararg volumes: ShelfVolume): ShelfBook =
        ShelfBook(bookId = id, title = id, openedAt = openedAt, volumes = volumes.toList())

    @Test
    fun `单行排布两叠首槽贴左沿次槽按厚度加间隙落位`() {
        // 红点：单行被误判换行，或次槽 x 未按「前叠厚 + 书间间隙」累加，行数 / 落位断言会红。
        val result = BookshelfStack.arrange(
            books = listOf(book("A", 100, vol("a1", 1.0f)), book("B", 90, vol("b1", 1.0f))),
            rowWidthCells = 20f,
            fontSize = 16f,
        )
        assertTrue(result is BookshelfStackResult.Stacked)
        val stacked = result as BookshelfStackResult.Stacked
        assertEquals(1, stacked.rows.size)
        val slots = stacked.rows[0].slots
        assertEquals(2, slots.size)
        assertEquals(0f, slots[0].xCells, 1e-6f)
        assertEquals(1.0f + BookshelfStack.BOOK_GAP_CELLS, slots[1].xCells, 1e-6f)
    }

    @Test
    fun `多行换行行宽不足时另起一行`() {
        // 红点：叠容不下当前行仍硬挤在行内，或换行后行内累加口径错位，行数断言会红。
        val result = BookshelfStack.arrange(
            books = listOf(
                book("A", 100, vol("a1", 1.6f)),
                book("B", 90, vol("b1", 1.6f)),
                book("C", 80, vol("c1", 1.6f)),
            ),
            rowWidthCells = 3.0f,
            fontSize = 16f,
        )
        assertTrue(result is BookshelfStackResult.Stacked)
        val stacked = result as BookshelfStackResult.Stacked
        assertEquals(3, stacked.rows.size)
        stacked.rows.forEach { row -> assertEquals(1, row.slots.size) }
    }

    @Test
    fun `末行左对齐首槽 x 贴零沿不居中`() {
        // 红点：末行被居中或右对齐，首槽 x 不为 0，落位断言会红。
        val result = BookshelfStack.arrange(
            books = listOf(
                book("A", 100, vol("a1", 1.6f)),
                book("B", 90, vol("b1", 1.6f)),
                book("C", 80, vol("c1", 1.6f)),
            ),
            rowWidthCells = 3.0f,
            fontSize = 16f,
        )
        val stacked = result as BookshelfStackResult.Stacked
        assertEquals(0f, stacked.rows.last().slots.first().xCells, 1e-6f)
    }

    @Test
    fun `厚度随页数递增同字号下厚本脊更宽`() {
        // 红点：厚度估算与页数脱钩（常数化 / 递减），薄本厚本相等或更薄，比较断言会红。
        val thin = BookshelfStack.spineThicknessCells(pageCount = 100, fontSize = 16f)
        val thick = BookshelfStack.spineThicknessCells(pageCount = 400, fontSize = 16f)
        assertTrue(thick > thin)
    }

    @Test
    fun `厚度超上限按封顶值夹取不无限增长`() {
        // 红点：厚本脊厚突破上限，一行被一本挤爆，封顶断言会红。
        val capped = BookshelfStack.spineThicknessCells(pageCount = 100_000, fontSize = 16f)
        assertEquals(BookshelfStack.MAX_SPINE_CELLS, capped, 1e-6f)
    }

    @Test
    fun `多卷合成一叠单槽内含全部卷次`() {
        // 红点：同书多卷被拆成多叠分排，槽位数与卷位数断言会红。
        val result = BookshelfStack.arrange(
            books = listOf(
                book("A", 100, vol("a1", 1.0f), vol("a2", 1.0f), vol("a3", 1.0f)),
            ),
            rowWidthCells = 20f,
            fontSize = 16f,
        )
        val stacked = result as BookshelfStackResult.Stacked
        assertEquals(1, stacked.rows[0].slots.size)
        assertEquals(3, stacked.rows[0].slots[0].volumes.size)
    }

    @Test
    fun `叠内偏移逐卷递增末卷为露脊卷`() {
        // 红点：叠内偏移不递增 / 末卷不是露脊卷，偏移序列与露脊厚断言会红。
        val result = BookshelfStack.arrange(
            books = listOf(
                book("A", 100, vol("a1", 1.0f), vol("a2", 1.0f), vol("a3", 1.0f)),
            ),
            rowWidthCells = 20f,
            fontSize = 16f,
        )
        val slot = (result as BookshelfStackResult.Stacked).rows[0].slots[0]
        val offsets = slot.volumes.map { it.offsetCells }
        assertEquals(0f, offsets[0], 1e-6f)
        assertEquals(BookshelfStack.STACK_OFFSET_CELLS, offsets[1], 1e-6f)
        assertEquals(2f * BookshelfStack.STACK_OFFSET_CELLS, offsets[2], 1e-6f)
        assertEquals(slot.volumes.last().spineThicknessCells, slot.spineThicknessCells, 1e-6f)
        val expectWidth = 1.0f + 2f * BookshelfStack.STACK_OFFSET_CELLS
        assertEquals(expectWidth, slot.stackWidthCells, 1e-6f)
    }

    @Test
    fun `新书插入指定位置且排布按最近打开序在前`() {
        // 红点：插入位置被覆盖，或排布未按 openedAt 降序，位置与首槽归属断言会红。
        val older = book("OLD", 10, vol("o1", 1.0f))
        val newer = book("NEW", 100, vol("n1", 1.0f))
        val insertion = BookshelfStack.insertBook(listOf(older), newer, position = 0)
        assertTrue(insertion is ShelfInsertion.Inserted)
        val inserted = insertion as ShelfInsertion.Inserted
        assertEquals("NEW", inserted.books[0].bookId)
        val result = BookshelfStack.arrange(inserted.books, rowWidthCells = 20f, fontSize = 16f)
        val stacked = result as BookshelfStackResult.Stacked
        assertEquals("NEW", stacked.rows[0].slots[0].bookId)
        assertEquals("OLD", stacked.rows[0].slots[1].bookId)
    }

    @Test
    fun `排不下时给出横向滚动区间可滚宽为总宽减可视宽`() {
        // 红点：整架超宽未回传滚动预算，或可滚宽算成负 / 为零，区间断言会红。
        val result = BookshelfStack.arrange(
            books = listOf(
                book("A", 100, vol("a1", 1.0f)),
                book("B", 90, vol("b1", 1.0f)),
                book("C", 80, vol("c1", 1.0f)),
            ),
            rowWidthCells = 2.0f,
            fontSize = 16f,
        )
        val stacked = result as BookshelfStackResult.Stacked
        val total = 3f * 1.0f + 2f * BookshelfStack.BOOK_GAP_CELLS
        assertEquals(total, stacked.overflow.contentWidthCells, 1e-6f)
        assertEquals(total - 2.0f, stacked.overflow.scrollWidthCells, 1e-6f)
        assertTrue(stacked.overflow.scrollWidthCells > 0f)
    }

    @Test
    fun `书数零落数据不足分支不产空行兜底`() {
        // 红点：空架被排成空 Stacked 或抛异常，状态与原因断言会红。
        val result = BookshelfStack.arrange(emptyList(), rowWidthCells = 20f, fontSize = 16f)
        assertTrue(result is BookshelfStackResult.InsufficientData)
        assertEquals(BookshelfInsufficientReason.BOOKSHELF_EMPTY, (result as BookshelfStackResult.InsufficientData).reason)
    }

    @Test
    fun `显式脊厚零走拒绝分支不静默兜底为下限厚`() {
        // 红点：脊厚 ≤ 0 被夹取成下限厚照常排布，状态与原因断言会红。
        val result = BookshelfStack.arrange(
            books = listOf(book("A", 100, vol("a1", 0f))),
            rowWidthCells = 20f,
            fontSize = 16f,
        )
        assertTrue(result is BookshelfStackResult.InsufficientData)
        assertEquals(BookshelfInsufficientReason.SPINE_NON_POSITIVE, (result as BookshelfStackResult.InsufficientData).reason)
    }

    @Test
    fun `行宽零走拒绝分支不按零宽兜底`() {
        // 红点：行宽 ≤ 0 仍进入几何推演，状态与原因断言会红。
        val result = BookshelfStack.arrange(
            books = listOf(book("A", 100, vol("a1", 1.0f))),
            rowWidthCells = 0f,
            fontSize = 16f,
        )
        assertTrue(result is BookshelfStackResult.InsufficientData)
        assertEquals(BookshelfInsufficientReason.ROW_WIDTH_NON_POSITIVE, (result as BookshelfStackResult.InsufficientData).reason)
    }

    @Test
    fun `卷数零走拒绝分支`() {
        // 红点：空卷表被当成无卷本照常排叠，状态与原因断言会红。
        val result = BookshelfStack.arrange(
            books = listOf(book("A", 100)),
            rowWidthCells = 20f,
            fontSize = 16f,
        )
        assertTrue(result is BookshelfStackResult.InsufficientData)
        assertEquals(BookshelfInsufficientReason.VOLUME_COUNT_NON_POSITIVE,
            (result as BookshelfStackResult.InsufficientData).reason)
    }

    @Test
    fun `插入位置越界左右两侧均拒绝不落到位置零`() {
        // 红点：越界位置被夹取到 0 或末尾照常插入，拒绝态与原因断言会红。
        val anchor = book("A", 100, vol("a1", 1.0f))
        val before = BookshelfStack.insertBook(listOf(anchor), book("B", 90, vol("b1", 1.0f)), position = -1)
        assertTrue(before is ShelfInsertion.Rejected)
        assertEquals(BookshelfInsufficientReason.INSERT_POSITION_OUT_OF_RANGE, (before as ShelfInsertion.Rejected).reason)
        val after = BookshelfStack.insertBook(listOf(anchor), book("B", 90, vol("b1", 1.0f)), position = 2)
        assertTrue(after is ShelfInsertion.Rejected)
        assertEquals(BookshelfInsufficientReason.INSERT_POSITION_OUT_OF_RANGE, (after as ShelfInsertion.Rejected).reason)
    }

    @Test
    fun `字号零走拒绝分支`() {
        // 红点：字号 ≤ 0 仍折算厚度档位，状态与原因断言会红。
        val result = BookshelfStack.arrange(
            books = listOf(book("A", 100, vol("a1", 1.0f))),
            rowWidthCells = 20f,
            fontSize = 0f,
        )
        assertTrue(result is BookshelfStackResult.InsufficientData)
        assertEquals(BookshelfInsufficientReason.FONT_SIZE_NON_POSITIVE,
            (result as BookshelfStackResult.InsufficientData).reason)
    }

    @Test
    fun `行越界压缩到可读下限之上落 Compressed 档位比例一致`() {
        // 红点：越界未走压缩，或压缩档位 / 缩放后叠宽不对，状态与几何断言会红。
        val result = BookshelfStack.arrange(
            books = listOf(book("A", 100, vol("a1", 1.6f))),
            rowWidthCells = 1.0f,
            fontSize = 16f,
        )
        assertTrue(result is BookshelfStackResult.Compressed)
        val compressed = result as BookshelfStackResult.Compressed
        val expectRatio = 1.0f / 1.6f
        assertEquals(expectRatio, compressed.ratio, 1e-6f)
        assertEquals(CompressReason.WIDTH_OVERFLOW_COMPRESSED, compressed.reason)
        assertEquals(1.0f, compressed.rows[0].slots[0].stackWidthCells, 1e-6f)
    }

    @Test
    fun `压缩档位低于下限转 Paged 当前页号为零`() {
        // 红点：低于下限仍硬压厚，或分页态缺页号 / 原因，状态与断言会红。
        val result = BookshelfStack.arrange(
            books = listOf(book("A", 100, vol("a1", 3.0f))),
            rowWidthCells = 1.0f,
            fontSize = 16f,
        )
        assertTrue(result is BookshelfStackResult.Paged)
        val paged = result as BookshelfStackResult.Paged
        assertEquals(0, paged.page)
        assertEquals(PagedReason.BELOW_FLOOR_PAGED, paged.reason)
        assertEquals(1, paged.rows.size)
        assertEquals(1, paged.rows[0].slots.size)
    }

    @Test
    fun `字号越大同页数脊厚略增`() {
        // 红点：字号加成系数缺失或反向，大字号本脊厚不增，比较断言会红。
        val small = BookshelfStack.spineThicknessCells(pageCount = 200, fontSize = 16f)
        val large = BookshelfStack.spineThicknessCells(pageCount = 200, fontSize = 24f)
        assertTrue(large > small)
    }

    @Test
    fun `同输入两次排布结果几何一致确定性`() {
        // 红点：排布依赖遍历序 / 哈希序等不确定源，两次落位不一致，逐槽比对断言会红。
        val books = listOf(
            book("A", 100, vol("a1", 1.0f)),
            book("B", 90, vol("b1", 1.2f)),
            book("C", 80, vol("c1", 1.0f)),
        )
        val first = BookshelfStack.arrange(books, rowWidthCells = 20f, fontSize = 16f)
        val second = BookshelfStack.arrange(books, rowWidthCells = 20f, fontSize = 16f)
        val fRows = (first as BookshelfStackResult.Stacked).rows
        val sRows = (second as BookshelfStackResult.Stacked).rows
        assertEquals(fRows.size, sRows.size)
        fRows.forEachIndexed { rowIdx, row ->
            row.slots.forEachIndexed { slotIdx, slot ->
                val other = sRows[rowIdx].slots[slotIdx]
                assertEquals(slot.bookId, other.bookId)
                assertEquals(slot.xCells, other.xCells, 1e-6f)
                assertEquals(slot.stackWidthCells, other.stackWidthCells, 1e-6f)
            }
        }
    }
}
