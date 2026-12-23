package io.legado.app.model.contentgate

import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 白名单纯集合运算单测（R56）。
 *
 * 不触碰 CacheManager / appDb；覆盖追加去重、单条移除、类别清空、顺序保持与
 * 既有 JSON 存储形状的往返一致性。
 */
class WhitelistOpsTest {

    @Test
    fun `append keeps order and dedupes same key`() {
        val map = linkedMapOf("IMAGE_URL" to listOf("https://a.com/1.jpg"))
        val once = WhitelistOps.add(map, "IMAGE_URL", "https://a.com/2.jpg")
        assertEquals(listOf("https://a.com/1.jpg", "https://a.com/2.jpg"), once["IMAGE_URL"])
        val again = WhitelistOps.add(once, "IMAGE_URL", "https://a.com/2.jpg")
        assertTrue(again === once)
        assertEquals(once, again)
    }

    @Test
    fun `add to absent kind creates a single-entry list`() {
        val map = linkedMapOf("IMAGE_URL" to listOf("https://a.com/1.jpg"))
        val out = WhitelistOps.add(map, "MEDIA_URL", "https://a.com/m3u8")
        assertEquals(listOf("https://a.com/m3u8"), out["MEDIA_URL"])
        assertEquals(listOf("https://a.com/1.jpg"), out["IMAGE_URL"])
    }

    @Test
    fun `remove drops entry but keeps sibling entries`() {
        val map = linkedMapOf(
            "IMAGE_URL" to listOf("https://a.com/1.jpg", "https://a.com/2.jpg"),
            "MEDIA_URL" to listOf("https://a.com/m3u8"),
        )
        val out = WhitelistOps.remove(map, "IMAGE_URL", "https://a.com/1.jpg")
        assertEquals(listOf("https://a.com/2.jpg"), out["IMAGE_URL"])
        assertEquals(listOf("https://a.com/m3u8"), out["MEDIA_URL"])
    }

    @Test
    fun `remove last entry drops the kind key leaving empty map`() {
        val map = linkedMapOf("IMAGE_URL" to listOf("https://a.com/1.jpg"))
        val out = WhitelistOps.remove(map, "IMAGE_URL", "https://a.com/1.jpg")
        assertTrue(out.isEmpty())
    }

    @Test
    fun `entries expands pairs and skips blank keys`() {
        val map = linkedMapOf(
            "CHAPTER_TEXT" to listOf("https://a.com/ch1", "   "),
            "IMAGE_URL" to listOf("https://a.com/1.jpg"),
        )
        val entries = WhitelistOps.entries(map)
        assertEquals(
            listOf(
                "CHAPTER_TEXT" to "https://a.com/ch1",
                "IMAGE_URL" to "https://a.com/1.jpg",
            ),
            entries,
        )
    }

    @Test
    fun `json storage shape round-trips through ops`() {
        val map = linkedMapOf(
            "CHAPTER_TEXT" to listOf("https://a.com/ch1"),
            "IMAGE_URL" to listOf("https://a.com/1.jpg", "https://a.com/2.jpg"),
        )
        val raw = GSON.toJson(map)
        val restored = GSON.fromJsonObject<Map<String, List<String>>>(raw).getOrNull()
            ?: error("白名单 JSON 解析失败")
        val afterRemove = WhitelistOps.remove(restored, "IMAGE_URL", "https://a.com/1.jpg")
        assertEquals(listOf("https://a.com/2.jpg"), afterRemove["IMAGE_URL"])
        assertEquals(listOf("https://a.com/ch1"), afterRemove["CHAPTER_TEXT"])
    }
}
