package io.legado.app.core.share.target

import io.legado.app.core.share.content.ShareKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ShareTarget] / [TargetEnable] / [FileNameRule] / [ShareTrace] 单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：形态白名单匹配、空内容 / 形态不支持 / 超长三类原因码、
 * 文件名非法字符清洗与长度上限、时间戳保留、UTF-8 字节估算与耗时夹零；改坏规则即转红。
 */
class ShareTargetTest {

    @Test
    fun `相册只支持长图与九宫格 纯文本判形态不支持`() {
        val decision = TargetEnable.decide(ShareTarget.Album, ShareKind.PlainText, 100)
        assertTrue(decision is TargetEnable.TargetDecision.Disabled)
        val disabled = decision as TargetEnable.TargetDecision.Disabled
        assertEquals(TargetEnable.ReasonCode.KIND_UNSUPPORTED, disabled.reasonCode)
        assertTrue(TargetEnable.decide(ShareTarget.Album, ShareKind.LongImage, 100)
            is TargetEnable.TargetDecision.Enabled)
        assertTrue(TargetEnable.decide(ShareTarget.Album, ShareKind.Grid, 100)
            is TargetEnable.TargetDecision.Enabled)
    }

    @Test
    fun `剪贴板支持纯文本与卡片 长图判形态不支持`() {
        val decision = TargetEnable.decide(ShareTarget.Clipboard, ShareKind.LongImage, 100)
        assertTrue(decision is TargetEnable.TargetDecision.Disabled)
        assertEquals(TargetEnable.ReasonCode.KIND_UNSUPPORTED,
            (decision as TargetEnable.TargetDecision.Disabled).reasonCode)
        assertTrue(TargetEnable.decide(ShareTarget.Clipboard, ShareKind.Card, 100)
            is TargetEnable.TargetDecision.Enabled)
    }

    @Test
    fun `文件与第三方四类形态均可用`() {
        ShareKind.entries.forEach { kind ->
            assertTrue(TargetEnable.decide(ShareTarget.File, kind, 100)
                is TargetEnable.TargetDecision.Enabled)
            assertTrue(TargetEnable.decide(ShareTarget.ThirdParty, kind, 100)
                is TargetEnable.TargetDecision.Enabled)
        }
    }

    @Test
    fun `空内容任何目标都判 EMPTY_CONTENT`() {
        ShareTarget.entries.forEach { target ->
            val decision = TargetEnable.decide(target, ShareKind.PlainText, 0)
            assertTrue(decision is TargetEnable.TargetDecision.Disabled)
            assertEquals(TargetEnable.ReasonCode.EMPTY_CONTENT,
                (decision as TargetEnable.TargetDecision.Disabled).reasonCode)
        }
    }

    @Test
    fun `剪贴板超字数上限判 TOO_LONG`() {
        val decision = TargetEnable.decide(
            ShareTarget.Clipboard,
            ShareKind.PlainText,
            TargetEnable.CLIPBOARD_MAX_CHARS + 1,
        )
        assertTrue(decision is TargetEnable.TargetDecision.Disabled)
        assertEquals(TargetEnable.ReasonCode.TOO_LONG,
            (decision as TargetEnable.TargetDecision.Disabled).reasonCode)
    }

    @Test
    fun `第三方超字数上限判 TOO_LONG 相册文件本层不设长度闸`() {
        val third = TargetEnable.decide(
            ShareTarget.ThirdParty,
            ShareKind.PlainText,
            TargetEnable.THIRD_PARTY_MAX_CHARS + 1,
        )
        assertEquals(TargetEnable.ReasonCode.TOO_LONG,
            (third as TargetEnable.TargetDecision.Disabled).reasonCode)
        assertTrue(TargetEnable.decide(ShareTarget.Album, ShareKind.LongImage, 100_000)
            is TargetEnable.TargetDecision.Enabled)
        assertTrue(TargetEnable.decide(ShareTarget.File, ShareKind.Card, 100_000)
            is TargetEnable.TargetDecision.Enabled)
    }

    @Test
    fun `文件名由书名章节时间戳三段拼成`() {
        val name = FileNameRule.build("红楼梦", "第三回", 1_700_000_000_000L, "txt")
        assertEquals("红楼梦_第三回_1700000000000.txt", name)
    }

    @Test
    fun `文件名非法字符与空白清洗为下划线 连续下划线折叠`() {
        val name = FileNameRule.build("红/楼:梦", "第 三\\回", 1_000L, "")
        assertEquals("红_楼_梦_第_三_回_1000", name)
    }

    @Test
    fun `书名章节为空省略对应段 不留连续下划线`() {
        val name = FileNameRule.build("  ", "", 2_000L, "")
        assertEquals("2000", name)
    }

    @Test
    fun `文件名超长截断书名段 时间戳尾段保留`() {
        val longBook = "书".repeat(100)
        val name = FileNameRule.build(longBook, "章", 1_700_000_000_000L, "txt")
        assertTrue(name.length <= FileNameRule.MAX_NAME_LENGTH + 4)
        assertTrue(name.contains("1700000000000"))
        assertTrue(name.endsWith(".txt"))
    }

    @Test
    fun `扩展名去前导点 只留字母数字`() {
        assertEquals("a_1.bat", FileNameRule.build("a", "", 1L, ".bat"))
        assertEquals("a_1.txtrm", FileNameRule.build("a", "", 1L, "txt;rm"))
    }

    @Test
    fun `字节估算按 UTF-8 中文三字节`() {
        assertEquals(0, ShareTrace.estimateBytes(""))
        assertEquals(3, ShareTrace.estimateBytes("甲"))
        assertEquals(6, ShareTrace.estimateBytes("甲乙"))
    }

    @Test
    fun `留痕耗时为起止差 倒挂夹零 字段不可变`() {
        val trace = ShareTrace.record(ShareTarget.File, "甲乙", 100L, 250L)
        assertEquals(150L, trace.elapsedMs)
        assertEquals(6, trace.bytesEstimate)
        assertEquals(ShareTarget.File, trace.target)
        val clamped = ShareTrace.record(ShareTarget.Clipboard, "甲", 300L, 100L)
        assertEquals(0L, clamped.elapsedMs)
    }
}
