package io.legado.app.core.a11yspeak.announce

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 朗读文案拼装单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：空白跳过、前缀标签、数字数量读法与十位例外、标点口头化计数、
 * 上限截断、纯函数可重放；每条用例标注「改坏哪条规则会让它红」。
 */
class AnnounceAssemblerTest {

    /** 取就绪分支；非 Ready 直接失败，避免后续断言空指针。 */
    private fun ready(outcome: AnnounceAssembler.AnnounceResult): AnnounceAssembler.AnnounceResult.Ready =
        when (outcome) {
            is AnnounceAssembler.AnnounceResult.Ready -> outcome
            is AnnounceAssembler.AnnounceResult.EmptyInput -> error("期望 Ready，实际 EmptyInput")
        }

    @Test
    fun `全空片段返回空输入态`() {
        // 红点：全空落 Ready 或抛异常，本用例红。
        val outcome = AnnounceAssembler.assemble(
            listOf(SpeakFragment(SpeakRole.BODY, "  "), SpeakFragment(SpeakRole.NOTE, "")),
            nowMs = 1L,
        )
        assertTrue(outcome is AnnounceAssembler.AnnounceResult.EmptyInput)
    }

    @Test
    fun `非空片段成文保留原文`() {
        // 红点：成文漏掉原文切片，本用例红。
        val result = ready(
            AnnounceAssembler.assemble(
                listOf(SpeakFragment(SpeakRole.BODY, "风过林梢")),
                nowMs = 2L,
            ),
        )
        assertTrue(result.assembledText.contains("风过林梢"))
    }

    @Test
    fun `标题片段挂标题前缀`() {
        // 红点：标题不先报身份，本用例红。
        val result = ready(
            AnnounceAssembler.assemble(
                listOf(SpeakFragment(SpeakRole.TITLE, "山河记")),
                nowMs = 3L,
            ),
        )
        assertEquals("标题：", result.fragments.single().label)
    }

    @Test
    fun `正文片段不挂前缀`() {
        // 红点：正文也被强加身份前缀，本用例红。
        val result = ready(
            AnnounceAssembler.assemble(
                listOf(SpeakFragment(SpeakRole.BODY, "正文一段")),
                nowMs = 4L,
            ),
        )
        assertEquals("", result.fragments.single().label)
    }

    @Test
    fun `数字串按数量读法转写`() {
        // 红点：数字原样保留或逐位误读，本用例红。
        val result = ready(
            AnnounceAssembler.assemble(
                listOf(SpeakFragment(SpeakRole.BODY, "共24页")),
                nowMs = 5L,
            ),
        )
        assertTrue(result.assembledText.contains("二十四"))
    }

    @Test
    fun `十二走十位例外口语读法`() {
        // 红点：12 读成「一十二」，本用例红。
        assertEquals("十二", DigitReader.readCount(12))
    }

    @Test
    fun `百位起的一十不省一`() {
        // 红点：110 误读成「一百十」或「十十」，本用例红。
        assertEquals("一百一十", DigitReader.readCount(110))
    }

    @Test
    fun `成对引号口头化并计数两处`() {
        // 红点：引号沉默跳过，或口头化计数虚报，本用例红。
        val result = ready(
            AnnounceAssembler.assemble(
                listOf(SpeakFragment(SpeakRole.QUOTE, "「山」") ),
                nowMs = 6L,
            ),
        )
        assertEquals(2, result.trace.marksVerbalized)
        assertTrue(result.assembledText.contains("开引号"))
        assertTrue(result.assembledText.contains("闭引号"))
    }

    @Test
    fun `空白片段跳过并进跳过留痕`() {
        // 红点：空白段占位成文，或跳过角色不留痕，本用例红。
        val result = ready(
            AnnounceAssembler.assemble(
                listOf(
                    SpeakFragment(SpeakRole.BODY, "正文"),
                    SpeakFragment(SpeakRole.NOTE, "  "),
                ),
                nowMs = 7L,
            ),
        )
        assertEquals(1, result.fragments.size)
        assertEquals(listOf(SpeakRole.NOTE), result.trace.skippedRoles)
    }

    @Test
    fun `超上限硬截断并挂省略号`() {
        // 红点：超上限未截断，或收尾无省略号，本用例红。
        val result = ready(
            AnnounceAssembler.assemble(
                listOf(SpeakFragment(SpeakRole.BODY, "一二三四五六七八九十")),
                nowMs = 8L,
                maxChars = 4,
            ),
        )
        assertTrue(result.truncated)
        assertTrue(result.assembledText.endsWith("…"))
    }

    @Test
    fun `字数上限非法返回空输入态`() {
        // 红点：上限 ≤ 0 时静默放宽，本用例红。
        val outcome = AnnounceAssembler.assemble(
            listOf(SpeakFragment(SpeakRole.BODY, "正文")),
            nowMs = 9L,
            maxChars = 0,
        )
        assertTrue(outcome is AnnounceAssembler.AnnounceResult.EmptyInput)
    }

    @Test
    fun `两处数字串分别计数`() {
        // 红点：数字处数合并计一或漏计，本用例红。
        val result = ready(
            AnnounceAssembler.assemble(
                listOf(SpeakFragment(SpeakRole.BODY, "3只5笔")),
                nowMs = 10L,
            ),
        )
        assertEquals(2, result.trace.digitsRead)
    }

    @Test
    fun `同输入两次成文逐字一致`() {
        // 红点：同输入两次成文不一致（非纯函数），本用例红。
        val first = ready(
            AnnounceAssembler.assemble(
                listOf(SpeakFragment(SpeakRole.TITLE, "题"), SpeakFragment(SpeakRole.BODY, "风过，林梢。")),
                nowMs = 11L,
            ),
        )
        val second = ready(
            AnnounceAssembler.assemble(
                listOf(SpeakFragment(SpeakRole.TITLE, "题"), SpeakFragment(SpeakRole.BODY, "风过，林梢。")),
                nowMs = 11L,
            ),
        )
        assertEquals(first.assembledText, second.assembledText)
        assertEquals(first.trace.digitsRead, second.trace.digitsRead)
    }

    @Test
    fun `句末标点原样保留不口头化`() {
        // 红点：句号被误换成口播短语，本用例红。
        val result = ready(
            AnnounceAssembler.assemble(
                listOf(SpeakFragment(SpeakRole.BODY, "安好。")),
                nowMs = 12L,
            ),
        )
        assertTrue(result.assembledText.contains("安好。"))
        assertFalse(result.assembledText.contains("句末"))
    }

    @Test
    fun `年份编号走逐位读法`() {
        // 红点：2024 被按数量词读成二千零二十四，本用例红。
        val read = DigitReader.readDigits("2024")
        assertEquals("二〇二四", read.spoken)
        assertEquals(4, read.converted)
    }

    @Test
    fun `引用片段挂引用前缀`() {
        // 红点：引用段无前缀标签，本用例红。
        val result = ready(
            AnnounceAssembler.assemble(
                listOf(SpeakFragment(SpeakRole.QUOTE, "如是我闻")),
                nowMs = 13L,
            ),
        )
        assertEquals("引用：", result.fragments.single().label)
    }
}
