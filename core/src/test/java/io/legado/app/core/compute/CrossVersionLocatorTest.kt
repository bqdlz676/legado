package io.legado.app.core.compute

import io.legado.app.core.compute.CrossVersionLocator.VersionOutcome.Approximate
import io.legado.app.core.compute.CrossVersionLocator.ChapterSnapshot
import io.legado.app.core.compute.CrossVersionLocator.VersionOutcome.Exact
import io.legado.app.core.compute.CrossVersionLocator.VersionOutcome.Fallback
import io.legado.app.core.compute.CrossVersionLocator.VersionOutcome.InsufficientData
import io.legado.app.core.compute.CrossVersionLocator.OldPosition
import io.legado.app.core.compute.CrossVersionLocator.VersionOutcome.Restart
import io.legado.app.core.compute.CrossVersionLocator.VersionOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [CrossVersionLocator] 跨版本阅读位置换算纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：指纹精确命中、指纹部分命中近似、标题模糊匹配 + 章内比例
 * 换算、章缺失退最近邻、全书无匹配重开、置信度区间、落差计算、新版本空拒绝、旧位置
 * 越界拒绝、指纹长度 0 拒绝、置信阈越界拒绝、标题全空拒绝、同输入确定性。每条用例
 * 标注「改坏哪条生产规则会让它红」。
 */
class CrossVersionLocatorTest {

    /** 夹具快捷构造章快照。 */
    private fun chapter(title: String, text: String): ChapterSnapshot =
        ChapterSnapshot(title = title, text = text)

    /** 夹具快捷发起定位；指纹长度 / 置信阈可覆写，其余走内核默认。 */
    private fun relocate(
        old: List<ChapterSnapshot>,
        new: List<ChapterSnapshot>,
        index: Int,
        offset: Int,
        fingerprintChars: Int = 16,
        threshold: Float = 0.6f,
    ): VersionOutcome = CrossVersionLocator.relocate(
        oldChapters = old,
        newChapters = new,
        oldPosition = OldPosition(chapterIndex = index, offset = offset),
        fingerprintChars = fingerprintChars,
        confidenceThreshold = threshold,
    )

    @Test
    fun `指纹首尾全等时精确命中`() {
        // 红点：精确分支被错放到近似，或折算偏移被改动，类型 / 序号 / 偏移 / 置信度断言会红。
        val text = "甲乙丙丁" + "正".repeat(16) + "庚辛壬癸"
        val old = listOf(chapter("第一章 初入江湖", text))
        val new = listOf(chapter("第一章 初入江湖", text))
        val result = relocate(old, new, index = 0, offset = 8)
        assertTrue(result is Exact)
        val exact = result as Exact
        assertEquals(0, exact.chapterIndex)
        assertEquals(8, exact.offset)
        assertEquals(1f, exact.confidence, 0f)
    }

    @Test
    fun `指纹部分命中给出近似落点`() {
        // 红点：部分命中被抬成精确，或指纹通道分数算成 0 漏进兜底，类型与原因断言会红。
        val oldText = "甲乙丙丁" + "A".repeat(12) + "庚辛壬癸"
        val newText = "甲乙丙丁" + "B".repeat(12) + "子丑寅卯"
        val old = listOf(chapter("第一章 旧题", oldText))
        val new = listOf(chapter("第一章 新题", newText))
        val result = relocate(old, new, index = 0, offset = 6, fingerprintChars = 4, threshold = 0.3f)
        assertTrue(result is Approximate)
        val approx = result as Approximate
        assertEquals(0, approx.chapterIndex)
        assertTrue(approx.reason.contains("指纹"))
    }

    @Test
    fun `标题模糊匹配走章内比例换算`() {
        // 红点：标题通道被跳过掉进兜底，或比例折算用了旧偏移原值，落点序号 / 偏移断言会红。
        val old = listOf(chapter("第一回 灵根育孕源流出", "甲乙".repeat(10)))
        val new = listOf(chapter("第一回 灵根育孕", "丙丁".repeat(20)))
        val result = relocate(old, new, index = 0, offset = 5)
        assertTrue(result is Approximate)
        val approx = result as Approximate
        assertEquals(0, approx.chapterIndex)
        // 旧章长 20、偏移 5（占比 1/4）；新章长 40 → 折算偏移 10。
        assertEquals(10, approx.offset)
        assertTrue(approx.reason.contains("标题"))
    }

    @Test
    fun `精确命中时偏移按新旧章长比例折算`() {
        // 红点：折算被改成原样带偏移，或未按比例缩放，新偏移断言会红。
        val head = "天地玄黄宇宙洪荒"
        val tail = "寒来暑往秋收冬藏"
        val oldText = head + "一".repeat(4) + tail
        val newText = head + "二".repeat(24) + tail
        val old = listOf(chapter("章一", oldText))
        val new = listOf(chapter("章一", newText))
        val result = relocate(old, new, index = 0, offset = 3, fingerprintChars = 8)
        assertTrue(result is Exact)
        val exact = result as Exact
        // 旧章长 20、偏移 3（占比 0.15）；新章长 40 → 折算偏移 6。
        assertEquals(6, exact.offset)
    }

    @Test
    fun `旧章缺失时退最近邻章开头`() {
        // 红点：最近邻选成靠前章（0）而非距离最近的 1，或掉进重开分支，序号断言会红。
        val old = listOf(
            chapter("第一回 远山", "甲".repeat(12)),
            chapter("第二回 长路", "乙".repeat(12)),
            chapter("第三回 远山如黛", "丙".repeat(12)),
        )
        val new = listOf(
            chapter("第二回 近水含烟", "丁".repeat(12)),
            chapter("第三回 近水含烟", "戊".repeat(12)),
        )
        val result = relocate(old, new, index = 2, offset = 1)
        assertTrue(result is Fallback)
        val fallback = result as Fallback
        // 旧章序号 2；新表两章距离分别为 2、1，最近邻为序号 1。
        assertEquals(1, fallback.chapterIndex)
        assertTrue(fallback.reason.contains("最近邻"))
    }

    @Test
    fun `全书无任何线索时退最前章首重开`() {
        // 红点：全零线索被错判成有信号兜底，类型断言会红。
        val old = listOf(chapter("甲", "甲".repeat(12)))
        val new = listOf(chapter("乙", "乙".repeat(12)))
        val result = relocate(old, new, index = 0, offset = 2)
        assertTrue(result is Restart)
    }

    @Test
    fun `置信度取值落在零到一闭区间`() {
        // 红点：置信度算出负值 / 大于 1，或精确命中未给满值，区间断言会红。
        val text = "甲乙丙丁" + "正".repeat(16) + "庚辛壬癸"
        val old = listOf(chapter("章一", text))
        val new = listOf(chapter("章一", text))
        val result = relocate(old, new, index = 0, offset = 8)
        assertTrue(result is Exact)
        val exact = result as Exact
        assertTrue(exact.confidence >= 0f && exact.confidence <= 1f)
        assertEquals(1f, exact.confidence, 0f)
    }

    @Test
    fun `落差为折算偏移与旧偏移的字符距离`() {
        // 红点：落差被记成章序号差或恒定 0，非零落差断言会红。
        val oldText = "甲乙丙丁" + "A".repeat(12) + "庚辛壬癸"
        val newText = "甲乙丙丁" + "B".repeat(22) + "卯辰巳午"
        val old = listOf(chapter("章一", oldText))
        val new = listOf(chapter("章一", newText))
        val result = relocate(old, new, index = 0, offset = 6, fingerprintChars = 4, threshold = 0.3f)
        assertTrue(result is Approximate)
        val approx = result as Approximate
        // 旧章长 20、偏移 6；新章长 30 → 折算偏移 9；落差 |9 - 6| = 3。
        assertEquals(9, approx.offset)
        assertEquals(3, approx.drift)
        assertTrue(approx.drift >= 0)
    }

    @Test
    fun `新版本目录为空时拒绝定位`() {
        // 红点：空新表被静默取章首，类型断言会红。
        val old = listOf(chapter("章一", "甲".repeat(12)))
        val result = relocate(old, emptyList(), index = 0, offset = 1)
        assertTrue(result is InsufficientData)
        assertTrue((result as InsufficientData).reason.contains("新版本目录为空"))
    }

    @Test
    fun `旧章序号越界时拒绝定位`() {
        // 红点：越界序号被夹取成末章，类型 / 原因断言会红。
        val old = listOf(chapter("章一", "甲".repeat(12)))
        val new = listOf(chapter("章一", "乙".repeat(12)))
        val result = relocate(old, new, index = 5, offset = 1)
        assertTrue(result is InsufficientData)
        assertTrue((result as InsufficientData).reason.contains("章序号"))
    }

    @Test
    fun `旧章内偏移越界时拒绝定位`() {
        // 红点：越界偏移被夹取到章末，类型 / 原因断言会红。
        val old = listOf(chapter("章一", "甲乙丙丁戊"))
        val new = listOf(chapter("章一", "己庚辛壬癸"))
        val result = relocate(old, new, index = 0, offset = 5)
        assertTrue(result is InsufficientData)
        assertTrue((result as InsufficientData).reason.contains("偏移"))
    }

    @Test
    fun `指纹长度非正时拒绝定位`() {
        // 红点：n=0 被当成默认长度继续提指纹，类型 / 原因断言会红。
        val old = listOf(chapter("章一", "甲".repeat(12)))
        val new = listOf(chapter("章一", "乙".repeat(12)))
        val result = relocate(old, new, index = 0, offset = 1, fingerprintChars = 0)
        assertTrue(result is InsufficientData)
        assertTrue((result as InsufficientData).reason.contains("指纹长度"))
    }

    @Test
    fun `置信阈越界时拒绝定位`() {
        // 红点：越界阈被夹取后继续匹配，类型断言会红；上限与下限两侧都要拒。
        val old = listOf(chapter("章一", "甲".repeat(12)))
        val new = listOf(chapter("章一", "乙".repeat(12)))
        val over = relocate(old, new, index = 0, offset = 1, threshold = 1.5f)
        assertTrue(over is InsufficientData)
        val under = relocate(old, new, index = 0, offset = 1, threshold = -0.2f)
        assertTrue(under is InsufficientData)
    }

    @Test
    fun `两版本章标题全空时拒绝对齐`() {
        // 红点：标题全空被静默退回序号位置兜底，类型 / 原因断言会红。
        val old = listOf(chapter("", "甲".repeat(12)))
        val new = listOf(chapter("", "乙".repeat(12)))
        val result = relocate(old, new, index = 0, offset = 1)
        assertTrue(result is InsufficientData)
        assertTrue((result as InsufficientData).reason.contains("标题全空"))
    }

    @Test
    fun `同输入两次定位结果一致`() {
        // 红点：内核引入随机序 / 时钟 / 可变状态，两次结果不等，等式断言会红。
        val old = listOf(chapter("第一回 灵根育孕", "甲乙".repeat(10)))
        val new = listOf(chapter("第一回 灵根", "丙丁".repeat(20)))
        val first = relocate(old, new, index = 0, offset = 5)
        val second = relocate(old, new, index = 0, offset = 5)
        assertEquals(first, second)
    }
}
