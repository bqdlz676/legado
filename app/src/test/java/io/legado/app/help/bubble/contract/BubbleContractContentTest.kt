package io.legado.app.help.bubble.contract

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * S-02 冻结内容模型 · 字段契约验收（纯 JVM，不依赖 Android / Compose / 资源）。
 *
 * 锁定三条不变量：
 *  ① §1 九字段主体构造后原样读回；
 *  ② §2 Missing 兜底两个入口开关 [BubbleContent.allowWebSearch] /
 *     [BubbleContent.allowNotebook] 缺省 false、显式 true 原样保留——防 KDoc 引用的
 *     标志位再次出现「声明缺失」错位；
 *  ③ candidates 为裸串列表，无候选为空列表。
 */
class BubbleContractContentTest {

    private fun content(
        allowWebSearch: Boolean = false,
        allowNotebook: Boolean = false,
        candidates: List<String> = listOf("晋（诸侯国）"),
    ) = BubbleContent(
        kind = Kind.PLACE,
        token = "晋",
        phonetic = null,
        headline = "晋 · 春秋诸侯国",
        body = "body",
        detail = "detail",
        actions = emptyList(),
        candidates = candidates,
        source = "公版《史记》",
        allowWebSearch = allowWebSearch,
        allowNotebook = allowNotebook,
    )

    @Test
    fun `主体九字段构造后原样读回`() {
        val bubble = content()
        assertEquals(Kind.PLACE, bubble.kind)
        assertEquals("晋", bubble.token)
        assertNull(bubble.phonetic)
        assertEquals("晋 · 春秋诸侯国", bubble.headline)
        assertEquals("body", bubble.body)
        assertEquals("detail", bubble.detail)
        assertTrue(bubble.actions.isEmpty())
        assertEquals(listOf("晋（诸侯国）"), bubble.candidates)
        assertEquals("公版《史记》", bubble.source)
    }

    @Test
    fun `兜底入口标志位缺省为 false`() {
        val bubble = content()
        assertFalse(bubble.allowWebSearch)
        assertFalse(bubble.allowNotebook)
    }

    @Test
    fun `Missing 兜底气泡两个标志位置 true 后原样保留`() {
        val bubble = content(allowWebSearch = true, allowNotebook = true)
        assertTrue(bubble.allowWebSearch)
        assertTrue(bubble.allowNotebook)
    }

    @Test
    fun `无候选时 candidates 为空列表`() {
        val bubble = content(candidates = emptyList())
        assertTrue(bubble.candidates.isEmpty())
    }
}
