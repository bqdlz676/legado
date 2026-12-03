package io.legado.app.core.annotate

import io.legado.app.core.annotate.AnchorRelocator.RelocationOutcome.Ambiguous
import io.legado.app.core.annotate.AnchorRelocator.DEFAULT_CONTEXT_LENGTH
import io.legado.app.core.annotate.AnchorRelocator.DEFAULT_MAX_CANDIDATES
import io.legado.app.core.annotate.AnchorRelocator.RelocationOutcome.InsufficientData
import io.legado.app.core.annotate.AnchorRelocator.MAX_CONTEXT_LENGTH
import io.legado.app.core.annotate.AnchorRelocator.OldAnchor
import io.legado.app.core.annotate.AnchorRelocator.RelocationOutcome.Relocated
import io.legado.app.core.annotate.AnchorRelocator.RelocationOutcome
import io.legado.app.core.annotate.AnchorRelocator.RelocationStrategy
import io.legado.app.core.annotate.AnchorRelocator.RevisedChapter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [AnchorRelocator] 回归 pin 契约测试（决策表钉既有行为；纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义，只把 [AnchorRelocator] 既有公开入口的既有分支行为逐条钉死：
 * 每条断言注释标注被 pin 的源码文件与行号；阈值沿用源码当前取值，源码常量无注释处写
 * 「沿用既有实现，不新增口径」。既有 [AnchorRelocatorTest] 已覆盖唯一精确命中、上下文消歧、
 * 单处模糊命中、全失配 Lost、精确候选超上限截断、负章序 / 空原文 / 空章节 / 全空正文 / 上下文超长 /
 * 过短片段等分支；本件只补既有测试未钉的拒绝闸、边界等值、模糊通道并列与截断、常量冻结与确定序。
 *
 * 〔覆盖〕拒绝分支（负偏移 / 上下文取字数非正 / 候选上限非正）、边界值（上下文长度等值上限放行、
 * 片段最短长度等值放行）、上限触顶（模糊候选超上限截断）、等势并列（模糊双命中置信度并列）、
 * 幂等确定序（候选三级排序）、冻结常量。
 */
class AnchorRelocatorPinContractTest {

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

    /** 夹具快捷发起重定位；上下文取字数 / 候选上限可覆写，其余走内核缺省。 */
    private fun relocate(
        anchor: OldAnchor,
        chapters: List<RevisedChapter>,
        contextLength: Int = DEFAULT_CONTEXT_LENGTH,
        maxCandidates: Int = DEFAULT_MAX_CANDIDATES,
    ): RelocationOutcome = AnchorRelocator.relocate(
        anchor = anchor,
        newChapters = chapters,
        contextLength = contextLength,
        maxCandidates = maxCandidates,
    )

    // ---- 拒绝分支 ----

    /** 旧偏移为负：与负章序同闸拒入，落 InsufficientData，不进匹配通道。 */
    @Test
    fun pin_negativeOldOffset_insufficientData() {
        // AnchorRelocator.kt:204-208 chapterIndex < 0 || oldOffset < 0 → InsufficientData
        val outcome = relocate(anchor(oldOffset = -1), chapters(bodyA))
        val rejected = outcome as InsufficientData
        assertTrue(rejected.reason.contains("负值"))
    }

    /** 上下文取字数 ≤ 0：指纹通道不可用，落拒入分支，不猜默认长度。 */
    @Test
    fun pin_contextLengthNonPositive_insufficientData() {
        // AnchorRelocator.kt:231-233 contextLength <= 0 → InsufficientData
        val outcome = relocate(anchor(), chapters(bodyA), contextLength = 0)
        val rejected = outcome as InsufficientData
        assertTrue(rejected.reason.contains("上下文"))
    }

    /** 候选上报上限 ≤ 0：歧义分支不可用，落拒入分支，不把上限压成缺省值。 */
    @Test
    fun pin_maxCandidatesNonPositive_insufficientData() {
        // AnchorRelocator.kt:234-236 maxCandidates <= 0 → InsufficientData
        val outcome = relocate(anchor(), chapters(bodyA), maxCandidates = 0)
        val rejected = outcome as InsufficientData
        assertTrue(rejected.reason.contains("上限"))
    }

    // ---- 边界值 ----

    /** 上下文长度等值上限：仅 > MAX_CONTEXT_LENGTH 才拒入，等值 32 字放行参与匹配。 */
    @Test
    fun pin_contextAtMaxBoundary_accepted() {
        // AnchorRelocator.kt:217-224 上下文长度 > MAX_CONTEXT_LENGTH 才拒入，等值不触发
        // AnchorRelocator.kt:30 MAX_CONTEXT_LENGTH = 32（沿用既有实现，不新增口径）
        val outcome = relocate(anchor(before = "溪".repeat(MAX_CONTEXT_LENGTH)), chapters(bodyA))
        val relocated = outcome as Relocated
        assertEquals(RelocationStrategy.ExactExcerpt, relocated.strategy)
        assertEquals(10, relocated.anchor.start)
    }

    /** 片段长度等值最短有效长度：仅 < EXCERPT_MIN_LENGTH 拒入，等值 2 字可独立参与子串匹配。 */
    @Test
    fun pin_twoCharExcerpt_minLengthAccepted() {
        // AnchorRelocator.kt:36 EXCERPT_MIN_LENGTH = 2（沿用既有实现，不新增口径）
        // AnchorRelocator.kt:212-216 excerpt.length < 2 才拒入，等值 2 放行
        val outcome = relocate(anchor(excerpt = "松风"), chapters(bodyA))
        val relocated = outcome as Relocated
        assertEquals(RelocationStrategy.ExactExcerpt, relocated.strategy)
        assertEquals(10, relocated.anchor.start)
        assertEquals(12, relocated.anchor.end)
    }

    // ---- 上限触顶 / 等势并列（模糊通道） ----

    /** 模糊候选超上限：截断上报歧义，候选数压到上限内，不撑爆上层列表。 */
    @Test
    fun pin_fuzzyHitsOverLimit_truncatedAmbiguous() {
        // AnchorRelocator.kt:428-435 模糊候选数 > maxCandidates → 截断前 N 条落 Ambiguous
        val chapters = chapters("甲松风入眼来乙", "丙松风入眼来丁")
        val outcome = relocate(anchor(before = "", after = ""), chapters, maxCandidates = 1)
        val ambiguous = outcome as Ambiguous
        assertEquals(1, ambiguous.candidates.size)
        assertTrue(ambiguous.reason.contains("超上限"))
    }

    /** 模糊双命中置信度等势并列：分差小于并列阈，落歧义交人工核对，内核不替选。 */
    @Test
    fun pin_fuzzyTieEqualConfidence_ambiguous() {
        // AnchorRelocator.kt:442-448 top.score - second.score < AMBIGUITY_SCORE_GAP → Ambiguous
        // AnchorRelocator.kt:60 AMBIGUITY_SCORE_GAP = 0.05（沿用既有实现，不新增口径）
        val chapters = chapters("甲松风入眼来乙", "丙松风入眼来丁")
        val outcome = relocate(anchor(before = "", after = ""), chapters)
        val ambiguous = outcome as Ambiguous
        assertEquals(2, ambiguous.candidates.size)
        assertTrue(ambiguous.reason.contains("并列"))
    }

    // ---- 幂等 / 确定序 ----

    /** 候选三级排序确定：得分降序 → 章序升序 → 起点升序；同输入两次次序不漂移。 */
    @Test
    fun pin_deterministicTiebreakOrder() {
        // AnchorRelocator.kt:473-477 CANDIDATE_ORDER：得分降序 → 章序升序 → 起点升序
        val body = "松风入耳来·松风入耳来·松风入耳来"
        val first = relocate(anchor(before = "", after = "", oldOffset = 40), chapters(body))
        val second = relocate(anchor(before = "", after = "", oldOffset = 40), chapters(body))
        assertEquals(first, second)
        val ambiguous = first as Ambiguous
        val starts = ambiguous.candidates.map { it.spot.start }
        assertEquals(starts, starts.sorted())
    }

    // ---- 冻结常量 ----

    /** 三项公开缺省阈值沿用既有实现，钉当前取值防漂移。 */
    @Test
    fun pin_frozenConstants() {
        // AnchorRelocator.kt:27 DEFAULT_CONTEXT_LENGTH = 8（沿用既有实现，不新增口径）
        assertEquals(8, DEFAULT_CONTEXT_LENGTH)
        // AnchorRelocator.kt:30 MAX_CONTEXT_LENGTH = 32（沿用既有实现，不新增口径）
        assertEquals(32, MAX_CONTEXT_LENGTH)
        // AnchorRelocator.kt:33 DEFAULT_MAX_CANDIDATES = 16（沿用既有实现，不新增口径）
        assertEquals(16, DEFAULT_MAX_CANDIDATES)
    }
}
