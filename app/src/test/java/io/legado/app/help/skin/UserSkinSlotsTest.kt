package io.legado.app.help.skin

import android.graphics.Bitmap
import android.graphics.Typeface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.mock
import java.io.File
import java.nio.file.Files

/**
 * Q-865 视觉槽内核单测。纯 JVM 环境：平台解码经 internal 解码缝替换为 Mockito 替身，
 * 文件解析 / mtime 签名失效 / JSON 解析 / 清单遍历走真实逻辑；不触达网络与 Android 存储。
 *
 * 前提 C 覆盖：目录不存在、文件损坏、解码失败、清单空遍历四条降级路径都必须返回 null 且不抛。
 */
class UserSkinSlotsTest {

    private lateinit var root: File

    @Before
    fun setUp() {
        root = Files.createTempDirectory("user-skin-slots").toFile()
        UserSkinSlots.initForTest(root)
    }

    @Test
    fun `missing directory returns null from every api without throwing`() {
        // 删掉槽根目录：模拟目录不存在/被清理，全部读取必须返回 null 且不抛异常。
        root.deleteRecursively()
        for (id in UserSkinSlots.slotIds) {
            assertNull(UserSkinSlots.file(id))
            assertNull(UserSkinSlots.bitmap(id))
            assertNull(UserSkinSlots.typeface(id))
            assertNull(UserSkinSlots.json(id))
        }
    }

    @Test
    fun `legal bitmap slot hits cache and returns same instance`() {
        val decoded = mutableListOf<Bitmap>()
        UserSkinSlots.bitmapDecoder = { file ->
            mock(Bitmap::class.java).also { decoded += it }
        }
        File(root, "card_bg/bookshelf.png").apply {
            parentFile?.mkdirs()
            writeBytes(ByteArray(8))
        }
        assertNotNull(UserSkinSlots.file("card_bg/bookshelf"))
        val first = UserSkinSlots.bitmap("card_bg/bookshelf")
        val second = UserSkinSlots.bitmap("card_bg/bookshelf")
        assertNotNull(first)
        assertSame(first, second)
        // 命中缓存：第二次读取不再走解码缝。
        assertEquals(1, decoded.size)
    }

    @Test
    fun `corrupted json bytes return null without throwing`() {
        File(root, "node_colors.json").writeText("{ not a json")
        assertNotNull(UserSkinSlots.file("node_colors"))
        assertNull(UserSkinSlots.json("node_colors"))
    }

    @Test
    fun `corrupted bitmap bytes decode to null without throwing`() {
        // 生产解码缝在 JVM 单测里 BitmapFactory 为桩实现，桩异常被 runCatching 吞掉返回 null；
        // 等价覆盖「解码失败不抛、降级返回 null」这条前提 C 路径。
        File(root, "icons/back.png").apply {
            parentFile?.mkdirs()
            writeBytes(ByteArray(16))
        }
        assertNull(UserSkinSlots.bitmap("icons/back"))
    }

    @Test
    fun `replaced file invalidates cache and returns new content`() {
        val decoded = mutableListOf<Bitmap>()
        UserSkinSlots.bitmapDecoder = { file ->
            mock(Bitmap::class.java).also { decoded += it }
        }
        val png = File(root, "icons/back.png").apply {
            parentFile?.mkdirs()
            writeBytes(ByteArray(8))
        }
        val first = UserSkinSlots.bitmap("icons/back")
        assertNotNull(first)
        // 替换为不同长度的字节：签名（mtime + 长度）变化，缓存必须失效重解。
        png.writeBytes(ByteArray(32))
        val second = UserSkinSlots.bitmap("icons/back")
        assertNotNull(second)
        assertNotSame(first, second)
        assertEquals(2, decoded.size)
    }

    @Test
    fun `manifest traversal every slot degrades to null without throwing`() {
        assertTrue(UserSkinSlots.slotIds.isNotEmpty())
        for (id in UserSkinSlots.slotIds) {
            assertNull(UserSkinSlots.file(id))
            assertNull(UserSkinSlots.bitmap(id))
            assertNull(UserSkinSlots.typeface(id))
            assertNull(UserSkinSlots.json(id))
        }
        // 族成员 id 同样走降级：目录为空时解析不到文件。
        assertNull(UserSkinSlots.file("fonts/title"))
        assertNull(UserSkinSlots.typeface("fonts/title"))
    }

    @Test
    fun `observer notified on refresh and unsubscribes after close`() {
        val calls = mutableListOf<Unit>()
        val closeable = UserSkinSlots.observe { calls += Unit }
        UserSkinSlots.refresh()
        assertEquals(1, calls.size)
        closeable.close()
        UserSkinSlots.refresh()
        assertEquals(1, calls.size)
    }

    @Test
    fun `typeface slot resolves font file and decoder seam is called`() {
        val decoded = mutableListOf<Typeface>()
        UserSkinSlots.typefaceDecoder = { file ->
            mock(Typeface::class.java).also { decoded += it }
        }
        File(root, "fonts/title.ttf").apply {
            parentFile?.mkdirs()
            writeBytes(ByteArray(4))
        }
        assertNotNull(UserSkinSlots.file("fonts/title"))
        val typeface = UserSkinSlots.typeface("fonts/title")
        assertNotNull(typeface)
        assertEquals(1, decoded.size)
    }

    @Test
    fun `valid json slot parses to json object`() {
        File(root, "link_styles.json").writeText("{\n  \"width\": 2\n}")
        val json = UserSkinSlots.json("link_styles")
        assertNotNull(json)
        assertEquals(2, json!!.get("width")!!.asInt)
    }
}
