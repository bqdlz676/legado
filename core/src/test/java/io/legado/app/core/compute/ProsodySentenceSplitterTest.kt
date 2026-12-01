package io.legado.app.core.compute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ProsodySentenceSplitter] 古文断句与韵律标注内核单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：句 ＞ 读 ＞ 顿三级定级；曰 / 云 / 言后补读级推断断点；
 * 等长相邻句成对；四六交替补顿；句末同韵字粗判聚簇；注音 / 夹注区间硬保护；空正文、
 * 纯标点、骈句单边、韵脚少于两句分别落显式 sealed 分支。每条用例标注「改坏哪条生产
 * 规则会让它红」。本文件不改动生产件，不跑编译、不接渲染层。
 */
class ProsodySentenceSplitterTest {

    /** 取断句点序列；PartialSplit 与 Split 都交 marks，边界分支另由类型断言卡住。 */
    private fun marksOf(result: ProsodyResult): List<ProsoMark> = when (result) {
        is ProsodyResult.Split -> result.marks
        is ProsodyResult.PartialSplit -> result.marks
        is ProsodyResult.Rejected -> emptyList()
        is ProsodyResult.InsufficientData -> emptyList()
    }

    @Test
    fun `空串返回InsufficientData`() {
        // 红点：空正文被当成可切分句兜底出断点，或落到 Rejected，本用例红。
        val result = ProsodySentenceSplitter.split("")
        assertTrue(result is ProsodyResult.InsufficientData)
        assertTrue((result as ProsodyResult.InsufficientData).reason.isNotEmpty())
    }

    @Test
    fun `纯空白串返回InsufficientData`() {
        // 红点：纯空白被判成无汉字拒收，或静默返回空断点，本用例红。
        val result = ProsodySentenceSplitter.split("   \t\n ")
        assertTrue(result is ProsodyResult.InsufficientData)
    }

    @Test
    fun `字符全为标点返回Rejected`() {
        // 红点：纯标点被切出句读断点，或落数据不足分支，本用例红。
        val result = ProsodySentenceSplitter.split("，。、；！？")
        assertTrue(result is ProsodyResult.Rejected)
        assertTrue((result as ProsodyResult.Rejected).reason.contains("标点"))
    }

    @Test
    fun `句读三级按标点定级句高于读高于顿`() {
        // 红点：标点级别串档（逗号判成句、顿号判成读），层级顺序断言会红。
        val result = ProsodySentenceSplitter.split("风，雨、雪。")
        val marks = marksOf(result)
        assertEquals(3, marks.size)
        assertEquals(ProsoLevel.READ, marks[0].level)
        assertEquals(ProsoLevel.PAUSE, marks[1].level)
        assertEquals(ProsoLevel.SENTENCE, marks[2].level)
    }

    @Test
    fun `标点断点下标与锚点对齐原文`() {
        // 红点：断点下标错位、或锚点字取成邻字，下标与锚点断言会红。
        val result = ProsodySentenceSplitter.split("风，雨、雪。")
        val marks = marksOf(result)
        assertEquals(1, marks[0].index)
        assertEquals('，', marks[0].anchor)
        assertEquals(3, marks[1].index)
        assertEquals('、', marks[1].anchor)
        assertEquals(5, marks[2].index)
        assertEquals('。', marks[2].anchor)
    }

    @Test
    fun `曰字后起句补读级推断断点`() {
        // 红点：起句动词后不补断点，或补成句 / 顿级、来源判错，本用例红。
        val result = ProsodySentenceSplitter.split("子曰学而时习之不亦说乎")
        val marks = marksOf(result)
        val speechMark = marks.single { it.source == ProsoSource.SPEECH_VERB }
        assertEquals(2, speechMark.index)
        assertEquals(ProsoLevel.READ, speechMark.level)
        assertEquals('曰', speechMark.anchor)
    }

    @Test
    fun `等长相邻句成对配对`() {
        // 红点：等长句未配成对、句长计数把标点算入，或左右区间错位，本用例红。
        val result = ProsodySentenceSplitter.split("青山横北郭。白水绕东城。")
        assertTrue(result is ProsodyResult.Split)
        val split = result as ProsodyResult.Split
        assertEquals(1, split.pairs.size)
        val pair = split.pairs.first()
        assertEquals(5, pair.clauseLength)
        assertEquals(0, pair.leftStart)
        assertEquals(5, pair.leftEndExclusive)
        assertEquals(6, pair.rightStart)
        assertEquals(11, pair.rightEndExclusive)
    }

    @Test
    fun `四六长联按交替节奏补顿级断点`() {
        // 红点：节奏边界漏补 / 多补、层级判成读或句，本用例红。
        val result = ProsodySentenceSplitter.split("天地玄黄宇宙洪荒日月盈昃辰宿列张")
        val rhythmMarks = marksOf(result).filter { it.source == ProsoSource.RHYTHMIC_PAUSE }
        assertEquals(listOf(4, 10, 14), rhythmMarks.map { it.index })
        assertTrue(rhythmMarks.all { it.level == ProsoLevel.PAUSE })
    }

    @Test
    fun `同韵句末字归入同一粗韵簇`() {
        // 红点：同韵字未聚簇、韵组名判错、句末字顺序颠倒，本用例红。
        val result = ProsodySentenceSplitter.split("旧宅傍山家。新篱护落花。")
        assertTrue(result is ProsodyResult.Split)
        val split = result as ProsodyResult.Split
        assertEquals(1, split.rhymeClusters.size)
        val cluster = split.rhymeClusters.first()
        assertEquals("麻", cluster.groupKey)
        assertEquals(listOf('家', '花'), cluster.finals.map { it.char })
    }

    @Test
    fun `自动括注区间内不切开`() {
        // 红点：夹注括号内部落进推断断点，保护区间断言会红。
        val result = ProsodySentenceSplitter.split("子曰（弟子入则孝）诗云")
        val marks = marksOf(result)
        assertTrue(marks.none { it.index in 2..8 })
    }

    @Test
    fun `上层传入保护区间内不切开`() {
        // 红点：显式 protectedSpans 未生效，区间内被补出节奏断点，本用例红。
        val result = ProsodySentenceSplitter.split(
            "关关雎鸠在河之洲",
            protectedSpans = listOf(IntRange(3, 5)),
        )
        val marks = marksOf(result)
        assertTrue(marks.none { it.index in 3..5 })
    }

    @Test
    fun `骈句单边未配对降级PartialSplit`() {
        // 红点：单边四字骈句被硬配 / 丢弃，或未进 unresolved，本用例红。
        val result = ProsodySentenceSplitter.split("关关雎鸠，在河之洲渚。")
        assertTrue(result is ProsodyResult.PartialSplit)
        val partial = result as ProsodyResult.PartialSplit
        assertTrue(partial.unresolved.any { it.kind == UnresolvedKind.LONE_COUPLET })
        assertTrue(partial.reason.isNotEmpty())
    }

    @Test
    fun `韵脚少于两句显式PartialSplit`() {
        // 红点：单句也出空聚簇判 Split，或未登记 RhymeSparse，本用例红。
        val result = ProsodySentenceSplitter.split("床前明月光。")
        assertTrue(result is ProsodyResult.PartialSplit)
        val partial = result as ProsodyResult.PartialSplit
        assertTrue(partial.unresolved.any { it.kind == UnresolvedKind.RHYME_SPARSE })
    }

    @Test
    fun `重复调用同一输入结果确定性相等`() {
        // 红点：规则含遍历序 / 哈希序不确定因素，两次结果不等，本用例红。
        val text = "青山横北郭。白水绕东城。"
        assertEquals(ProsodySentenceSplitter.split(text), ProsodySentenceSplitter.split(text))
    }

    @Test
    fun `切点下标严格单调递增`() {
        // 红点：去重 / 排序遗漏导致同位或逆序断点，单调性断言会红。
        val result = ProsodySentenceSplitter.split("风，雨、雪。")
        val indices = marksOf(result).map { it.index }
        assertEquals(indices.sorted(), indices)
        assertEquals(indices.size, indices.distinct().size)
    }

    @Test
    fun `未收入韵表的句末字不猜韵不入簇`() {
        // 红点：未知句末字被强行归组出空簇 / 假簇，本用例红。
        val result = ProsodySentenceSplitter.split("青山横北郭。白水绕东城。")
        assertTrue(result is ProsodyResult.Split)
        val split = result as ProsodyResult.Split
        assertFalse(split.rhymeClusters.any { it.finals.isNotEmpty() })
    }
}
