package io.legado.app.core.annotate

import io.legado.app.core.annotate.AnchorRelocator.DEFAULT_MAX_CANDIDATES
import io.legado.app.core.annotate.AnchorRelocator.OldAnchor
import io.legado.app.core.annotate.AnchorRelocator.RelocationOutcome.Ambiguous
import io.legado.app.core.annotate.AnchorRelocator.RelocationOutcome.InsufficientData
import io.legado.app.core.annotate.AnchorRelocator.RelocationOutcome.Lost
import io.legado.app.core.annotate.AnchorRelocator.RelocationOutcome.Relocated
import io.legado.app.core.annotate.AnchorRelocator.RelocationOutcome
import io.legado.app.core.annotate.AnchorRelocator.RelocationStrategy
import io.legado.app.core.annotate.AnchorRelocator.RevisedChapter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [AnchorRelocator] 书文本变更后批注锚点重定位单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：原文精确唯一命中 → 多处命中前后文加权消歧 → 模糊窗口回退 →
 * 全失配保留原值落 Lost；歧义列候选不猜、拒入给原因。每条用例标注「改坏哪条生产规则会
 * 让它红」。
 */
class AnchorRelocatorTest {

    /** 夹具正文：片段「松风入耳来」位于 [10, 15)，前文「溪水绕村流」、后文「暮色满山头」。 */
    private val bodyA = "山行见远路溪水绕村流松风入耳来暮色满山头"

    /** 夹具快捷构造章节列表；序号按下标 0 起始生成。 */
    private fun chapters(vararg bodies: String): List<RevisedChapter> =
        bodies.mapIndexed { index, body -> RevisedChapter(chapterIndex = index, body = body) }

    /** 夹具快捷构造旧锚点；章序 / 偏移 / 原文 / 前后文可覆写，其余走常用值。 */
    private fun anchor(
        chapterIndex: Int = 0,
        oldOffset: Int = 10,
        excerpt: String = "松风入耳来",
        before: String = "溪水绕村流",
        after: String = "暮色满山头",
    ): OldAnchor = OldAnchor(
        chapterIndex = chapterIndex,
        oldOffset = oldOffset,
        excerpt = excerpt,
        contextBefore = before,
        contextAfter = after,
    )

    /** 夹具快捷发起重定位；候选上限可覆写，其余走内核缺省。 */
    private fun relocate(
        anchor: OldAnchor,
        chapters: List<RevisedChapter>,
        maxCandidates: Int = DEFAULT_MAX_CANDIDATES,
    ): RelocationOutcome = AnchorRelocator.relocate(
        anchor = anchor,
        newChapters = chapters,
        maxCandidates = maxCandidates,
    )

    @Test
    fun `原文唯一原样命中按精确策略重锚`() {
        // 红点：唯一命中被错走消歧 / 模糊通道，或落点区间取错，类型 / 策略 / 区间断言会红。
        val outcome = relocate(anchor(), chapters(bodyA))
        val relocated = outcome as Relocated
        assertEquals(RelocationStrategy.ExactExcerpt, relocated.strategy)
        assertEquals(0, relocated.anchor.chapterIndex)
        assertEquals(10, relocated.anchor.start)
        assertEquals(15, relocated.anchor.end)
        assertTrue(relocated.anchor.confidence > 0.9)
    }

    @Test
    fun `多处命中按前后文加权择出上下文贴合者`() {
        // 红点：两处同文被等势判歧义，或错取上下文不符的第一处，策略 / 落点断言会红。
        val bodyB = "甲甲甲甲甲甲松风入耳来乙乙乙乙乙乙溪水绕村流松风入耳来暮色满山头"
        val secondStart = bodyB.indexOf("松风入耳来", bodyB.indexOf("松风入耳来") + 1)
        val outcome = relocate(anchor(oldOffset = secondStart), chapters(bodyB))
        val relocated = outcome as Relocated
        assertEquals(RelocationStrategy.ContextDisambiguated, relocated.strategy)
        assertEquals(secondStart, relocated.anchor.start)
    }

    @Test
    fun `章节内整体平移后旧偏移过期仍按原文定位`() {
        // 红点：平移后依赖旧偏移就近错取别处，或把唯一命中判成歧义，落点断言会红。
        val outcome = relocate(anchor(oldOffset = 2), chapters(bodyA))
        val relocated = outcome as Relocated
        assertEquals(RelocationStrategy.ExactExcerpt, relocated.strategy)
        assertEquals(10, relocated.anchor.start)
    }

    @Test
    fun `前文插入字符后落点随之后移`() {
        // 红点：插入字后偏移未右移仍按旧偏移落点，起点断言会红。
        val revised = "风烟" + bodyA
        val outcome = relocate(anchor(), chapters(revised))
        val relocated = outcome as Relocated
        assertEquals(12, relocated.anchor.start)
        assertEquals(17, relocated.anchor.end)
    }

    @Test
    fun `前文删除字符后落点随之左移`() {
        // 红点：删除字后偏移未左移仍按旧偏移落点，起点断言会红。
        val revised = bodyA.substring(2)
        val outcome = relocate(anchor(), chapters(revised))
        val relocated = outcome as Relocated
        assertEquals(8, relocated.anchor.start)
        assertEquals(13, relocated.anchor.end)
    }

    @Test
    fun `原文微改无原样子串时模糊窗口命中`() {
        // 红点：单字微改被判全失配落 Lost，或模糊窗口取错区间，类型 / 策略 / 区间断言会红。
        val revised = bodyA.replace("耳", "眼")
        val outcome = relocate(anchor(), chapters(revised))
        val relocated = outcome as Relocated
        assertEquals(RelocationStrategy.FuzzyWindow, relocated.strategy)
        assertEquals(10, relocated.anchor.start)
        assertEquals(15, relocated.anchor.end)
        assertTrue(relocated.anchor.confidence > 0.0)
    }

    @Test
    fun `歧义候选按置信度降序确定性排列`() {
        // 红点：候选顺序未按得分降序，或同输入两次顺序漂移，排序断言会红。
        val body = (1..3).joinToString("·") { "松风入耳来" }
        val outcome = relocate(anchor(before = "", after = "", oldOffset = 40), chapters(body))
        val ambiguous = outcome as Ambiguous
        assertEquals(3, ambiguous.candidates.size)
        val scores = ambiguous.candidates.map { it.score }
        assertTrue(scores == scores.sortedDescending())
        assertEquals(0, ambiguous.candidates.first().spot.chapterIndex)
    }

    @Test
    fun `原文与模糊窗口全失配落 Lost 并保留旧锚原值`() {
        // 红点：全失配被判 InsufficientData / 误给落点，或旧锚原值被丢，类型 / 原值断言会红。
        val unrelated = "天地玄黄宇宙洪荒日月盈昃辰宿列张寒来暑往秋收冬藏"
        val oldAnchor = anchor()
        val outcome = relocate(oldAnchor, chapters(unrelated))
        val lost = outcome as Lost
        assertEquals(oldAnchor, lost.anchor)
        assertTrue(lost.reason.isNotEmpty())
    }

    @Test
    fun `候选数超上限截断上报为歧义`() {
        // 红点：超上限未截断撑爆列表，或未标歧义原因，候选数 / 类型断言会红。
        val body = (1..5).joinToString("·") { "松风入耳来" }
        val outcome = relocate(anchor(before = "", after = ""), chapters(body), maxCandidates = 3)
        val ambiguous = outcome as Ambiguous
        assertEquals(3, ambiguous.candidates.size)
        assertTrue(ambiguous.reason.contains("超上限"))
    }

    @Test
    fun `旧锚脏数据（负章序、负偏移）拒入`() {
        // 红点：脏锚进入匹配分支给出落点，或落 Lost 丢失拒入口径，类型断言会红。
        val outcome = relocate(anchor(chapterIndex = -1), chapters(bodyA))
        assertEquals(true, outcome is InsufficientData)
        assertTrue((outcome as InsufficientData).reason.isNotEmpty())
    }

    @Test
    fun `选中原文为空拒入`() {
        // 红点：空原文被当成有效锚参与匹配，类型断言会红。
        val outcome = relocate(anchor(excerpt = ""), chapters(bodyA))
        assertEquals(true, outcome is InsufficientData)
    }

    @Test
    fun `新正文章节列表为空拒入`() {
        // 红点：空拓扑进入匹配给落点，类型断言会红。
        val outcome = relocate(anchor(), chapters())
        assertEquals(true, outcome is InsufficientData)
    }

    @Test
    fun `同一输入两次调用结果一致（确定性）`() {
        // 红点：排序 / 择优含非确定顺序，两次结果不等，相等断言会红。
        val body = "甲松风入耳来乙溪水绕村流松风入耳来丙"
        val first = relocate(anchor(oldOffset = body.indexOf("松风入耳来", 1)), chapters(body))
        val second = relocate(anchor(oldOffset = body.indexOf("松风入耳来", 1)), chapters(body))
        assertEquals(first, second)
    }

    @Test
    fun `上下文长度越界拒入`() {
        // 红点：超长上下文被截断强行使用而非显式拒入，类型断言会红。
        val dirty = anchor(before = "溪".repeat(33))
        val outcome = relocate(dirty, chapters(bodyA))
        assertEquals(true, outcome is InsufficientData)
        assertTrue((outcome as InsufficientData).reason.contains("越界"))
    }

    @Test
    fun `原文短于最短长度拒入`() {
        // 红点：单字片段被当锚参与子串匹配，类型断言会红。
        val outcome = relocate(anchor(excerpt = "松"), chapters(bodyA))
        assertEquals(true, outcome is InsufficientData)
    }

    @Test
    fun `全部章节正文为空拒入`() {
        // 红点：全空正文走到模糊通道误报命中，类型断言会红。
        val outcome = relocate(anchor(), chapters(""))
        assertEquals(true, outcome is InsufficientData)
    }
}
