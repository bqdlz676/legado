package io.legado.app.help.artifact

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 引文出处层级判定纯 JVM 验收（只用 org.junit + java.*，不依赖 Android / Compose / 资源）。
 *
 * 覆盖五态：Verified 全文命中与片段命中；Variant 异文逐字列出；Ambiguous 多版本冲突与
 * 多出处并列；NotFound 未命中 / 异文超阈值 / 卷次不符；InsufficientData 引文空 / 过短 /
 * 候选全空 / 版本标识缺失。另含确定性（入参顺序无关）与命中区间不越界两条不变式。
 * 既有 [ArtifactCitationCheck] 契约只读参考，本测试不改既有文件。
 */
class QuotationProvenanceTest {

    /**
     * JUnit 4.13.2 的 [org.junit.Assert] 未提供 assertInstanceOf；本私有封装保持「类型断言 + 回传实例」
     * 语义，等价 JUnit5 `Assertions.assertInstanceOf`；调用点签名与原写法一致。
     */
    private fun <T> assertInstanceOf(expected: Class<T>, actual: Any?): T {
        org.junit.Assert.assertTrue(expected.isInstance(actual))
        @Suppress("UNCHECKED_CAST")
        return actual as T
    }

    private fun source(
        book: String,
        volume: String,
        chapter: String,
        edition: String,
        text: String,
        location: String,
    ) = ProvenanceSource(
        bookTitle = book,
        volume = volume,
        chapter = chapter,
        edition = edition,
        registeredText = text,
        location = location,
    )

    private fun query(quote: String, book: String, volume: String = "", chapter: String = "") =
        ProvenanceQuery(quote = quote, bookTitle = book, volume = volume, chapter = chapter)

    @Test
    fun `全文逐字命中走Verified且区间覆盖整条原文`() {
        val candidates = listOf(
            source("《诗经》", "周南", "关雎", "毛诗正义本", "关关雎鸠在河之洲", "诗经·周南·关雎"),
        )

        val result = ProvenanceChecker.check(
            query("关关雎鸠在河之洲", "《诗经》", "周南", "关雎"),
            candidates,
        )

        assertInstanceOf(QuotationProvenance.Verified::class.java, result)
        val verified = result as QuotationProvenance.Verified
        assertEquals("诗经·周南·关雎", verified.source.location)
        assertEquals(0, verified.matchedSpan.start)
        assertEquals("关关雎鸠在河之洲".length, verified.matchedSpan.endExclusive)
    }

    @Test
    fun `关键片段命中走Verified且区间落在子串位置`() {
        val candidates = listOf(
            source(
                book = "《诗经》",
                volume = "秦风",
                chapter = "蒹葭",
                edition = "毛诗正义本",
                text = "蒹葭苍苍白露为霜所谓伊人在水一方",
                location = "诗经·秦风·蒹葭",
            ),
        )

        val result = ProvenanceChecker.check(
            query("白露为霜", "《诗经》", "秦风", "蒹葭"),
            candidates,
        )

        assertInstanceOf(QuotationProvenance.Verified::class.java, result)
        val verified = result as QuotationProvenance.Verified
        assertEquals(4, verified.matchedSpan.start)
        assertEquals(8, verified.matchedSpan.endExclusive)
    }

    @Test
    fun `同书异版本异文走Variant并逐字列出不同字与位置`() {
        val candidates = listOf(
            source("《论语》", "卷一", "学而", "皇侃义疏本", "学而时习之不亦悦乎", "论语·学而"),
        )

        val result = ProvenanceChecker.check(
            query("学而时习之不亦说乎", "《论语》", "卷一", "学而"),
            candidates,
        )

        assertInstanceOf(QuotationProvenance.Variant::class.java, result)
        val variant = result as QuotationProvenance.Variant
        assertEquals(1, variant.diffs.size)
        val diff = variant.diffs.first()
        assertEquals(7, diff.position)
        assertEquals('说', diff.quoteChar)
        assertEquals('悦', diff.sourceChar)
    }

    @Test
    fun `异文字级差异超阈值降为NotFound`() {
        val candidates = listOf(
            source("《千字文》", "卷一", "开篇", "传世刻本", "天地玄红宇庙洪仓", "千字文·开篇"),
        )

        val result = ProvenanceChecker.check(
            query("天地玄黄宇宙洪荒", "《千字文》", "卷一", "开篇"),
            candidates,
        )

        assertInstanceOf(QuotationProvenance.NotFound::class.java, result)
        assertEquals("天地玄黄宇宙洪荒", (result as QuotationProvenance.NotFound).quote)
    }

    @Test
    fun `多版本冲突两版本文本均命中走Ambiguous并列两候选`() {
        val candidates = listOf(
            source("《史记》", "卷七", "项羽本纪", "中华书局点校本", "力拔山兮气盖世", "史记·卷七·甲本"),
            source("《史记》", "卷七", "项羽本纪", "四库全书本", "力拔山兮气盖世", "史记·卷七·乙本"),
        )

        val result = ProvenanceChecker.check(
            query("力拔山兮气盖世", "《史记》", "卷七", "项羽本纪"),
            candidates,
        )

        assertInstanceOf(QuotationProvenance.Ambiguous::class.java, result)
        val ambiguous = result as QuotationProvenance.Ambiguous
        assertEquals(2, ambiguous.candidates.size)
        assertTrue(ambiguous.candidates.any { it.edition == "中华书局点校本" })
        assertTrue(ambiguous.candidates.any { it.edition == "四库全书本" })
    }

    @Test
    fun `多出处歧义两篇均命中走Ambiguous并列`() {
        val candidates = listOf(
            source("《史记》", "卷七", "项羽本纪", "中华书局点校本", "大风起兮云飞扬", "史记·卷七"),
            source("《史记》", "卷八", "高祖本纪", "中华书局点校本", "大风起兮云飞扬", "史记·卷八"),
        )

        // 查询侧不约束篇名：两篇同文并存，并列交上层裁决，不静默择首条。
        val result = ProvenanceChecker.check(
            query("大风起兮云飞扬", "《史记》"),
            candidates,
        )

        assertInstanceOf(QuotationProvenance.Ambiguous::class.java, result)
        assertEquals(2, (result as QuotationProvenance.Ambiguous).candidates.size)
    }

    @Test
    fun `引文为空走InsufficientData并带回原始引文与候选`() {
        val candidates = listOf(
            source("《诗经》", "周南", "关雎", "毛诗正义本", "关关雎鸠在河之洲", "loc-01"),
        )

        val result = ProvenanceChecker.check(query("  ", "《诗经》", "周南", "关雎"), candidates)

        assertInstanceOf(QuotationProvenance.InsufficientData::class.java, result)
        val insufficient = result as QuotationProvenance.InsufficientData
        assertTrue(insufficient.reason.contains("引文为空"))
        assertEquals("  ", insufficient.quote)
        assertEquals(1, insufficient.candidates.size)
    }

    @Test
    fun `引文过短不足四字走InsufficientData`() {
        val candidates = listOf(
            source("《诗经》", "周南", "关雎", "毛诗正义本", "关关雎鸠在河之洲", "loc-01"),
        )

        val result = ProvenanceChecker.check(query("关关", "《诗经》", "周南", "关雎"), candidates)

        assertInstanceOf(QuotationProvenance.InsufficientData::class.java, result)
        assertTrue((result as QuotationProvenance.InsufficientData).reason.contains("不足"))
    }

    @Test
    fun `候选出处全空走InsufficientData而非NotFound`() {
        val result = ProvenanceChecker.check(query("关关雎鸠在河之洲", "《诗经》"), emptyList())

        assertInstanceOf(QuotationProvenance.InsufficientData::class.java, result)
        val insufficient = result as QuotationProvenance.InsufficientData
        assertTrue(insufficient.reason.contains("候选出处列表为空"))
        assertTrue(insufficient.candidates.isEmpty())
    }

    @Test
    fun `版本标识全缺走InsufficientData`() {
        val candidates = listOf(
            source("《诗经》", "周南", "关雎", "", "关关雎鸠在河之洲", "loc-01"),
            source("《诗经》", "周南", "桃夭", "   ", "桃之夭夭灼灼其华", "loc-02"),
        )

        val result = ProvenanceChecker.check(query("关关雎鸠在河之洲", "《诗经》", "周南", "关雎"), candidates)

        assertInstanceOf(QuotationProvenance.InsufficientData::class.java, result)
        assertTrue((result as QuotationProvenance.InsufficientData).reason.contains("版本标识"))
    }

    @Test
    fun `卷次不符走NotFound不按邻近卷次放宽`() {
        val candidates = listOf(
            source("《史记》", "卷二", "项羽本纪", "中华书局点校本", "力拔山兮气盖世", "史记·卷二"),
        )

        val result = ProvenanceChecker.check(
            query("力拔山兮气盖世", "《史记》", "卷一", "项羽本纪"),
            candidates,
        )

        assertInstanceOf(QuotationProvenance.NotFound::class.java, result)
    }

    @Test
    fun `两次校验结果确定性相等与入参顺序无关`() {
        val candidates = listOf(
            source("《论语》", "卷一", "学而", "皇侃义疏本", "学而时习之不亦说乎", "论语·学而·甲"),
            source("《论语》", "卷一", "为政", "朱子集注本", "学而时习之不亦说乎", "论语·为政·乙"),
        )
        val q = query("学而时习之不亦说乎", "《论语》")

        val first = ProvenanceChecker.check(q, candidates)
        val second = ProvenanceChecker.check(q, candidates.reversed())

        assertEquals(first, second)
        assertInstanceOf(QuotationProvenance.Ambiguous::class.java, second)
    }

    @Test
    fun `命中区间不越界归一原文首尾`() {
        val source = source(
            book = "《诗经》",
            volume = "小雅",
            chapter = "鹿鸣",
            edition = "毛诗正义本",
            text = "呦呦鹿鸣食野之苹我有嘉宾鼓瑟吹笙",
            location = "诗经·小雅·鹿鸣",
        )

        val exact = ProvenanceChecker.check(query("呦呦鹿鸣食野之苹我有嘉宾鼓瑟吹笙", "《诗经》", "小雅", "鹿鸣"), listOf(source))
        val exactSpan = (exact as QuotationProvenance.Verified).matchedSpan
        assertTrue(exactSpan.start >= 0)
        assertTrue(exactSpan.endExclusive <= source.registeredText.length)

        val fragment = ProvenanceChecker.check(query("食野之苹", "《诗经》", "小雅", "鹿鸣"), listOf(source))
        val fragmentSpan = (fragment as QuotationProvenance.Verified).matchedSpan
        assertTrue(fragmentSpan.start >= 0)
        assertTrue(fragmentSpan.endExclusive <= source.registeredText.length)
        assertTrue(fragmentSpan.start < fragmentSpan.endExclusive)
    }

    @Test
    fun `同书异版本两个异文候选均在阈值内走Ambiguous并列`() {
        val candidates = listOf(
            source("《楚辞》", "卷一", "离骚", "洪兴祖补注本", "路曼曼其修远兮吾将上下而求索", "楚辞·甲"),
            source("《楚辞》", "卷一", "离骚", "四库全书本", "路漫漫其修远兮吾将上下而求所", "楚辞·乙"),
        )

        val result = ProvenanceChecker.check(
            query("路漫漫其修远兮吾将上下而求索", "《楚辞》", "卷一", "离骚"),
            candidates,
        )

        assertInstanceOf(QuotationProvenance.Ambiguous::class.java, result)
        assertEquals(2, (result as QuotationProvenance.Ambiguous).candidates.size)
    }
}
