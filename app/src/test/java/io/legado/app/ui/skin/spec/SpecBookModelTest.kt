package io.legado.app.ui.skin.spec

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 装帧规格展览模型单测（纯 JVM，无 Compose / Android 依赖）。
 *
 * 覆盖：全量条目登记、空查询回全量、条目名 / Host 类名 / 族名搜索命中、
 * 无命中空态文案、规格族分组数量。
 */
class SpecBookModelTest {

    private val model = SpecBookModel(SpecBookBridge(defaultSpecBridges()))

    @Test
    fun `load exposes every registered spec entry`() {
        assertEquals(9, model.allEntries().size)
    }

    @Test
    fun `blank query returns every entry`() {
        val view = model.search("")
        assertEquals(9, view.entries.size)
        assertEquals(null, view.emptyReason)
    }

    @Test
    fun `search matches entry label`() {
        val view = model.search("托架")
        assertEquals(1, view.entries.size)
        assertEquals("bracket-angle", view.entries.first().key)
    }

    @Test
    fun `search matches core host class name`() {
        val view = model.search("KeystoneHost")
        assertEquals(1, view.entries.size)
        assertEquals("ShelfkeystoneHost", view.entries.first().hostName)
    }

    @Test
    fun `search matches family label`() {
        val view = model.search("装订")
        assertEquals(2, view.entries.size)
        assertTrue(view.entries.all { it.familyId == SpecFamily.BIND.id })
    }

    @Test
    fun `no match yields empty reason`() {
        val view = model.search("不存在的规格")
        assertTrue(view.entries.isEmpty())
        assertTrue(view.emptyReason?.startsWith("未找到匹配") == true)
    }

    @Test
    fun `entries group into the five registered families`() {
        val families = model.allEntries().map { it.familyId }.distinct()
        assertEquals(5, families.size)
    }
}
