package io.legado.app.core.port

import io.legado.app.core.bubble.Appearance2
import io.legado.app.core.bubble.BubbleExtras2
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [BubbleDetailPort] 契约语义单测（FU-267，纯 JVM，零 Android / ui 依赖）。
 *
 * 本端口只有方法签名、无默认实现：下面的 [FakeDetailPort] 仅是接契约的测试缝假实现，
 * 不是生产件。每条断言都必须能失败：不断言恒真、不只断非空。
 *
 * 覆盖口径：① 正常路径（三栏文案拼接、首末不同 / 同处）；② 边界缺失
 * （同场缺、前缀缺、出场缺、空白条目剔除、单侧定位）；③ 单位与参数顺序
 * （构造位序、兜底常量、接口可换、清单顺序、首末同处不重复）。
 */
class BubbleDetailPortTest {

    /** 测试缝假件：直接复用 [BubbleDetailFormat] 纯规则推演。 */
    private class FakeDetailPort : BubbleDetailPort {
        override fun present(extras: BubbleExtras2): BubbleDetailView =
            BubbleDetailFormat.format(extras)
    }

    private fun extras(
        partners: List<String> = emptyList(),
        prefixes: List<String> = emptyList(),
        first: Appearance2? = null,
        last: Appearance2? = null,
    ) = BubbleExtras2(
        sameScenePartners = partners,
        commonPrefixes = prefixes,
        first = first,
        last = last,
    )

    private fun locate(chapter: Int, line: Int) = Appearance2(chapterIndex = chapter, lineIndex = line)

    // ============================== ① 正常路径 ==============================

    @Test
    fun `partners are joined with enumeration comma`() {
        val subject: BubbleDetailPort = FakeDetailPort()
        val view = subject.present(extras(partners = listOf("司马迁", "张衡")))
        assertEquals("司马迁、张衡", view.partnersText)
    }

    @Test
    fun `prefixes are joined with enumeration comma`() {
        val subject = FakeDetailPort()
        val view = subject.present(extras(prefixes = listOf("太史", "太史公")))
        assertEquals("太史、太史公", view.prefixesText)
    }

    @Test
    fun `distinct first and last render both sides`() {
        val subject = FakeDetailPort()
        val view = subject.present(
            extras(
                first = locate(0, 12),
                last = locate(3, 87),
            ),
        )
        assertEquals("首出 第0章第12行 · 末出 第3章第87行", view.appearanceText)
    }

    @Test
    fun `single appearance renders one locate line`() {
        val subject = FakeDetailPort()
        val once = locate(2, 40)
        val view = subject.present(extras(first = once, last = once))
        assertEquals("第2章第40行", view.appearanceText)
    }

    @Test
    fun `fully populated extras fill all three slots`() {
        val subject = FakeDetailPort()
        val view = subject.present(
            extras(
                partners = listOf("庄周"),
                prefixes = listOf("南华"),
                first = locate(1, 5),
                last = locate(9, 3),
            ),
        )
        assertEquals("庄周", view.partnersText)
        assertEquals("南华", view.prefixesText)
        assertEquals("首出 第1章第5行 · 末出 第9章第3行", view.appearanceText)
    }

    // ============================== ② 边界缺失 ==============================

    @Test
    fun `missing partners fall back to none instead of blank`() {
        val subject = FakeDetailPort()
        val view = subject.present(extras(partners = emptyList()))
        assertEquals(BUBBLE_DETAIL_NONE, view.partnersText)
    }

    @Test
    fun `missing prefixes fall back to none instead of blank`() {
        val subject = FakeDetailPort()
        val view = subject.present(extras(prefixes = emptyList()))
        assertEquals(BUBBLE_DETAIL_NONE, view.prefixesText)
    }

    @Test
    fun `missing appearance on both ends falls back to none`() {
        val subject = FakeDetailPort()
        val view = subject.present(extras(first = null, last = null))
        assertEquals(BUBBLE_DETAIL_NONE, view.appearanceText)
    }

    @Test
    fun `blank partner entries are stripped before fallback`() {
        val subject = FakeDetailPort()
        val view = subject.present(extras(partners = listOf("  ", "", "　")))
        assertEquals(BUBBLE_DETAIL_NONE, view.partnersText)
    }

    @Test
    fun `only first appearance still renders its locate line`() {
        val subject = FakeDetailPort()
        val view = subject.present(extras(first = locate(4, 16), last = null))
        assertEquals("第4章第16行", view.appearanceText)
    }

    // ============================== ③ 单位 / 参数顺序 ==============================

    @Test
    fun `view constructor order is partners prefixes appearance`() {
        val view = BubbleDetailView(
            partnersText = "同场",
            prefixesText = "前缀",
            appearanceText = "出场",
        )
        assertEquals("同场", view.partnersText)
        assertEquals("前缀", view.prefixesText)
        assertEquals("出场", view.appearanceText)
    }

    @Test
    fun `none constant is the explicit placeholder`() {
        assertEquals("暂无", BUBBLE_DETAIL_NONE)
    }

    @Test
    fun `port is swappable through the interface`() {
        val subject: BubbleDetailPort = FakeDetailPort()
        val view = subject.present(extras(partners = listOf("孔丘")))
        assertEquals("孔丘", view.partnersText)
    }

    @Test
    fun `joined list keeps its input order`() {
        assertEquals("甲、乙、丙", BubbleDetailFormat.joinOrNone(listOf("甲", "乙", "丙")))
    }

    @Test
    fun `same first and last are not duplicated`() {
        val once = locate(7, 21)
        val text = BubbleDetailFormat.appearanceText(once, once)
        assertEquals("第7章第21行", text)
    }
}
