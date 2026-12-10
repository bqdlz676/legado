// CiteNameOrderTest: 覆盖 GB 姓前名后、APA 名首字母、MLA 全名与集体作者不拆名
package io.legado.app.core.citeformat

import io.legado.app.core.citeformat.model.CiteAuthor
import io.legado.app.core.citeformat.style.CiteNameOrder
import io.legado.app.core.citeformat.style.CiteStyle
import org.junit.Assert.assertEquals
import org.junit.Test

class CiteNameOrderTest {

    @Test
    fun `GB 姓前名后直拼`() {
        val a = CiteAuthor("Smith", "John")
        assertEquals("SmithJohn", CiteNameOrder.render(a, CiteStyle.GB))
    }

    @Test
    fun `GB 缺名只留姓`() {
        val a = CiteAuthor("Smith", "")
        assertEquals("Smith", CiteNameOrder.render(a, CiteStyle.GB))
    }

    @Test
    fun `APA 姓逗号名首字母`() {
        val a = CiteAuthor("Smith", "John")
        assertEquals("Smith, J.", CiteNameOrder.render(a, CiteStyle.APA))
    }

    @Test
    fun `APA 缺名不留悬空句点`() {
        val a = CiteAuthor("Smith", "")
        assertEquals("Smith", CiteNameOrder.render(a, CiteStyle.APA))
    }

    @Test
    fun `MLA 姓逗号名全名`() {
        val a = CiteAuthor("Smith", "John")
        assertEquals("Smith, John", CiteNameOrder.render(a, CiteStyle.MLA))
    }

    @Test
    fun `MLA 缺名只留姓`() {
        val a = CiteAuthor("Smith", "")
        assertEquals("Smith", CiteNameOrder.render(a, CiteStyle.MLA))
    }

    @Test
    fun `集体作者 GB 原样输出机构名`() {
        val org = CiteAuthor("中华书局", "", collective = true)
        assertEquals("中华书局", CiteNameOrder.render(org, CiteStyle.GB))
    }

    @Test
    fun `集体作者 APA 原样输出机构名`() {
        val org = CiteAuthor("中华书局", "", collective = true)
        assertEquals("中华书局", CiteNameOrder.render(org, CiteStyle.APA))
    }

    @Test
    fun `集体作者 MLA 原样输出机构名`() {
        val org = CiteAuthor("中华书局", "", collective = true)
        assertEquals("中华书局", CiteNameOrder.render(org, CiteStyle.MLA))
    }

    @Test
    fun `姓名两侧空白被裁剪`() {
        val a = CiteAuthor("  Smith ", " John ")
        assertEquals("SmithJohn", CiteNameOrder.render(a, CiteStyle.GB))
    }

    @Test
    fun `中文姓名 GB 直拼为张三`() {
        val a = CiteAuthor("张", "三")
        assertEquals("张三", CiteNameOrder.render(a, CiteStyle.GB))
    }

    @Test
    fun `APA 复名只取首字母`() {
        val a = CiteAuthor("Smith", "Mary Ann")
        assertEquals("Smith, M.", CiteNameOrder.render(a, CiteStyle.APA))
    }

    @Test
    fun `姓名均空返回空串`() {
        val a = CiteAuthor("", "")
        assertEquals("", CiteNameOrder.render(a, CiteStyle.GB))
    }
}
