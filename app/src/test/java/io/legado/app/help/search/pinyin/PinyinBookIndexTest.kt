package io.legado.app.help.search.pinyin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * NAV-PINYIN-01 离线拼音检索单测：honglou → 红楼梦、作者拼音、汉字子串回落、缺音不崩。
 */
class PinyinBookIndexTest {

    private val shelf = listOf(
        PinyinBookIndex.BookEntry("红楼梦", "曹雪芹"),
        PinyinBookIndex.BookEntry("三国演义", "罗贯中"),
        PinyinBookIndex.BookEntry("水浒传", "施耐庵"),
        PinyinBookIndex.BookEntry("西游记", "吴承恩"),
    )

    @Test
    fun `拼音 honglou 命中红楼梦`() {
        val hits = PinyinBookIndex.search(shelf, "honglou")
        assertEquals(1, hits.size)
        assertEquals("红楼梦", hits.first().title)
        assertEquals(0, PinyinBookIndex.score(shelf[0], "honglou"))
    }

    @Test
    fun `作者拼音命中`() {
        assertEquals(1, PinyinBookIndex.score(shelf[0], "caoxueqin"))
        val hits = PinyinBookIndex.search(shelf, "caoxueqin")
        assertEquals("红楼梦", hits.first().title)
    }

    @Test
    fun `汉字查询回落书名子串`() {
        val hits = PinyinBookIndex.search(shelf, "水浒")
        assertEquals(1, hits.size)
        assertEquals("水浒传", hits.first().title)
        assertEquals(2, PinyinBookIndex.score(shelf[2], "水浒"))
    }

    @Test
    fun `空查询返空列表`() {
        assertTrue(PinyinBookIndex.search(shelf, "").isEmpty())
        assertTrue(PinyinBookIndex.search(emptyList(), "honglou").isEmpty())
    }

    @Test
    fun `缺字读音保留原字不猜音`() {
        val roman = PinyinBookIndex.romanize("红楼梦")
        assertTrue(roman.startsWith("honglou"))
        // 未收录字保留原字，不抛异常
        val unknown = PinyinBookIndex.romanize("龘龘")
        assertTrue(unknown.contains("龘"))
    }

    @Test
    fun `注入读音表优先于内置兜底`() {
        val override = mapOf('红' to "hong2")
        assertEquals("hong2", PinyinBookIndex.pinyinOf('红', override))
        assertEquals("hong2lou", PinyinBookIndex.romanize("红楼", override))
    }
}
