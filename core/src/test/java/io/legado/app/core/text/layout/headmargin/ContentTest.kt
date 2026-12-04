package io.legado.app.core.text.layout.headmargin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 题名裁取单测：页眉书名 + 卷名、页脚卷名 + 章名、缺层留痕、全空标 empty、同卷幂等。
 * 纯 JVM 夹具，不读资产、不联网。
 */
class ContentTest {

    // ④ HEAD 缺卷名：只出书名，标 volumeMissing。
    @Test
    fun `head missing volume keeps book title only`() {
        val content = Content.content("红楼梦", "", "第一回", HeadSide.HEAD)
        assertEquals("红楼梦", content.text)
        assertTrue(content.volumeMissing)
        assertFalse(content.chapterMissing)
        assertFalse(content.empty)
    }

    // ⑤ FOOT 缺章名：只出卷名，标 chapterMissing。
    @Test
    fun `foot missing chapter keeps volume title only`() {
        val content = Content.content("红楼梦", "第一卷", "", HeadSide.FOOT)
        assertEquals("第一卷", content.text)
        assertTrue(content.chapterMissing)
        assertFalse(content.volumeMissing)
        assertFalse(content.empty)
    }

    // ⑥ 三者全空：标 empty，文本恒为空串，不许出空串还当已填。
    @Test
    fun `all blank flags empty with empty text`() {
        val head = Content.content("", "", "", HeadSide.HEAD)
        assertTrue(head.empty)
        assertEquals("", head.text)

        val foot = Content.content("   ", "", "  ", HeadSide.FOOT)
        assertTrue(foot.empty)
        assertEquals("", foot.text)
    }

    // ⑦ 同卷内多次调用结果逐字一致；同卷比对 consistent 为 true。
    @Test
    fun `repeated calls within same volume are identical`() {
        val first = Content.content("红楼梦", "第一卷", "第一回", HeadSide.HEAD)
        val second = Content.content("红楼梦", "第一卷", "第一回", HeadSide.HEAD)
        assertEquals(first, second)
        assertEquals(first.text, second.text)
        assertTrue(Content.sameVolume(first, second))
        assertTrue(Content.consistent(first, second))
    }

    // 齐套：页眉书名 + 卷名、页脚卷名 + 章名，全宽空格拼接，不标缺层。
    @Test
    fun `complete titles join both sides`() {
        val head = Content.content("红楼梦", "第一卷", "第一回", HeadSide.HEAD)
        assertEquals("红楼梦　第一卷", head.text)
        assertFalse(head.volumeMissing)

        val foot = Content.content("红楼梦", "第一卷", "第一回", HeadSide.FOOT)
        assertEquals("第一卷　第一回", foot.text)
        assertFalse(foot.chapterMissing)
    }
}
