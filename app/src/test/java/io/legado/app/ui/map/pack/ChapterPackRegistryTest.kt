package io.legado.app.ui.map.pack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * MAP-CHAPTER-01 注册表单测：JSON 解析、章节点位过滤、卸载不抛、损坏回滚内置。纯 JVM。
 */
class ChapterPackRegistryTest {

    private val sample = """
        {
          "schemaVersion": 1,
          "bookKey": "honglou",
          "bookTitle": "红楼梦",
          "identity": { "synthetic": true, "note": "虚构场景" },
          "places": [
            { "id": "hl_dgy", "name": "大观园", "type": "garden", "x": 50.0, "y": 50.0, "elevation": 0.0, "parentId": null, "patchRef": "honglou_dgy.png", "sourceChapter": 16, "sourceQuote": null, "tags": ["总览"] },
            { "id": "hl_yhy", "name": "怡红院", "type": "garden", "x": 62.0, "y": 44.0, "elevation": 6.0, "parentId": "hl_dgy", "patchRef": null, "sourceChapter": 17, "sourceQuote": null, "tags": ["居所"] }
          ],
          "persons": [
            { "id": "hl_by", "name": "贾宝玉", "aliases": ["宝玉"], "role": "protagonist", "homePlaceId": "hl_yhy", "sourceChapter": 3 }
          ]
        }
    """.trimIndent()

    @Test
    fun `解析场景包点位人物与合成标记`() {
        val registry = ChapterPackRegistry()
        val pack = registry.parse(sample)
        assertTrue(pack != null)
        assertEquals("honglou", pack!!.bookKey)
        assertTrue(pack.synthetic)
        assertEquals(2, pack.places.size)
        assertEquals(1, pack.persons.size)
        assertEquals("honglou_dgy.png", pack.places[0].patchRef)
    }

    @Test
    fun `按章节过滤点位`() {
        val registry = ChapterPackRegistry()
        registry.mount(registry.parse(sample)!!)
        assertEquals(1, registry.placesForChapter("honglou", 17).size)
        assertTrue(registry.placesForChapter("honglou", 99).isEmpty())
    }

    @Test
    fun `卸载幂等不抛且不影响注册表外数据`() {
        val registry = ChapterPackRegistry()
        registry.mount(registry.parse(sample)!!)
        registry.unmount("honglou")
        assertNull(registry.packFor("honglou"))
        registry.unmount("not-exist")
    }

    @Test
    fun `损坏包回滚内置版本`() {
        val registry = ChapterPackRegistry()
        val builtin = ChapterScenePack("honglou", "红楼梦", true, emptyList(), emptyList())
        val rolled = registry.rollbackToBuiltin("honglou", builtin)
        assertEquals(builtin, rolled)
        assertEquals(builtin, registry.packFor("honglou"))
    }

    @Test
    fun `无内置版本回滚时摘除坏包`() {
        val registry = ChapterPackRegistry()
        registry.mount(ChapterScenePack("x", "X", false, emptyList(), emptyList()))
        assertNull(registry.rollbackToBuiltin("x", null))
    }

    @Test
    fun `非法 JSON 解析返回 null`() {
        val registry = ChapterPackRegistry()
        assertNull(registry.parse("{ not json"))
    }
}
