package io.legado.app.core.text.layout.orient

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 横竖排坐标、顺序与切换保位置单测（纯 JVM，只用 org.junit）。
 *
 * 夹具网格：3 行 × 3 字，版心原点 (10,20)，字格 40×60；顺序表每行 3 字，共 9 字，
 * 序号 0-2 属行 0，3-5 属行 1，6-8 属行 2。每条用例标注改坏哪条生产规则会让它红。
 */
class OrientTest {

    private val box = PageBox(x0 = 10f, y0 = 20f, lineCount = 3, charsPerLine = 3, charWidth = 40f, charHeight = 60f)
    private val map = OrderMap(listOf(3, 3, 3))

    /** ① 横排 (0,0) 在左上：x 最小、y 最小；末字在右下。 */
    @Test
    fun `horizontal origin at top left`() {
        // 改坏：横排 x/y 方向取反，或原点镜像到右沿 → 本用例红。
        val head = GlyphCoord(0, 0).toPage(box, WritingMode.HORIZONTAL)
        assertEquals(10f, head.x, 1e-6f)
        assertEquals(20f, head.y, 1e-6f)

        val tail = GlyphCoord(2, 2).toPage(box, WritingMode.HORIZONTAL)
        assertEquals(90f, tail.x, 1e-6f)
        assertEquals(140f, tail.y, 1e-6f)
    }

    /** ② 竖排 (0,0) 在右上：列号 0 贴右沿、行内序号 0 贴顶沿。 */
    @Test
    fun `vertical origin at top right`() {
        // 改坏：竖排列号 0 错落左沿，或 y 方向反置 → 本用例红。
        val head = GlyphCoord(0, 0).toPage(box, WritingMode.VERTICAL)
        assertEquals(90f, head.x, 1e-6f)
        assertEquals(20f, head.y, 1e-6f)
    }

    /** ③ 竖排列序从右向左：列号递增 x 递减；阅读序号列 0 先于列 1、列 2。 */
    @Test
    fun `vertical columns run right to left`() {
        // 改坏：列号递增仍向右排，或列间序号不按右先左后 → 本用例红。
        val col0 = GlyphCoord(0, 0).toPage(box, WritingMode.VERTICAL).x
        val col1 = GlyphCoord(1, 0).toPage(box, WritingMode.VERTICAL).x
        val col2 = GlyphCoord(2, 0).toPage(box, WritingMode.VERTICAL).x
        assertTrue(col0 > col1)
        assertTrue(col1 > col2)

        assertEquals(0, map.readingRank(GlyphCoord(0, 0), WritingMode.VERTICAL))
        assertEquals(3, map.readingRank(GlyphCoord(1, 0), WritingMode.VERTICAL))
        assertEquals(6, map.readingRank(GlyphCoord(2, 0), WritingMode.VERTICAL))
    }

    /** ④ 阅读序号两模式一致：第 n 个字在横 / 竖排下序号与行列坐标都不漂移。 */
    @Test
    fun `rank keeps same nth glyph across modes`() {
        // 改坏：竖排序号按镜像列号另算一套前缀和，同一 n 两模式落点不同 → 本用例红。
        for (n in 0 until map.totalChars) {
            val h = requireNotNull(map.coordOfRank(n, WritingMode.HORIZONTAL)) { "横排坐标应在场" }
            val v = requireNotNull(map.coordOfRank(n, WritingMode.VERTICAL)) { "竖排坐标应在场" }
            assertEquals(h, v)
            assertEquals(n, map.readingRank(h, WritingMode.HORIZONTAL))
            assertEquals(n, map.readingRank(v, WritingMode.VERTICAL))
        }
    }

    /** ⑤ rank→coord 与 coord→rank 互逆：九宫格逐点往返不丢坐标。 */
    @Test
    fun `rank and coord round trip inverse`() {
        // 改坏：前缀和漏算上行字数，或反查回退一行 → 往返坐标漂移。
        for (line in 0 until 3) {
            for (char in 0 until 3) {
                val coord = GlyphCoord(line, char)
                val rank = requireNotNull(map.readingRank(coord, WritingMode.HORIZONTAL)) { "阅读序号应在场" }
                assertEquals(coord, requireNotNull(map.coordOfRank(rank, WritingMode.HORIZONTAL)) { "往返坐标应在场" })
            }
        }
        assertNull(map.readingRank(GlyphCoord(3, 0), WritingMode.HORIZONTAL))
        assertNull(map.coordOfRank(9, WritingMode.HORIZONTAL))
    }

    /** ⑥ 切模式保位置（行数足够）：旧坐标 → 序号 → 新坐标，序号不变且不钳制。 */
    @Test
    fun `flip keeps reading position when layout fits`() {
        // 改坏：切换时直接镜像坐标，或中转序号取错 → 落点跳行；误置 clamped → 本用例红。
        val result = FlipKeep.flipPosition(
            oldCoord = GlyphCoord(1, 1),
            oldMode = WritingMode.HORIZONTAL,
            newMode = WritingMode.VERTICAL,
            oldMap = map,
            newMap = map,
        )
        assertFalse(result.clamped)
        assertEquals(4, map.readingRank(result.coord, WritingMode.VERTICAL))
        assertEquals(GlyphCoord(1, 1), result.coord)
    }

    /** ⑦ 行数不足钳末行并标 clamped：新表只 4 字，序号 8 钳到末行末字。 */
    @Test
    fun `insufficient lines clamp to last and flag`() {
        // 改坏：越界序号不钳制、返末行却不置 clamped → 本用例红。
        val small = OrderMap(listOf(2, 2))
        val result = FlipKeep.flipPosition(
            oldCoord = GlyphCoord(2, 2),
            oldMode = WritingMode.HORIZONTAL,
            newMode = WritingMode.VERTICAL,
            oldMap = map,
            newMap = small,
        )
        assertTrue(result.clamped)
        assertEquals(small.totalChars - 1, small.readingRank(result.coord, WritingMode.VERTICAL))
        assertEquals(GlyphCoord(1, 1), result.coord)
    }

    /** ⑧ 非法模式回落并标 fallback：null / 空串 / 未知名退横排；合法名不标位。 */
    @Test
    fun `illegal mode falls back to horizontal and flags fallback`() {
        // 改坏：非法名抛异常，或回落不置 fallback → 本用例红。
        assertTrue(WritingMode.resolve(null).fallback)
        assertTrue(WritingMode.resolve("").fallback)
        assertTrue(WritingMode.resolve("sideways").fallback)
        assertEquals(WritingMode.HORIZONTAL, WritingMode.resolve("sideways").mode)

        assertFalse(WritingMode.resolve("VERTICAL").fallback)
        assertEquals(WritingMode.VERTICAL, WritingMode.resolve("vertical").mode)
        assertFalse(WritingMode.resolve("竖排").fallback)
    }

    /** ⑨ 页序差计算正确：新页序减旧页序，回调口径由上层注入。 */
    @Test
    fun `page ordinal delta computed as new minus old`() {
        // 改坏：差值取反，或漏算任一侧页序 → 本用例红。
        val result = FlipKeep.flipPosition(
            oldCoord = GlyphCoord(0, 0),
            oldMode = WritingMode.HORIZONTAL,
            newMode = WritingMode.VERTICAL,
            oldMap = map,
            newMap = map,
            pageOf = { _, mode -> if (mode == WritingMode.HORIZONTAL) 1 else 3 },
        )
        assertEquals(2, result.pageOrdinalDelta)
    }

    /** ⑩ 空版心安全返回：零网格 / 空表不抛，坐标落原点、定位返 null。 */
    @Test
    fun `empty box and empty map return safely`() {
        // 改坏：空网格除零崩溃，或空表补出占位坐标 → 本用例红。
        val emptyBox = PageBox(x0 = 0f, y0 = 0f, lineCount = 0, charsPerLine = 0, charWidth = 40f, charHeight = 60f)
        val placed = GlyphCoord(5, 5).toPage(emptyBox, WritingMode.VERTICAL)
        assertEquals(0f, placed.x, 1e-6f)
        assertEquals(0f, placed.y, 1e-6f)

        val back = GlyphCoord.fromPage(emptyBox, 100f, 100f, WritingMode.HORIZONTAL)
        assertEquals(0, back.lineIndex)
        assertEquals(0, back.charIndex)

        val emptyMap = OrderMap(emptyList())
        assertEquals(0, emptyMap.totalChars)
        assertNull(emptyMap.readingRank(GlyphCoord(0, 0), WritingMode.HORIZONTAL))
        assertNull(emptyMap.coordOfRank(0, WritingMode.VERTICAL))
    }

    /** ⑪ 统计与输入一致：映射 / 回落 / 钳制 / 最大页序差四口径逐项对账。 */
    @Test
    fun `stats reconcile with recorded input`() {
        // 改坏：计数器漏加、快照回改内部计数或口径串位 → 本用例红。
        val stats = OrientStats()
        repeat(3) { stats.recordMapping() }
        repeat(2) { stats.recordFallback() }
        repeat(2) { stats.recordClamped() }
        stats.recordPageDelta(-2)
        stats.recordPageDelta(1)

        val snap = stats.snapshot()
        assertEquals(3, snap.mappings)
        assertEquals(2, snap.fallbacks)
        assertEquals(2, snap.clamped)
        assertEquals(2, snap.maxPageOrdinalDelta)
    }

    /** 附：阅读比较器按序号小者在前，同序号再按行列兜底成全序。 */
    @Test
    fun `comparator orders by reading rank`() {
        val cmp = map.comparator(WritingMode.HORIZONTAL)
        assertTrue(cmp.compare(GlyphCoord(0, 0), GlyphCoord(0, 1)) < 0)
        assertTrue(cmp.compare(GlyphCoord(0, 1), GlyphCoord(1, 0)) < 0)
        assertTrue(cmp.compare(GlyphCoord(2, 2), GlyphCoord(1, 0)) > 0)
        assertEquals(0, cmp.compare(GlyphCoord(1, 1), GlyphCoord(1, 1)))
    }

    /** 附：模式互翻两次回到原模式。 */
    @Test
    fun `mode flip toggles and round trips`() {
        assertEquals(WritingMode.VERTICAL, WritingMode.HORIZONTAL.flip())
        assertEquals(WritingMode.HORIZONTAL, WritingMode.VERTICAL.flip())
        assertEquals(WritingMode.HORIZONTAL, WritingMode.HORIZONTAL.flip().flip())
    }

    /** 附：页面坐标正逆映射闭环——横竖各取两点，fromPage 回行列序号一致。 */
    @Test
    fun `page coordinate forward and inverse close loop`() {
        for (line in 0 until 3) {
            for (char in 0 until 3) {
                val h = GlyphCoord(line, char).toPage(box, WritingMode.HORIZONTAL)
                val hBack = GlyphCoord.fromPage(box, h.x, h.y, WritingMode.HORIZONTAL)
                assertEquals(line, hBack.lineIndex)
                assertEquals(char, hBack.charIndex)

                val v = GlyphCoord(line, char).toPage(box, WritingMode.VERTICAL)
                val vBack = GlyphCoord.fromPage(box, v.x, v.y, WritingMode.VERTICAL)
                assertEquals(line, vBack.lineIndex)
                assertEquals(char, vBack.charIndex)
            }
        }
    }
}
