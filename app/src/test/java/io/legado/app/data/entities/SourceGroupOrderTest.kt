package io.legado.app.data.entities

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 源分组增删的保序契约守卫。
 *
 * 守的边界：加组追加到末尾、去组保留其余相对顺序，分号 / 中文逗号 / 中文分号归一为英文逗号；
 * 书源、分片、RSS 源、替换规则四类实体的分组行为一致。
 */
class SourceGroupOrderTest {

    @Test
    fun `group updates preserve existing order`() {
        val bookSource = BookSource(bookSourceGroup = "B,A")
        bookSource.addGroup("A;C")
        assertEquals("B,A,C", bookSource.bookSourceGroup)
        bookSource.bookSourceGroup = "C,B,A"
        bookSource.removeGroup("B")
        assertEquals("C,A", bookSource.bookSourceGroup)

        val bookSourcePart = BookSourcePart(bookSourceGroup = "B,A")
        bookSourcePart.addGroup("A；C")
        assertEquals("B,A,C", bookSourcePart.bookSourceGroup)
        bookSourcePart.bookSourceGroup = "C,B,A"
        bookSourcePart.removeGroup("B")
        assertEquals("C,A", bookSourcePart.bookSourceGroup)

        val rssSource = RssSource(sourceGroup = "B,A")
        rssSource.addGroup("A，C")
        assertEquals("B,A,C", rssSource.sourceGroup)
        rssSource.sourceGroup = "C,B,A"
        rssSource.removeGroup("B")
        assertEquals("C,A", rssSource.sourceGroup)

        val replaceRule = ReplaceRule(group = "B,A")
        replaceRule.addGroup("A；C")
        assertEquals("B,A,C", replaceRule.group)
        replaceRule.group = "C,B,A"
        replaceRule.removeGroup("B")
        assertEquals("C,A", replaceRule.group)
    }
}
