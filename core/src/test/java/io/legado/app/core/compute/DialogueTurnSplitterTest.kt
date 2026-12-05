package io.legado.app.core.compute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DialogueTurnSplitter] 多人对话归属与交替切分单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：显式指名 ＞ 就近前文 ＞ 二人交替 ＞ 三人待定；同角色连说
 * 多段合并；道白 / 叙述 / 心声 / 回忆分离标层级；空段、空角色表、引号不闭合、提示语冲突、
 * 嵌套超限分别落显式 sealed 分支。每条用例标注「改坏哪条生产规则会让它红」。
 * 本文件不改动生产件，不跑编译、不接渲染层；不判句读（W62）、不推称谓（W90）。
 */
class DialogueTurnSplitterTest {

    /** 取各态轮次序列；拒收 / 数据不足态无轮次，交类型断言卡住。 */
    private fun turnsOf(result: DialogueResult): List<DialogueTurn> = when (result) {
        is DialogueResult.Parsed -> result.turns
        is DialogueResult.PartialParsed -> result.turns
        is DialogueResult.Ambiguous -> result.turns
        is DialogueResult.InsufficientData -> emptyList()
    }

    @Test
    fun `显式提示语指名说话人`() {
        // 红点：提示语旁的角色未被判为显式归属，或来源档位串到就近 / 交替，本用例红。
        val result = DialogueTurnSplitter.split("宝玉道：「你好。」", listOf("宝玉", "黛玉"))
        assertTrue(result is DialogueResult.Parsed)
        val turn = turnsOf(result).last()
        assertEquals("宝玉", turn.speaker)
        assertEquals(SpeakerSource.EXPLICIT_CUE, turn.source)
        assertEquals(SegmentKind.SPEECH, turn.segments.single().kind)
    }

    @Test
    fun `就近前文最近角色归属`() {
        // 红点：前文出现的角色未被就近拾取，或误走交替 / 待定，本用例红。
        val result = DialogueTurnSplitter.split("宝玉推门进来。「你好。」", listOf("宝玉", "黛玉"))
        assertTrue(result is DialogueResult.Parsed)
        val turn = turnsOf(result).last()
        assertEquals("宝玉", turn.speaker)
        assertEquals(SpeakerSource.NEARBY_NAME, turn.source)
    }

    @Test
    fun `二人场景夹叙述后交替推断`() {
        // 红点：夹叙述隔层后未交替给另一方，或相邻续说被误判换边，本用例红。
        val result = DialogueTurnSplitter.split("宝玉道：「一来。」窗外风过。「二来。」", listOf("宝玉", "黛玉"))
        val turns = turnsOf(result)
        assertEquals(3, turns.size)
        assertEquals("宝玉", turns[0].speaker)
        assertEquals("黛玉", turns[2].speaker)
        assertEquals(SpeakerSource.ALTERNATION, turns[2].source)
    }

    @Test
    fun `三人无提示语标待定`() {
        // 红点：三人场景无提示语被强行指派，或待定清单漏收道白原文，本用例红。
        val result = DialogueTurnSplitter.split("「你好。」", listOf("宝玉", "黛玉", "宝钗"))
        assertTrue(result is DialogueResult.Parsed)
        val turn = turnsOf(result).single()
        assertNull(turn.speaker)
        assertEquals(SpeakerSource.PENDING, turn.source)
        assertEquals(listOf("你好。"), (result as DialogueResult.Parsed).pendingSpeakers)
    }

    @Test
    fun `同一角色连说多段合并为一轮`() {
        // 红点：相邻两段道白被拆成两轮，或合并后段数丢失，本用例红。
        // 口径对齐 wave-7 已冻结的前缀吸收模型：「宝玉道：」只作显式指名上下文，不独立成叙述轮；
        // 两句道白并入同一道白轮，故轮次为 1（旧基线模型前缀独立成轮时曾写 2，夹具下标随旧口径订正）。
        val result = DialogueTurnSplitter.split("宝玉道：「一。」「二。」", listOf("宝玉", "黛玉"))
        val turns = turnsOf(result)
        assertEquals(1, turns.size)
        val speechTurn = turns.last()
        assertEquals("宝玉", speechTurn.speaker)
        assertEquals(2, speechTurn.segments.size)
    }

    @Test
    fun `道白与叙述分离各标归属`() {
        // 红点：叙述被挂说话人，或道白 / 叙述体裁串档，本用例红。
        val result = DialogueTurnSplitter.split("宝玉道：「你好。」黛玉低头不语。", listOf("宝玉", "黛玉"))
        val turns = turnsOf(result)
        assertEquals(2, turns.size)
        assertEquals(SegmentKind.SPEECH, turns[0].segments.single().kind)
        assertEquals(SegmentKind.NARRATION, turns[1].segments.single().kind)
        assertNull(turns[1].speaker)
        assertEquals(SpeakerSource.NARRATION, turns[1].source)
    }

    @Test
    fun `心声段标心声层级`() {
        // 红点：心想 / 暗道后的道白未判为心声体裁，本用例红。
        val result = DialogueTurnSplitter.split("宝玉心想：「她会来吗？」", listOf("宝玉", "黛玉"))
        val turn = turnsOf(result).last()
        assertEquals(SegmentKind.THOUGHT, turn.segments.single().kind)
    }

    @Test
    fun `回忆段标回忆层级`() {
        // 红点：回忆 / 想起后的追述未判为回忆体裁，本用例红。
        val result = DialogueTurnSplitter.split("他回忆当年：「春风依旧。」", listOf("宝玉", "黛玉"))
        val turn = turnsOf(result).last()
        assertEquals(SegmentKind.FLASHBACK, turn.segments.single().kind)
    }

    @Test
    fun `引号不闭合拒收`() {
        // 红点：残段引号被静默补全并切出轮次，或落数据不足以外的分支，本用例红。
        val result = DialogueTurnSplitter.split("「你好", listOf("宝玉", "黛玉"))
        assertTrue(result is DialogueResult.InsufficientData)
        assertTrue((result as DialogueResult.InsufficientData).reason.contains("引号"))
    }

    @Test
    fun `提示语与多角色冲突并列留痕`() {
        // 红点：并列角色被静默择一，或冲突清单漏记动词与角色，本用例红。
        val result = DialogueTurnSplitter.split("宝玉黛玉道：「谁说的？」", listOf("宝玉", "黛玉"))
        assertTrue(result is DialogueResult.Ambiguous)
        val ambiguous = result as DialogueResult.Ambiguous
        assertEquals(1, ambiguous.conflicts.size)
        assertEquals("道", ambiguous.conflicts.single().cueVerb)
        assertEquals(listOf("宝玉", "黛玉"), ambiguous.conflicts.single().adjacentNames)
    }

    @Test
    fun `角色表为空拒收`() {
        // 红点：空角色表被默认兜底出归属，或落解析分支，本用例红。
        val result = DialogueTurnSplitter.split("「你好。」", emptyList())
        assertTrue(result is DialogueResult.InsufficientData)
        assertTrue((result as DialogueResult.InsufficientData).reason.contains("角色表"))
    }

    @Test
    fun `嵌套深度超上限部分解析`() {
        // 红点：四层以上套写被静默压平，或落全解析 / 拒收分支，本用例红。
        val result = DialogueTurnSplitter.split("「一『二“三『四』”』」", listOf("宝玉", "黛玉"))
        assertTrue(result is DialogueResult.PartialParsed)
        val seg = turnsOf(result).single().segments.single()
        assertTrue(seg.depth <= DialogueTurnSplitter.MAX_NESTING_DEPTH)
    }

    @Test
    fun `段落为空拒收`() {
        // 红点：空串被兜底出空轮次，或落其他分支，本用例红。
        val result = DialogueTurnSplitter.split("", listOf("宝玉", "黛玉"))
        assertTrue(result is DialogueResult.InsufficientData)
    }

    @Test
    fun `同输入两次结果确定一致`() {
        // 红点：同一段落两次切分结论不一致（顺序 / 归属漂移），本用例红。
        val names = listOf("宝玉", "黛玉")
        val first = DialogueTurnSplitter.split("宝玉道：「你好。」黛玉不语。", names)
        val second = DialogueTurnSplitter.split("宝玉道：「你好。」黛玉不语。", names)
        assertEquals(first, second)
    }

    @Test
    fun `纯旁白段落归入叙述无待定`() {
        // 红点：纯叙述被猜出道白归属，或待定清单非空，本用例红。
        val result = DialogueTurnSplitter.split("黛玉低头不语，只望着窗外。", listOf("宝玉", "黛玉"))
        assertTrue(result is DialogueResult.Parsed)
        val turn = turnsOf(result).single()
        assertEquals(SegmentKind.NARRATION, turn.segments.single().kind)
        assertTrue((result as DialogueResult.Parsed).pendingSpeakers.isEmpty())
    }

    @Test
    fun `破折号起头按道白收`() {
        // 红点：句首破折号道白被并入叙述，本用例红。
        val result = DialogueTurnSplitter.split("——你好。", listOf("宝玉", "黛玉"))
        val turn = turnsOf(result).single()
        assertEquals(SegmentKind.SPEECH, turn.segments.single().kind)
    }
}
