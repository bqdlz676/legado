package io.legado.app.ui.book.read.ink

import io.legado.app.ui.book.read.ink.InkLinkTarget.Anchor
import io.legado.app.ui.book.read.ink.InkLinkTarget.External
import io.legado.app.ui.book.read.ink.InkLinkTarget.FootnoteRef
import io.legado.app.ui.book.read.ink.InkLinkTarget.InternalChapter
import io.legado.app.ui.book.read.ink.InkLinkTarget.Unresolved
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [InkLinkOpenCore] 单测（B1 内部章 / B2 锚点 / B3 外链 / B4 脚注转交 / 不动作）。
 * 纯 JVM：不 new Android 对象、不依赖 Compose 运行时。
 */
class InkLinkOpenCoreTest {

    private fun context(
        currentChapterIndex: Int = 0,
        chapterCount: Int = 5,
        resolvedChapterIndex: Int? = null,
        anchorCharPos: Int? = null,
    ) = LinkOpenContext(
        currentChapterIndex = currentChapterIndex,
        chapterCount = chapterCount,
        resolvedChapterIndex = resolvedChapterIndex,
        anchorCharPos = anchorCharPos,
    )

    @Test
    fun `内部章匹配 跳目标章章首`() {
        val action = InkLinkOpenCore.decide(
            InternalChapter("legado://chapter/2"),
            context(resolvedChapterIndex = 2),
        )
        assertEquals(LinkAction.OpenInternalChapter(2, 0), action)
    }

    @Test
    fun `内部章号越界上界夹取末章`() {
        val action = InkLinkOpenCore.decide(
            InternalChapter("legado://chapter/99"),
            context(chapterCount = 5, resolvedChapterIndex = 99),
        )
        assertEquals(LinkAction.OpenInternalChapter(4, 0), action)
    }

    @Test
    fun `内部章负序号夹取首章`() {
        val action = InkLinkOpenCore.decide(
            InternalChapter("legado://chapter/-3"),
            context(chapterCount = 5, resolvedChapterIndex = -3),
        )
        assertEquals(LinkAction.OpenInternalChapter(0, 0), action)
    }

    @Test
    fun `章内锚点定位到字符位`() {
        val action = InkLinkOpenCore.decide(
            Anchor("ref-1"),
            context(currentChapterIndex = 1, anchorCharPos = 42),
        )
        assertEquals(LinkAction.OpenAnchor(1, 42, "ref-1"), action)
    }

    @Test
    fun `外链交外部通道 带失败兜底 key`() {
        val action = InkLinkOpenCore.decide(
            External("https://example.com/a"),
            context(),
        )
        assertEquals(
            LinkAction.OpenExternal("https://example.com/a", InkLinkOpenCore.MSG_EXTERNAL_FAILED),
            action,
        )
    }

    @Test
    fun `脚注引用转交脚注批次`() {
        val action = InkLinkOpenCore.decide(FootnoteRef("1"), context())
        assertEquals(LinkAction.DeferredToFootnote("1"), action)
    }

    @Test
    fun `未识别目标不动作`() {
        assertEquals(LinkAction.NoAction(), InkLinkOpenCore.decide(Unresolved, context()))
    }

    @Test
    fun `外链空白 url 不动作`() {
        val action = InkLinkOpenCore.decide(External("   "), context())
        assertEquals(LinkAction.NoAction(), action)
    }

    @Test
    fun `内部章未匹配 不动作并挂章未找到 key`() {
        val action = InkLinkOpenCore.decide(
            InternalChapter("legado://chapter/缺失章"),
            context(resolvedChapterIndex = null),
        )
        assertEquals(LinkAction.NoAction(InkLinkOpenCore.MSG_CHAPTER_NOT_FOUND), action)
    }

    @Test
    fun `锚点未定位 不动作并挂锚点未找到 key`() {
        val action = InkLinkOpenCore.decide(Anchor("missing"), context(anchorCharPos = null))
        assertEquals(LinkAction.NoAction(InkLinkOpenCore.MSG_ANCHOR_NOT_FOUND), action)
    }

    @Test
    fun `章数为零 内部章不给跳转`() {
        val action = InkLinkOpenCore.decide(
            InternalChapter("legado://chapter/2"),
            context(chapterCount = 0, resolvedChapterIndex = 2),
        )
        assertEquals(LinkAction.NoAction(InkLinkOpenCore.MSG_CHAPTER_NOT_FOUND), action)
    }

    @Test
    fun `锚点字符位为负 不动作`() {
        val action = InkLinkOpenCore.decide(Anchor("ref-1"), context(anchorCharPos = -1))
        assertEquals(LinkAction.NoAction(InkLinkOpenCore.MSG_ANCHOR_NOT_FOUND), action)
    }

    @Test
    fun `脚注 id 空白 不动作`() {
        val action = InkLinkOpenCore.decide(FootnoteRef("  "), context())
        assertEquals(LinkAction.NoAction(), action)
    }

    @Test
    fun `兜底 key 互不相同`() {
        assertTrue(InkLinkOpenCore.MSG_EXTERNAL_FAILED != InkLinkOpenCore.MSG_CHAPTER_NOT_FOUND)
        assertTrue(InkLinkOpenCore.MSG_CHAPTER_NOT_FOUND != InkLinkOpenCore.MSG_ANCHOR_NOT_FOUND)
        assertNull(LinkAction.NoAction().messageKey)
    }
}
