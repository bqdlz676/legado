package io.legado.app.core.annotate

import io.legado.app.core.annotate.AnchorDriftState.DriftState.Aligned
import io.legado.app.core.annotate.AnchorDriftState.DriftAnchor
import io.legado.app.core.annotate.AnchorDriftState.RejectReason
import io.legado.app.core.annotate.AnchorDriftState.RejectReason.DriftOverThreshold
import io.legado.app.core.annotate.AnchorDriftState.RejectReason.NoOverlap
import io.legado.app.core.annotate.AnchorDriftState.RejectReason.OffsetNegative
import io.legado.app.core.annotate.AnchorDriftState.RejectReason.OffsetOutOfBounds
import io.legado.app.core.annotate.AnchorDriftState.RejectReason.RangeInverted
import io.legado.app.core.annotate.AnchorDriftState.RejectReason.TextEmpty
import io.legado.app.core.annotate.AnchorDriftState.DriftState.Rejected
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [AnchorDriftCorrector] 锚点漂移判定单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：原位 / 右移 / 左移漂移量、阈值含阈放行、修正区间长度、确定性、
 * 六类拒绝态（偏移为负、越出新文本长度、无交集、漂移超阈、文本为空、区间倒挂）、片段多次出现
 * 取首现；每条用例标注「改坏哪条生产规则会让它红」。
 */
class AnchorDriftCorrectorTest {

    private val excerpt: String = "批注原文片段"

    /** 夹具快捷构造旧锚点；默认 [3, 9)，便于逐条覆盖相对位置。 */
    private fun anchor(
        oldStart: Int = 3,
        oldEnd: Int = 9,
        excerpt: String = this.excerpt,
    ): DriftAnchor = DriftAnchor(oldStart = oldStart, oldEnd = oldEnd, excerpt = excerpt)

    /** 片段原位：[3, 9)，正文长 11。 */
    private val bodyInPlace: String = "甲乙丙批注原文片段丁戊"

    @Test
    fun `原位命中漂移为零`() {
        // 红点：定位起点算错或漂移量未按新减旧，drift / corrected 断言会红。
        val state = AnchorDriftCorrector.evaluate(anchor(), bodyInPlace)
        val aligned = state as Aligned
        assertEquals(0, aligned.drift)
        assertEquals(3, aligned.corrected.start)
        assertEquals(9, aligned.corrected.end)
    }

    @Test
    fun `前文增字片段右移漂移为正`() {
        // 红点：右移方向取反或增量漏加，drift / 新起点断言会红。
        val state = AnchorDriftCorrector.evaluate(anchor(), "甲乙丙丁戊己批注原文片段庚辛")
        val aligned = state as Aligned
        assertEquals(3, aligned.drift)
        assertEquals(6, aligned.corrected.start)
        assertEquals(12, aligned.corrected.end)
    }

    @Test
    fun `前文删字片段左移漂移为负`() {
        // 红点：左移未记负号或止端未随片段长度落位，drift 断言会红。
        val state = AnchorDriftCorrector.evaluate(anchor(oldStart = 6, oldEnd = 12), "甲乙批注原文片段丙丁")
        val aligned = state as Aligned
        assertEquals(-4, aligned.drift)
        assertEquals(2, aligned.corrected.start)
        assertEquals(8, aligned.corrected.end)
    }

    @Test
    fun `漂移恰等于阈值含阈放行`() {
        // 红点：阈值边界误判为越阈（含 / 不含写反），本应 Aligned 却落拒绝态会红。
        val state = AnchorDriftCorrector.evaluate(anchor(oldStart = 0, oldEnd = 6), "一二三四五六批注原文片段")
        val aligned = state as Aligned
        assertEquals(AnchorDriftState.DRIFT_TOLERANCE, aligned.drift)
    }

    @Test
    fun `修正区间长度与片段一致`() {
        // 红点：修正止端未按片段长度落位，区间长度断言会红。
        val state = AnchorDriftCorrector.evaluate(anchor(), bodyInPlace)
        val aligned = state as Aligned
        assertEquals(excerpt.length, aligned.corrected.end - aligned.corrected.start)
    }

    @Test
    fun `同输入两次判定结果一致`() {
        // 红点：判定内部依赖可变状态或遍历序不确定，两次结果比对会红。
        val first = AnchorDriftCorrector.evaluate(anchor(), bodyInPlace)
        val second = AnchorDriftCorrector.evaluate(anchor(), bodyInPlace)
        assertEquals(first::class, second::class)
        assertEquals((first as Aligned).drift, (second as Aligned).drift)
    }

    @Test
    fun `起点为负拒绝 OffsetNegative`() {
        // 红点：负坐标未被闸住而进入定位分支，类型断言会红。
        val state = AnchorDriftCorrector.evaluate(anchor(oldStart = -1, oldEnd = 4), bodyInPlace)
        val rejected = state as Rejected
        assertEquals(OffsetNegative, rejected.reason)
    }

    @Test
    fun `止点为负拒绝 OffsetNegative`() {
        // 红点：只校起点漏掉止点负值，类型断言会红。
        val state = AnchorDriftCorrector.evaluate(anchor(oldStart = 0, oldEnd = -1), bodyInPlace)
        val rejected = state as Rejected
        assertEquals(OffsetNegative, rejected.reason)
    }

    @Test
    fun `起点越出新正文长度拒绝 OffsetOutOfBounds`() {
        // 红点：坐标越界未拦截而落到片段定位，类型断言会红。
        val state = AnchorDriftCorrector.evaluate(anchor(oldStart = 50, oldEnd = 55), bodyInPlace)
        val rejected = state as Rejected
        assertEquals(OffsetOutOfBounds, rejected.reason)
    }

    @Test
    fun `止点越出新正文长度拒绝 OffsetOutOfBounds`() {
        // 红点：只校起点漏掉止点越界，类型断言会红。
        val state = AnchorDriftCorrector.evaluate(anchor(oldEnd = 50), bodyInPlace)
        val rejected = state as Rejected
        assertEquals(OffsetOutOfBounds, rejected.reason)
    }

    @Test
    fun `片段未命中新正文拒绝 NoOverlap`() {
        // 红点：未命中被静默兜底到旧坐标，类型断言会红。
        val state = AnchorDriftCorrector.evaluate(
            anchor(excerpt = "不存在片段"),
            "甲乙丙丁戊己庚辛壬癸",
        )
        val rejected = state as Rejected
        assertEquals(NoOverlap, rejected.reason)
    }

    @Test
    fun `片段为空拒绝 NoOverlap`() {
        // 红点：空片段被当作零长锚点放行，类型断言会红。
        val state = AnchorDriftCorrector.evaluate(anchor(excerpt = ""), bodyInPlace)
        val rejected = state as Rejected
        assertEquals(NoOverlap, rejected.reason)
    }

    @Test
    fun `旧区间整体落在文本之后拒绝 NoOverlap`() {
        // 红点：区间与文本无交集仍进入定位分支，类型断言会红。
        val state = AnchorDriftCorrector.evaluate(anchor(oldStart = 11, oldEnd = 11), bodyInPlace)
        val rejected = state as Rejected
        assertEquals(NoOverlap, rejected.reason)
    }

    @Test
    fun `右移超阈值拒绝 DriftOverThreshold`() {
        // 红点：超阈仍出修正区间，类型断言会红。
        val state = AnchorDriftCorrector.evaluate(anchor(oldStart = 0, oldEnd = 6), "一二三四五六七批注原文片段")
        val rejected = state as Rejected
        assertEquals(DriftOverThreshold, rejected.reason)
    }

    @Test
    fun `左移超阈值拒绝 DriftOverThreshold`() {
        // 红点：负漂移取绝对值比较时漏取负号，超阈左移被误放行，类型断言会红。
        val state = AnchorDriftCorrector.evaluate(anchor(oldStart = 10, oldEnd = 16), "甲乙批注原文片段丙丁")
        val rejected = state as Rejected
        assertEquals(DriftOverThreshold, rejected.reason)
    }

    @Test
    fun `新正文为空拒绝 TextEmpty`() {
        // 红点：空正文未先于坐标闸拦截，类型断言会红。
        val state = AnchorDriftCorrector.evaluate(anchor(), "")
        val rejected = state as Rejected
        assertEquals(TextEmpty, rejected.reason)
    }

    @Test
    fun `旧区间倒挂拒绝 RangeInverted`() {
        // 红点：起点 > 止点未判非法而继续算漂移，类型断言会红。
        val state = AnchorDriftCorrector.evaluate(anchor(oldStart = 15, oldEnd = 10), bodyInPlace)
        val rejected = state as Rejected
        assertEquals(RangeInverted, rejected.reason)
    }

    @Test
    fun `超阈拒绝消息留档原值且不出修正区间`() {
        // 红点：拒绝态静默丢线索或附带半截修正区间，reason / 类型断言会红。
        val state = AnchorDriftCorrector.evaluate(anchor(oldStart = 0, oldEnd = 6), "一二三四五六七批注原文片段")
        assertTrue(state is Rejected)
        val rejected = state as Rejected
        assertEquals(DriftOverThreshold, rejected.reason)
        assertTrue(rejected.message.isNotBlank())
    }

    @Test
    fun `片段多次出现取首现位置`() {
        // 红点：定位取到末现或顺序不确定，新起点断言会红。
        val state = AnchorDriftCorrector.evaluate(anchor(oldStart = 0, oldEnd = 6), "批注原文片段批注原文片段")
        val aligned = state as Aligned
        assertEquals(0, aligned.corrected.start)
        assertEquals(6, aligned.corrected.end)
    }

    @Test
    fun `拒绝六类枚举覆盖本件全部口径`() {
        // 红点：新增拒绝口径漏登记进枚举，集合比对会红。
        val expected = setOf(
            RejectReason.OffsetNegative,
            RejectReason.OffsetOutOfBounds,
            NoOverlap,
            DriftOverThreshold,
            TextEmpty,
            RangeInverted,
        )
        assertEquals(expected, RejectReason.values().toSet())
    }
}
