package io.legado.app.core.annotate

import io.legado.app.core.annotate.AnnotationValidity.AnchorRef
import io.legado.app.core.annotate.AnnotationValidity.AnchorSpot
import io.legado.app.core.annotate.AnnotationValidity.DEFAULT_EDIT_DISTANCE_THRESHOLD
import io.legado.app.core.annotate.AnnotationValidity.DEFAULT_MAX_CANDIDATES
import io.legado.app.core.annotate.AnnotationValidity.RevisedChapter
import io.legado.app.core.annotate.AnnotationValidity.ValidityVerdict.Ambiguous
import io.legado.app.core.annotate.AnnotationValidity.ValidityVerdict.Moved
import io.legado.app.core.annotate.AnnotationValidity.ValidityVerdict.Orphaned
import io.legado.app.core.annotate.AnnotationValidity.ValidityVerdict.Reanchored
import io.legado.app.core.annotate.AnnotationValidity.ValidityVerdict.Rejected
import io.legado.app.core.annotate.AnnotationValidity.ValidityVerdict.Valid
import io.legado.app.core.annotate.AnnotationValidity.ValidityVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [AnnotationValidity] 批注随正文修订的有效性判定单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：原样有效、微改阈内重锚并记幅度、整段删除失效保留原文、
 * 跨章移动、同章多解就近、等距并列歧义、阈边界、空锚文本 / 空正文 / 阈 0 / 上限 0 /
 * 章数不匹配拒入、候选超上限截断、同输入确定性。每条用例标注「改坏哪条生产规则会
 * 让它红」。
 */
class AnnotationValidityTest {

    /** 夹具正文：锚文本「松风入耳来」位于 [10, 15)，前接「溪水绕村流」、后接「暮色满山头」。 */
    private val bodyA = "山行见远路溪水绕村流松风入耳来暮色满山头"

    /** 夹具快捷构造章节列表；序号按下标 0 起始生成。 */
    private fun chapters(vararg bodies: String): List<RevisedChapter> =
        bodies.mapIndexed { index, body -> RevisedChapter(chapterIndex = index, body = body) }

    /** 夹具快捷构造旧锚点；章序 / 偏移 / 锚文本可覆写，其余走常用值。 */
    private fun ref(
        chapterIndex: Int = 0,
        offset: Int = 10,
        excerpt: String = "松风入耳来",
    ): AnchorRef = AnchorRef(chapterIndex = chapterIndex, oldOffset = offset, excerpt = excerpt)

    /** 夹具快捷发起判定；采纳阈 / 候选上限可覆写，其余走内核缺省。 */
    private fun assess(
        anchor: AnchorRef,
        chapters: List<RevisedChapter>,
        threshold: Int = DEFAULT_EDIT_DISTANCE_THRESHOLD,
        maxCandidates: Int = DEFAULT_MAX_CANDIDATES,
    ): ValidityVerdict = AnnotationValidity.assess(
        anchor = anchor,
        newChapters = chapters,
        editDistanceThreshold = threshold,
        maxCandidates = maxCandidates,
    )

    @Test
    fun `原文未变时锚文本原样存在判有效`() {
        // 红点：原样命中被错放到重锚 / 移动，或落点区间取错，类型与区间断言会红。
        val outcome = assess(ref(), chapters(bodyA))
        val valid = outcome as Valid
        assertEquals(AnchorSpot(chapterIndex = 0, start = 10, end = 15), valid.anchor)
    }

    @Test
    fun `单字微改在采纳阈内自动重锚`() {
        // 红点：微改被判成失效，或近似窗口落点取错，类型 / 落点断言会红。
        val revised = "山行见远路溪水绕村流松风入眼来暮色满山头"
        val outcome = assess(ref(), chapters(revised))
        val reanchored = outcome as Reanchored
        assertEquals(AnchorSpot(chapterIndex = 0, start = 10, end = 15), reanchored.anchor)
    }

    @Test
    fun `重锚结果随附改动幅度`() {
        // 红点：改动幅度漏记 / 记成 0 / 记成距离以外的值，drift 断言会红。
        val revised = "山行见远路溪水绕村流松风目夜来暮色满山头"
        val outcome = assess(ref(), chapters(revised))
        val reanchored = outcome as Reanchored
        assertEquals(2, reanchored.drift)
        assertEquals(AnchorSpot(chapterIndex = 0, start = 10, end = 15), reanchored.anchor)
    }

    @Test
    fun `整段删除后判失效并保留原文备查`() {
        // 红点：已删片段仍给落点，或失效分支丢掉旧锚点原值，类型 / 原值 / 原因断言会红。
        val revised = "山石田河海云天星月照长林清泉白石岗"
        val anchor = ref()
        val outcome = assess(anchor, chapters(revised))
        val orphaned = outcome as Orphaned
        assertEquals(anchor, orphaned.anchor)
        assertTrue(orphaned.reason.contains("松风入耳来"))
        assertTrue(orphaned.reason.contains("原值保留备查"))
    }

    @Test
    fun `锚文本被搬到别章判跨章移动`() {
        // 红点：跨章命中被判成有效 / 重锚，或旧章序号未随结果上报，类型 / 章序 / 来源章断言会红。
        val unrelated = "山石田河海云天星月照长林"
        val outcome = assess(ref(chapterIndex = 0), chapters(unrelated, bodyA))
        val moved = outcome as Moved
        assertEquals(AnchorSpot(chapterIndex = 1, start = 10, end = 15), moved.anchor)
        assertEquals(0, moved.fromChapter)
    }

    @Test
    fun `同章多处同文按旧位置就近取`() {
        // 红点：就近取成首现而非离旧偏移更近者，落点 start 断言会红。
        val repeated = "松风入耳来溪溪溪溪溪松风入耳来"
        val outcome = assess(ref(offset = 12), chapters(repeated))
        val valid = outcome as Valid
        assertEquals(AnchorSpot(chapterIndex = 0, start = 10, end = 15), valid.anchor)
    }

    @Test
    fun `同章两处等距并列标歧义并保留候选`() {
        // 红点：等距并列被猜成某一处落点，或候选清单丢失，类型 / 候选数断言会红。
        val repeated = "松风入耳来溪溪溪溪溪松风入耳来"
        val outcome = assess(ref(offset = 5), chapters(repeated))
        val ambiguous = outcome as Ambiguous
        assertEquals(2, ambiguous.candidates.size)
        assertTrue(ambiguous.reason.contains("等距并列"))
    }

    @Test
    fun `编辑距离恰为阈值边界内采纳重锚`() {
        // 红点：边界 inclusive 口径被改成严格小于，距离恰等于阈的用例被错判失效。
        val revised = "山行见远路溪水绕村流松风目夜来暮色满山头"
        val outcome = assess(ref(), chapters(revised), threshold = 2)
        val reanchored = outcome as Reanchored
        assertEquals(2, reanchored.drift)
    }

    @Test
    fun `编辑距离超出阈值边界判失效`() {
        // 红点：边界外样本被抬进重锚，类型断言会红。
        val revised = "山行见远路溪水绕村流松风目夜来暮色满山头"
        val outcome = assess(ref(), chapters(revised), threshold = 1)
        assertEquals(true, outcome is Orphaned)
    }

    @Test
    fun `锚文本为空拒入`() {
        // 红点：空锚文本被放进匹配分支给出落点，类型 / 原因断言会红。
        val outcome = assess(ref(excerpt = ""), chapters(bodyA))
        val rejected = outcome as Rejected
        assertTrue(rejected.reason.contains("锚文本为空"))
    }

    @Test
    fun `新正文章节列表为空拒入`() {
        // 红点：空拓扑被静默兜底成失效 / 有效，类型断言会红。
        val outcome = assess(ref(), chapters())
        val rejected = outcome as Rejected
        assertTrue(rejected.reason.contains("章节列表为空"))
    }

    @Test
    fun `新正文全部章节为空拒入`() {
        // 红点：全空正文被当成整段删除失效，类型断言会红（数据不足与失效分属两态）。
        val outcome = assess(ref(), chapters(""))
        val rejected = outcome as Rejected
        assertTrue(rejected.reason.contains("正文为空"))
    }

    @Test
    fun `编辑距离采纳阈为 0 拒入`() {
        // 红点：阈 0 被静默改成缺省值进入匹配，类型断言会红。
        val outcome = assess(ref(), chapters(bodyA), threshold = 0)
        val rejected = outcome as Rejected
        assertTrue(rejected.reason.contains("采纳阈 0 ≤ 0"))
    }

    @Test
    fun `候选数超上限截断上报并标歧义`() {
        // 红点：超上限仍全量列候选，或被就近消歧成单点，候选数 / 原因断言会红。
        val repeated = "松风入耳来溪溪溪溪溪松风入耳来溪溪溪溪溪松风入耳来"
        val outcome = assess(ref(offset = 10), chapters(repeated), maxCandidates = 2)
        val ambiguous = outcome as Ambiguous
        assertEquals(2, ambiguous.candidates.size)
        assertTrue(ambiguous.reason.contains("超上限"))
    }

    @Test
    fun `同输入两次判定结果确定性一致`() {
        // 红点：消歧排序 / 并列判定依赖遍历顺序而抖动，两次结果相等性断言会红。
        val repeated = "松风入耳来溪溪溪溪溪松风入耳来"
        val first = assess(ref(offset = 5), chapters(repeated))
        val second = assess(ref(offset = 5), chapters(repeated))
        assertEquals(first, second)
    }

    @Test
    fun `旧章序号越界章数不匹配拒入`() {
        // 红点：越界章序被静默夹取到最近章，类型 / 原因断言会红。
        val unrelated = "山石田河海云天星月照长林"
        val outcome = assess(ref(chapterIndex = 5), chapters(unrelated, bodyA))
        val rejected = outcome as Rejected
        assertTrue(rejected.reason.contains("章数不匹配"))
    }

    @Test
    fun `跨章两处等距并列标歧义`() {
        // 红点：跨章并列被猜成距离靠前章，类型 / 候选数断言会红。
        val unrelated = "山石田河海云天星月照长林"
        val outcome = assess(
            anchor = ref(chapterIndex = 2, offset = 0),
            chapters(unrelated, bodyA, unrelated, bodyA),
        )
        val ambiguous = outcome as Ambiguous
        assertEquals(2, ambiguous.candidates.size)
        assertTrue(ambiguous.reason.contains("跨章"))
    }
}
