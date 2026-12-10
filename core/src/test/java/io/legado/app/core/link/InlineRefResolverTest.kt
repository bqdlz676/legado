package io.legado.app.core.link

import io.legado.app.core.link.InlineRefResolver.JumpIntent.CrossChapter
import io.legado.app.core.link.InlineRefResolver.RefVerdict.EmptyBody
import io.legado.app.core.link.InlineRefResolver.InlineReference
import io.legado.app.core.link.InlineRefResolver.KnownChapter
import io.legado.app.core.link.InlineRefResolver.RefVerdict.Ok
import io.legado.app.core.link.InlineRefResolver.RefVerdict.Overloaded
import io.legado.app.core.link.InlineRefResolver.RefForm.PARENTHESIS_POINTER
import io.legado.app.core.link.InlineRefResolver.RefVerdict
import io.legado.app.core.link.InlineRefResolver.RefForm.NOTE_MARK
import io.legado.app.core.link.InlineRefResolver.RefForm.VOLUME_POINTER
import io.legado.app.core.link.InlineRefResolver.RefVerdict.UnclosedBracket
import io.legado.app.core.link.InlineRefResolver.UnresolvedReason
import io.legado.app.core.link.InlineRefResolver.UnrecognizedSpan
import io.legado.app.core.link.InlineRefResolver.JumpIntent.Unresolved
import io.legado.app.core.link.InlineRefResolver.UnresolvedReason.CHAPTER_NOT_IN_LIST
import io.legado.app.core.link.InlineRefResolver.UnresolvedReason.NOTE_NUMBER_UNPARSEABLE
import io.legado.app.core.link.InlineRefResolver.UnresolvedReason.RARE_NUMERAL_UNPARSEABLE
import io.legado.app.core.link.InlineRefResolver.JumpIntent.WithinChapter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [InlineRefResolver] 书内引用跳转解析单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：三形态抽取、中文 / 阿拉伯数字归一、章内跳 / 跨章跳 /
 * 无法定位三意图、注号重复计数、未识别内容保留位置、空正文 / 未闭合 / 超量三边界、
 * 同输入确定性。每条用例标注「改坏哪条生产规则会让它红」。
 */
class InlineRefResolverTest {

    /** 夹具目录：回号 1 / 2 / 3 / 7 / 12 / 103，目录序与回号同口径。 */
    private fun catalog(): List<KnownChapter> = listOf(
        KnownChapter(index = 0, number = 1, title = "第一回"),
        KnownChapter(index = 1, number = 2, title = "第二回"),
        KnownChapter(index = 2, number = 3, title = "第三回"),
        KnownChapter(index = 6, number = 7, title = "第七回"),
        KnownChapter(index = 11, number = 12, title = "第十二回"),
        KnownChapter(index = 102, number = 103, title = "第一百三回"),
    )

    /** 夹具快捷发起解析；当前章号 / 目录表可覆写。 */
    private fun resolve(body: String, current: Int = 1, catalog: List<KnownChapter> = catalog()): RefVerdict =
        InlineRefResolver.resolve(body, currentChapterNumber = current, knownChapters = catalog)

    /** 从正常解析态取首条引用；非 Ok 态直接断言失败。 */
    private fun firstReference(verdict: RefVerdict): InlineReference {
        val ok = verdict as Ok
        assertTrue(ok.references.isNotEmpty())
        return ok.references.first()
    }

    @Test
    fun `全角方括号注号形态解析出注号与锚文本`() {
        // 红点：注号形态被错归卷章 / 圆括号，或注号 / 锚文本取错，类型与字段断言会红。
        val outcome = resolve("诗云【注1】罢了。")
        val ref = firstReference(outcome)
        assertEquals(NOTE_MARK, ref.form)
        assertEquals(1, ref.noteNumber)
        assertEquals("注1", ref.anchorText)
        assertEquals("【注1】", ref.rawText)
        assertEquals(WithinChapter, ref.intent)
    }

    @Test
    fun `六角括号卷章指涉解析出卷号与章号`() {
        // 红点：卷号 / 章号抽取错位，或卷号被当成跳转目标，字段断言会红。
        val outcome = resolve("〔见卷三·第七章〕", current = 1)
        val ref = firstReference(outcome)
        assertEquals(VOLUME_POINTER, ref.form)
        assertEquals(3, ref.volumeNumber)
        assertEquals(7, ref.targetChapterNumber)
        assertEquals("见卷三·第七章", ref.anchorText)
    }

    @Test
    fun `全角圆括号详见形态解析出阿拉伯章回号`() {
        // 红点：引导词未识别成指涉，或阿拉伯数字归一失败，形态 / 章号断言会红。
        val outcome = resolve("（详见第12回）", current = 1)
        val ref = firstReference(outcome)
        assertEquals(PARENTHESIS_POINTER, ref.form)
        assertEquals(12, ref.targetChapterNumber)
        assertEquals("详见第12回", ref.anchorText)
    }

    @Test
    fun `中文数字一百零三归一为整数一百零三`() {
        // 红点：百位 / 零位权累加错，103 被算成 13 / 1003 / 130，章号断言会红。
        val outcome = resolve("（详见第一百零三回）", current = 1)
        val ref = firstReference(outcome)
        assertEquals(103, ref.targetChapterNumber)
        val cross = ref.intent as CrossChapter
        assertEquals(102, cross.targetChapterIndex)
        assertEquals(103, cross.targetChapterNumber)
    }

    @Test
    fun `中文数字十二归一为整数十二`() {
        // 红点：十位「十」缺省 1 的口径错，十二被算成 2 / 20，注号断言会红。
        val outcome = resolve("【注十二】")
        val ref = firstReference(outcome)
        assertEquals(12, ref.noteNumber)
    }

    @Test
    fun `阿拉伯数字注号归一为整数`() {
        // 红点：纯数字短路被当成中文数字走位权，12 解析失败或取错，注号断言会红。
        val outcome = resolve("【注12】")
        val ref = firstReference(outcome)
        assertEquals(12, ref.noteNumber)
    }

    @Test
    fun `目标章与当前章同号判章内跳`() {
        // 红点：同号被判跨章跳，或章内意图丢条目，意图类型断言会红。
        val outcome = resolve("（参见第一章）", current = 1)
        val ref = firstReference(outcome)
        assertEquals(1, ref.targetChapterNumber)
        assertEquals(WithinChapter, ref.intent)
    }

    @Test
    fun `目标章在目录中存在且异号判跨章跳并带回目录序`() {
        // 红点：异号被判章内跳，或目录序 / 回号取错，意图字段断言会红。
        val outcome = resolve("（详见第12回）", current = 1)
        val ref = firstReference(outcome)
        val cross = ref.intent as CrossChapter
        assertEquals(11, cross.targetChapterIndex)
        assertEquals(12, cross.targetChapterNumber)
    }

    @Test
    fun `目标章号已解析但目录中不存在判无法定位`() {
        // 红点：查无此章被静默兜底成跨章跳，或原因码取错，意图类型 / 原因码断言会红。
        val outcome = resolve("（详见第99回）", current = 1)
        val ref = firstReference(outcome)
        assertEquals(99, ref.targetChapterNumber)
        val unresolved = ref.intent as Unresolved
        assertEquals(CHAPTER_NOT_IN_LIST, unresolved.reason)
        assertTrue(unresolved.detail.contains("99"))
    }

    @Test
    fun `罕见数字写法卅不崩溃并落罕见写法原因码`() {
        // 红点：罕见字被强行猜值成 30，或抛异常，原因码 / 空章号断言会红。
        val outcome = resolve("（详见第卅回）", current = 1)
        val ref = firstReference(outcome)
        assertEquals(null, ref.targetChapterNumber)
        val unresolved = ref.intent as Unresolved
        assertEquals(RARE_NUMERAL_UNPARSEABLE, unresolved.reason)
    }

    @Test
    fun `括号未闭合落未闭合态并保留残文`() {
        // 红点：未闭合被静默当成已闭合解析，或残文被丢，类型 / 残文断言会红。
        val outcome = resolve("【注1 后面没有闭括号")
        val unclosed = outcome as UnclosedBracket
        assertEquals(0, unclosed.start)
        assertTrue(unclosed.partial.contains("注1"))
        assertTrue(unclosed.reason.contains("未闭合"))
    }

    @Test
    fun `同一注号被引用多次仍逐条解析并带出重复计数`() {
        // 红点：重复注号被去重丢条目，或重复计数记成 1，条目数 / 计数断言会红。
        val outcome = resolve("【注2】前文【注2】后文")
        val ok = outcome as Ok
        assertEquals(2, ok.references.size)
        assertEquals(2, ok.references[0].repeatCount)
        assertEquals(2, ok.references[1].repeatCount)
        assertEquals(2, ok.references[0].noteNumber)
        assertEquals(2, ok.references[1].noteNumber)
    }

    @Test
    fun `引用条数超上限落超量拒绝态并带实测条数`() {
        // 红点：超上限仍全量解析，或条数记成上限值，类型 / 条数断言会红。
        val body = "【注1】".repeat(InlineRefResolver.MAX_REFERENCES + 1)
        val outcome = resolve(body)
        val overloaded = outcome as Overloaded
        assertEquals(InlineRefResolver.MAX_REFERENCES + 1, overloaded.referenceCount)
        assertTrue(overloaded.reason.contains("超上限"))
    }

    @Test
    fun `形态不匹配的括号内容不吞并保留原文位置`() {
        // 红点：未识别方括号 / 圆括号被吞进引用或丢弃，leftovers 条数 / 原文 / 位置断言会红。
        val outcome = resolve("【此书】闲笔（旁注一句）")
        val ok = outcome as Ok
        assertEquals(0, ok.references.size)
        assertEquals(2, ok.leftovers.size)
        assertEquals(UnrecognizedSpan(start = 0, end = 4, rawText = "【此书】"), ok.leftovers[0])
        assertEquals(UnrecognizedSpan(start = 6, end = 12, rawText = "（旁注一句）"), ok.leftovers[1])
    }

    @Test
    fun `同输入两次解析结果确定性一致`() {
        // 红点：分类 / 排序依赖遍历顺序而抖动，两次结果相等性断言会红。
        val body = "【注2】前文〔见卷三·第七章〕后文（详见第12回）"
        val first = resolve(body)
        val second = resolve(body)
        assertEquals(first, second)
    }

    @Test
    fun `正文为空落无正文态`() {
        // 红点：空正文被静默兜底成空 Ok，类型断言会红。
        val outcome = resolve("")
        val empty = outcome as EmptyBody
        assertTrue(empty.reason.contains("正文为空"))
    }

    @Test
    fun `纯空白正文落无正文态`() {
        // 红点：纯空白被当成有正文扫描，类型断言会红。
        val outcome = resolve("  　")
        assertTrue(outcome is EmptyBody)
    }

    @Test
    fun `参见引导词的圆括号指涉同样识别`() {
        // 红点：引导词只认「详见」不认「参见」，参见句被丢进 leftovers，形态断言会红。
        val outcome = resolve("（参见第七章）", current = 1)
        val ref = firstReference(outcome)
        assertEquals(PARENTHESIS_POINTER, ref.form)
        assertEquals(7, ref.targetChapterNumber)
    }

    @Test
    fun `卷号缺失时章号仍可独立判定`() {
        // 红点：卷号缺失导致整条指涉被判无法定位，意图 / 章号断言会红。
        val outcome = resolve("〔第七章〕", current = 1)
        val ref = firstReference(outcome)
        assertEquals(VOLUME_POINTER, ref.form)
        assertEquals(null, ref.volumeNumber)
        assertEquals(7, ref.targetChapterNumber)
    }

    @Test
    fun `注号非罕见写法解析失败落注号解析失败码`() {
        val outcome = resolve("【注甲】")
        val ref = firstReference(outcome)
        assertEquals(null, ref.noteNumber)
        val unresolved = ref.intent as Unresolved
        assertEquals(UnresolvedReason.NOTE_NUMBER_UNPARSEABLE, unresolved.reason)
    }

    @Test
    fun `见引导词的圆括号指涉同样识别`() {
        val outcome = resolve("（见第七章）", current = 1)
        val ref = firstReference(outcome)
        assertEquals(PARENTHESIS_POINTER, ref.form)
        assertEquals(7, ref.targetChapterNumber)
    }

    @Test
    fun `未识别形态不进引用构造只进 leftovers`() {
        // 红点：UNRECOGNIZED 分支被误造出引用条目，引用条数断言会红。
        val outcome = resolve("【此书】")
        val ok = outcome as Ok
        assertEquals(0, ok.references.size)
        assertEquals(1, ok.leftovers.size)
        assertEquals("【此书】", ok.leftovers[0].rawText)
    }
}
