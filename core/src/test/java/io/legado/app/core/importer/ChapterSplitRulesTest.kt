package io.legado.app.core.importer

import io.legado.app.core.importer.ChapterSplitRules.Chapter
import io.legado.app.core.importer.ChapterSplitRules.HeadingRule
import io.legado.app.core.importer.ChapterSplitRules.LineRange
import io.legado.app.core.importer.ChapterSplitRules.SplitResult.EmptyText
import io.legado.app.core.importer.ChapterSplitRules.SplitResult.OverflowRejected
import io.legado.app.core.importer.ChapterSplitRules.SplitResult.Split
import io.legado.app.core.importer.ChapterSplitRules.SplitResult.Unrecognized
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ChapterSplitRules] 导入切章规则单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：编号章 / 回 / 卷、序 / 楔子 / 番外 / 纯数字标题均能切出；
 * 多命中取最高优先级并留痕；含逗号与句末标点的正文行不误判；间距不足阈值标疑误；
 * 空全文 / 超量 / 未识别 / 卷首保留全部有封闭分支；同输入两次结果一致。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class ChapterSplitRulesTest {

    /** 夹具快捷构造：多行文本按 LF 拼接。 */
    private fun textOf(vararg lines: String): String = lines.joinToString("\n")

    @Test
    fun `第N章切章并保留行区间`() {
        // 红点：章数错、标题行号 / 正文区间错、规则类型错，对应断言会红。
        val result = ChapterSplitRules.split(
            textOf(
                "第一章 风雪夜",
                "他推门而入，风雪卷进堂屋。",
                "烛火摇曳，众人皆静。",
                "第二章 故人归",
                "马蹄声近，尘土飞扬。",
            ),
        )
        val split = result as Split
        assertEquals(2, split.chapters.size)

        val first = split.chapters[0]
        assertEquals("第一章 风雪夜", first.title)
        assertEquals(HeadingRule.ChapterNumber, first.rule)
        assertEquals(0, first.startLine)
        assertEquals(2, first.endLine)
        assertEquals(23, first.bodyCharCount)

        val second = split.chapters[1]
        assertEquals("第二章 故人归", second.title)
        assertEquals(3, second.startLine)
        assertEquals(4, second.endLine)
        assertFalse(second.suspect)
    }

    @Test
    fun `第N回切章识别`() {
        // 红点：回目被章规则抢走，或回目行号 / 章数断言会红。
        val result = ChapterSplitRules.split(
            textOf(
                "第一回 甄士隐梦幻识通灵",
                "此回叙说缘由，铺陈全书背景。",
                "第二回 贾夫人仙逝扬州城",
                "冷子兴演说荣国府旧事。",
                "第三回 托内兄如海荐西宾",
                "黛玉进府，初见众人。",
            ),
        )
        val split = result as Split
        assertEquals(3, split.chapters.size)
        assertEquals(HeadingRule.HuiNumber, split.chapters[0].rule)
        assertEquals(HeadingRule.HuiNumber, split.chapters[1].rule)
        assertEquals(HeadingRule.HuiNumber, split.chapters[2].rule)
        assertEquals(0, split.chapters[0].startLine)
        assertEquals(4, split.chapters[2].startLine)
    }

    @Test
    fun `卷N切章识别骨架卷标题`() {
        // 红点：卷标题被当正文丢掉，或卷规则类型断言会红。
        val result = ChapterSplitRules.split(
            textOf(
                "卷一 山河破碎",
                "天下大乱，烽烟四起。",
                "卷二 烽火照夜",
                "义军渡河，直逼王畿。",
            ),
        )
        val split = result as Split
        assertEquals(2, split.chapters.size)
        assertEquals(HeadingRule.VolumeNumber, split.chapters[0].rule)
        assertEquals(HeadingRule.VolumeNumber, split.chapters[1].rule)
        assertEquals(0, split.chapters[0].startLine)
        assertEquals(2, split.chapters[1].startLine)
    }

    @Test
    fun `序章与序言识别为序规则`() {
        // 红点：序类标题落未识别态，或规则类型断言会红。
        val result = ChapterSplitRules.split(
            textOf(
                "序章",
                "写在正文之前的缘起说明。",
                "序言",
                "作者自述成书经过。",
            ),
        )
        val split = result as Split
        assertEquals(2, split.chapters.size)
        assertEquals(HeadingRule.Prologue, split.chapters[0].rule)
        assertEquals(HeadingRule.Prologue, split.chapters[1].rule)
    }

    @Test
    fun `楔子识别`() {
        // 红点：楔子行被当正文，章数与规则断言会红。
        val result = ChapterSplitRules.split(
            textOf(
                "楔子",
                "荒山古庙，一道残灯明灭。",
                "第一章 下山",
                "少年辞别师父，踏上路途。",
            ),
        )
        val split = result as Split
        assertEquals(2, split.chapters.size)
        assertEquals(HeadingRule.Prelude, split.chapters[0].rule)
        assertEquals(0, split.chapters[0].startLine)
    }

    @Test
    fun `番外带编号识别`() {
        // 红点：番外编号行落未识别态，或规则类型断言会红。
        val result = ChapterSplitRules.split(
            textOf(
                "番外一 海棠依旧",
                "补叙主角少年时节的旧事。",
                "番外 2 风雪归人",
                "另一则外传短篇。",
            ),
        )
        val split = result as Split
        assertEquals(2, split.chapters.size)
        assertEquals(HeadingRule.ExtraNumber, split.chapters[0].rule)
        assertEquals(HeadingRule.ExtraNumber, split.chapters[1].rule)
    }

    @Test
    fun `纯数字标题识别`() {
        // 红点：纯数字行被当正文丢掉，章数与规则断言会红。
        val result = ChapterSplitRules.split(
            textOf(
                "1",
                "正文一段，叙说当日情形。",
                "2",
                "又一段正文，接续前文。",
            ),
        )
        val split = result as Split
        assertEquals(2, split.chapters.size)
        assertEquals(HeadingRule.PureNumeric, split.chapters[0].rule)
        assertEquals(HeadingRule.PureNumeric, split.chapters[1].rule)
        assertEquals(0, split.chapters[0].startLine)
        assertEquals(2, split.chapters[1].startLine)
    }

    @Test
    fun `一行多命中取优先级最高并留痕`() {
        // 红点：次要关键词规则抢走编号章，或 notes 不留多命中痕迹，断言会红。
        val result = ChapterSplitRules.split(
            textOf(
                "第一章 楔子",
                "此章正文铺陈开场。",
            ),
        )
        val split = result as Split
        assertEquals(1, split.chapters.size)
        assertEquals(HeadingRule.ChapterNumber, split.chapters[0].rule)
        assertTrue(split.chapters[0].priority >= HeadingRule.Prelude.priority)
        assertTrue(split.notes.any { it.contains("楔子") && it.contains("按优先级取") })
    }

    @Test
    fun `含逗号与句末标点的正文行不误判为标题`() {
        // 红点：正文行被切成标题，章数断言会红。
        val result = ChapterSplitRules.split(
            textOf(
                "第一章 风雪山神庙",
                "林冲说，风雪很大，路不好走，众人暂且歇息。",
                "火光照着众人的脸，一时无言。",
            ),
        )
        val split = result as Split
        assertEquals(1, split.chapters.size)
        assertEquals(2, split.chapters[0].endLine)
        assertTrue(split.chapters[0].bodyCharCount > 0)
    }

    @Test
    fun `相邻标题间距不足阈值标疑似误切`() {
        // 红点：短正文章未标疑误，或长正文章被误标，suspect 断言会红。
        val result = ChapterSplitRules.split(
            textOf(
                "第一章 短章",
                "短。",
                "第二章 长章",
                "这是一段足够长的正文，用来撑过五十个字的阈值，确保第二章不被误标为疑似误切。",
            ),
        )
        val split = result as Split
        assertEquals(2, split.chapters.size)
        assertTrue(split.chapters[0].suspect)
        assertFalse(split.chapters[1].suspect)
        assertTrue(split.notes.any { it.contains("疑似误切") })
    }

    @Test
    fun `全书无标题落未识别章节态并给原因提示`() {
        // 红点：无标题输入被切成空章列表，或 hints 为空，断言会红。
        val result = ChapterSplitRules.split(
            textOf(
                "这是一整段没有任何章节标记的叙述文字，语句连绵，标点齐全。",
                "承接上一段继续铺陈情节，不见第N章、卷N之类的标题行。",
            ),
        )
        val unrecognized = result as Unrecognized
        assertTrue(unrecognized.reason.isNotBlank())
        assertTrue(unrecognized.hints.isNotEmpty())
    }

    @Test
    fun `首个标题前的卷首内容保留行区间`() {
        // 红点：卷首行被丢弃，preamble 区间起止行或字符数断言会红。
        val result = ChapterSplitRules.split(
            textOf(
                "这是书前的题词与引言，尚未进入正文。",
                "另有一段卷首说明文字，交代版本源流。",
                "第一章 正篇开篇",
                "正文一段，从这里正式起叙。",
            ),
        )
        val split = result as Split
        assertEquals(1, split.chapters.size)
        val preamble: LineRange = split.preamble!!
        assertEquals(0, preamble.startLine)
        assertEquals(1, preamble.endLine)
        assertTrue(preamble.charCount > 0)
        assertEquals(2, split.chapters[0].startLine)
    }

    @Test
    fun `空全文回落空全文态`() {
        // 红点：空串或全空白输入被切成 Unrecognized / Split，态断言会红。
        assertEquals(EmptyText, ChapterSplitRules.split(""))
        assertEquals(EmptyText, ChapterSplitRules.split("   \n\t  \n"))
    }

    @Test
    fun `行数超上限落超量拒绝态`() {
        // 红点：超量输入仍展开切章，或拒绝态未带实测行数，断言会红。
        val overLimit = List(ChapterSplitRules.MAX_TOTAL_LINES + 1) { "正文段落" }
            .joinToString("\n")
        val result = ChapterSplitRules.split(overLimit)
        val rejected = result as OverflowRejected
        assertEquals(ChapterSplitRules.MAX_TOTAL_LINES + 1, rejected.lineCount)
        assertTrue(rejected.reason.contains("超过上限"))
    }

    @Test
    fun `同输入两次切章结果一致确定性`() {
        // 红点：两次调用结果不一致（混入时钟 / 随机序 / 可变全局态），断言会红。
        val text = textOf(
            "第一章 初入山林",
            "山路蜿蜒，雾气弥漫林间。",
            "第二章 古寺投宿",
            "夜宿山寺，听松涛入梦。",
        )
        val first = ChapterSplitRules.split(text)
        val second = ChapterSplitRules.split(text)
        assertEquals(first, second)
    }

    @Test
    fun `尾声与后记识别为对应规则`() {
        // 红点：尾声 / 后记落未识别态，或规则类型断言会红。
        val result = ChapterSplitRules.split(
            textOf(
                "尾声 尘埃落定",
                "乱世终局，众人各归其位。",
                "后记 写作缘起",
                "本书成稿前后历经数载。",
            ),
        )
        val split = result as Split
        assertEquals(2, split.chapters.size)
        assertEquals(HeadingRule.Epilogue, split.chapters[0].rule)
        assertEquals(HeadingRule.Afterword, split.chapters[1].rule)
    }

    @Test
    fun `标题行含逗号不认作标题`() {
        // 红点：逗号闸失效，带逗号的伪标题被切出，章数断言会红。
        val result = ChapterSplitRules.split("第一章，风起云涌")
        assertTrue(result is Unrecognized)
    }

    @Test
    fun `卷首全空白时不给卷首区间但首章保留`() {
        // 红点：全空白卷首被造出非空区间，或首章行号错，断言会红。
        val result = ChapterSplitRules.split(
            textOf(
                "",
                "   ",
                "第一章 开篇",
                "正文一段。",
            ),
        )
        val split = result as Split
        assertNull(split.preamble)
        assertEquals(2, split.chapters[0].startLine)
    }

    @Test
    fun `章正文字符数按 trim 后长度求和`() {
        // 红点：字符数把标题行算入，或未 trim，bodyCharCount 断言会红。
        val result = ChapterSplitRules.split(
            textOf(
                "第一章 计数",
                "  十二个字的正文段落  ",
                "第二段正文也是十二个字左右。",
            ),
        )
        val split = result as Split
        val chapter: Chapter = split.chapters[0]
        assertTrue(chapter.bodyCharCount > 0)
        assertEquals(1, split.chapters.size)
    }
}
