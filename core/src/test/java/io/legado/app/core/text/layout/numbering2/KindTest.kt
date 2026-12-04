package io.legado.app.core.text.layout.numbering2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 编号种类单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单①未知 kind 判 invalid 归 NOTE 标 assumed；附已知种类解析与前缀映射。
 */
class KindTest {

    @Test
    fun `未知 kind 判 invalid 归 NOTE 标 assumed`() {
        val res = Kind.parse("不存在的写法")

        assertEquals(Kind.NOTE, res.kind)
        assertTrue(res.invalid)
        assertTrue(res.assumed)
    }

    @Test
    fun `空名按未知回落 NOTE`() {
        val res = Kind.parse(null)

        assertEquals(Kind.NOTE, res.kind)
        assertTrue(res.invalid)
        assertTrue(res.assumed)
    }

    @Test
    fun `已知种类解析不留 invalid 与 assumed`() {
        assertEquals(Kind.FIGURE, Kind.parse("figure").kind)
        assertEquals(Kind.TABLE, Kind.parse("表").kind)
        assertEquals(Kind.NOTE, Kind.parse("note").kind)
        assertEquals(Kind.ITEM, Kind.parse("item").kind)

        assertFalse(Kind.parse("图").invalid)
        assertFalse(Kind.parse("图").assumed)
    }

    @Test
    fun `前缀映射 图 表 注 （`() {
        assertEquals("图", Kind.prefixOf(Kind.FIGURE))
        assertEquals("表", Kind.prefixOf(Kind.TABLE))
        assertEquals("注", Kind.prefixOf(Kind.NOTE))
        assertEquals("（", Kind.prefixOf(Kind.ITEM))
    }
}
