package io.legado.app.core.meta

import io.legado.app.core.meta.BookMetadataMerger.Confidence
import io.legado.app.core.meta.BookMetadataMerger.Credibility
import io.legado.app.core.meta.BookMetadataMerger.DropReason
import io.legado.app.core.meta.BookMetadataMerger.FieldValue
import io.legado.app.core.meta.BookMetadataMerger.MergeOutcome
import io.legado.app.core.meta.BookMetadataMerger.SourceRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BookMetadataMerger] 多源元数据合并纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：字段级独立择优；候选分 = 可信度权重 × 完整度 × 专项系数；
 * 并列取原序号小者；简介长度加权；作者 / 标签并集保序去重；ISBN 非法校验位降权；出版年
 * 未来 / 古籍 / BC 标记；零来源 / 重复源 / 全空 / 超长 / 十万级规模各落封闭态。参照年固定
 * 2026（生产件不读时钟）。每条用例标注「改坏哪条生产规则会让它红」。
 */
class BookMetadataMergerTest {

    /** 参照公元年：未来年判定基线；本件不读时钟，测试固定传入。 */
    private val referenceYear: Int = 2026

    /** 合法 ISBN-13（校验位 7，参考实现预演模 10 为 0）。 */
    private val validIsbn13: String = "9787111212607"

    /** 合法 ISBN-10（末位 6，参考实现预演模 11 为 0）。 */
    private val validIsbn10: String = "7111212606"

    /** 非法 ISBN-13：末位翻为 8，校验位不合法。 */
    private val invalidIsbn13: String = "9787111212608"

    /** 短简介：30 字，长度系数未达标。 */
    private val shortDesc: String = "春日里桃花开满南山脚下渔夫撒网渡过烟波晚霞染红了半壁"

    /** 长简介：200 字，长度系数封顶 1.0。 */
    private val longDesc: String = "江水流春去欲尽" + "潭影空人心" + "山色有无中".repeat(64)

    /** 构造一条源记录；未列字段默认为未填。 */
    private fun record(
        id: String,
        credibility: Credibility,
        title: String? = null,
        author: String? = null,
        translator: String? = null,
        publisher: String? = null,
        year: String? = null,
        isbn: String? = null,
        pages: String? = null,
        description: String? = null,
        coverUrl: String? = null,
        tags: List<String> = emptyList(),
    ): SourceRecord = SourceRecord(
        sourceId = id,
        credibility = credibility,
        title = title,
        author = author,
        translator = translator,
        publisher = publisher,
        year = year,
        isbn = isbn,
        pages = pages,
        description = description,
        coverUrl = coverUrl,
        tags = tags,
    )

    /** 取成功态元数据；非成功态直接让断言失败，避免空指针掩盖红因。 */
    private fun success(outcome: MergeOutcome) = (outcome as MergeOutcome.Success).metadata

    /** 取已裁决字段胜者；未决态直接失败。 */
    private fun <T> FieldValue<T>.resolved() = (this as FieldValue.Resolved<T>).winner

    @Test
    fun `可信度档位权重 High3 Medium2 Low1`() {
        assertEquals(3, Credibility.High.weight)
        assertEquals(2, Credibility.Medium.weight)
        assertEquals(1, Credibility.Low.weight)
    }

    @Test
    fun `零来源落 EmptyInput 封闭态不抛异常`() {
        // 红点：空列表被当成成功合并出空元数据，本用例状态断言会红。
        val outcome = BookMetadataMerger.merge(emptyList(), referenceYear)
        assertTrue(outcome is MergeOutcome.EmptyInput)
        assertTrue((outcome as MergeOutcome.EmptyInput).reason.isNotBlank())
    }

    @Test
    fun `单来源全字段裁决 胜者回指该源且置信度 High`() {
        // 红点：单候选被压成 Medium/Low，或胜者 sourceId / 序号留痕丢失，本用例断言会红。
        val src = record(
            "solo", Credibility.High,
            title = "红楼梦", author = "曹雪芹", translator = "周汝昌",
            publisher = "人民文学出版社", year = "1950", isbn = validIsbn13,
            pages = "320", description = shortDesc, coverUrl = "https://example.com/a.jpg",
            tags = listOf("古典", "小说"),
        )
        val meta = success(BookMetadataMerger.merge(listOf(src), referenceYear))
        assertEquals("solo", meta.title.resolved().sourceId)
        assertEquals(0, meta.title.resolved().sourceIndex)
        assertEquals(Confidence.High, meta.title.resolved().confidence)
        assertEquals("红楼梦", meta.title.resolved().value)
        assertEquals("周汝昌", meta.translator.resolved().value)
        assertEquals("人民文学出版社", meta.publisher.resolved().value)
        assertEquals(320, meta.pages.resolved().value.pageCount)
        assertTrue(meta.pages.resolved().value.parseable)
        assertEquals("https://example.com/a.jpg", meta.coverUrl.resolved().value)
        assertEquals(2, meta.tags.entries.size)
    }

    @Test
    fun `来源标识重复落 DuplicateSourceId 整批拒绝`() {
        // 红点：重复 id 被静默去重后继续合并，本用例状态与重复清单断言会红。
        val a = record("dup", Credibility.High, title = "甲")
        val b = record("dup", Credibility.Low, title = "乙")
        val outcome = BookMetadataMerger.merge(listOf(a, b), referenceYear)
        assertTrue(outcome is MergeOutcome.DuplicateSourceId)
        val dup = outcome as MergeOutcome.DuplicateSourceId
        assertEquals(listOf("dup"), dup.duplicatedIds)
        assertTrue(dup.reason.isNotBlank())
    }

    @Test
    fun `全字段为空落 Success 各字段未决且多值表为空`() {
        // 红点：空字段被默认值兜底，或空书抛异常；本用例未决态与空表断言会红。
        val src = record("blank", Credibility.Low)
        val meta = success(BookMetadataMerger.merge(listOf(src), referenceYear))
        assertTrue(meta.title is FieldValue.Unresolved)
        assertTrue(meta.year is FieldValue.Unresolved)
        assertTrue(meta.isbn is FieldValue.Unresolved)
        assertTrue(meta.description is FieldValue.Unresolved)
        assertTrue(meta.author.entries.isEmpty())
        assertTrue(meta.tags.entries.isEmpty())
        assertTrue(meta.author.contributors.isEmpty())
    }

    @Test
    fun `书名按可信度字段级裁决 High 源胜出落选留痕`() {
        // 红点：整源级胜出（Low 源带的字段也被抬走），或落选候选不留痕，本用例源与留痕断言会红。
        val a = record("high", Credibility.High, title = "红楼梦")
        val b = record("medium", Credibility.Medium, title = "红楼梦（程乙本）")
        val c = record("low", Credibility.Low, title = "石头记")
        val meta = success(BookMetadataMerger.merge(listOf(a, b, c), referenceYear))
        val winner = meta.title.resolved()
        assertEquals("high", winner.sourceId)
        assertEquals("红楼梦", winner.value)
        assertEquals(2, winner.dropped.size)
        assertEquals("medium", winner.dropped[0].sourceId)
        assertEquals(DropReason.LowerScore, winner.dropped[0].reason)
    }

    @Test
    fun `简介长度加权 长简介中可信源胜短简介高可信源 书名仍归高可信源`() {
        // 红点：简介只比可信度（短简介 High 胜），或字段级串成整源胜出；本用例双源归属断言会红。
        val a = record("high", Credibility.High, title = "红楼梦", description = shortDesc)
        val b = record("medium", Credibility.Medium, title = "红楼梦（程乙本）", description = longDesc)
        val meta = success(BookMetadataMerger.merge(listOf(a, b), referenceYear))
        assertEquals("high", meta.title.resolved().sourceId)
        assertEquals("medium", meta.description.resolved().sourceId)
        assertEquals(longDesc.trim(), meta.description.resolved().value)
    }

    @Test
    fun `作者多值合并去重保序 重复作者源级留痕`() {
        // 红点：作者不去重、顺序被排序打乱，或重复值不留痕；本用例条目序与留痕断言会红。
        val a = record("a", Credibility.High, author = "曹雪芹")
        val b = record("b", Credibility.Medium, author = "曹雪芹、高鹗")
        val meta = success(BookMetadataMerger.merge(listOf(a, b), referenceYear))
        assertEquals(listOf("曹雪芹", "高鹗"), meta.author.entries.map { it.name })
        assertEquals("a", meta.author.entries[0].sourceId)
        assertEquals("b", meta.author.entries[1].sourceId)
        assertEquals(listOf("a", "b"), meta.author.contributors)
        assertEquals(1, meta.author.dropped.size)
        assertEquals(DropReason.DuplicateValue, meta.author.dropped[0].reason)
    }

    @Test
    fun `标签跨源并集保序去重`() {
        // 红点：标签重复入列或顺序倒置；本用例条目序列断言会红。
        val a = record("a", Credibility.High, tags = listOf("古典", "小说"))
        val b = record("b", Credibility.Medium, tags = listOf("古典", "长篇"))
        val meta = success(BookMetadataMerger.merge(listOf(a, b), referenceYear))
        assertEquals(listOf("古典", "小说", "长篇"), meta.tags.entries.map { it.name })
        assertEquals(listOf("a", "b"), meta.tags.contributors)
    }

    @Test
    fun `双方合法 ISBN 冲突 高可信源胜出并保留形态与合法标记`() {
        // 红点：非法地按字符串长短 / 序号选，或合法标记丢失；本用例源、形态、valid 断言会红。
        val a = record("a", Credibility.High, isbn = validIsbn13)
        val b = record("b", Credibility.Medium, isbn = validIsbn10)
        val meta = success(BookMetadataMerger.merge(listOf(a, b), referenceYear))
        val winner = meta.isbn.resolved()
        assertEquals("a", winner.sourceId)
        assertTrue(winner.value.valid)
        assertEquals("9787111212607", winner.value.normalized)
    }

    @Test
    fun `非法校验位 ISBN 降权 低可信合法源胜出并留痕 InvalidChecksum`() {
        // 红点：非法件未降权仍压过合法件，或落选原因记成 LowerScore；本用例源与原因断言会红。
        val a = record("high-invalid", Credibility.High, isbn = invalidIsbn13)
        val b = record("low-valid", Credibility.Low, isbn = validIsbn13)
        val meta = success(BookMetadataMerger.merge(listOf(a, b), referenceYear))
        val winner = meta.isbn.resolved()
        assertEquals("low-valid", winner.sourceId)
        assertTrue(winner.value.valid)
        assertEquals(1, winner.dropped.size)
        assertEquals(DropReason.InvalidChecksum, winner.dropped[0].reason)
        assertFalse(winner.dropped[0].reason == DropReason.LowerScore)
    }

    @Test
    fun `未来年降权落选留痕 FutureYear 正常年胜出`() {
        // 红点：未来年未降权压过正常年，或落选原因不标 FutureYear；本用例断言会红。
        val a = record("future", Credibility.High, year = "2030")
        val b = record("normal", Credibility.Medium, year = "1950")
        val meta = success(BookMetadataMerger.merge(listOf(a, b), referenceYear))
        val winner = meta.year.resolved()
        assertEquals("normal", winner.sourceId)
        assertEquals(1950, winner.value.year)
        assertFalse(winner.value.isFuture)
        assertEquals(DropReason.FutureYear, winner.dropped[0].reason)
    }

    @Test
    fun `未来年单独成源时保留原值并标 isFuture`() {
        // 红点：未来年被丢弃或落未决；本用例标记与原值断言会红。
        val src = record("future-only", Credibility.Low, year = "2030")
        val meta = success(BookMetadataMerger.merge(listOf(src), referenceYear))
        val winner = meta.year.resolved()
        assertTrue(winner.value.isFuture)
        assertEquals(2030, winner.value.year)
    }

    @Test
    fun `公元前与古籍年保留负年 BC 与 Ancient 标记`() {
        // 红点：公元前被解析成正数、古籍标记丢失；本用例年值与三标记断言会红。
        val src = record("classic", Credibility.High, year = "前722")
        val meta = success(BookMetadataMerger.merge(listOf(src), referenceYear))
        val info = meta.year.resolved().value
        assertEquals(-722, info.year)
        assertTrue(info.isBc)
        assertTrue(info.isAncient)
        assertFalse(info.isFuture)
    }

    @Test
    fun `不可解析年保留原文 年为 null 状态 Unparseable`() {
        // 红点：不可解析年被猜成数字或落未决；本用例状态与年值断言会红。
        val src = record("weird", Credibility.Medium, year = "清代")
        val meta = success(BookMetadataMerger.merge(listOf(src), referenceYear))
        val info = meta.year.resolved().value
        assertEquals("清代", info.raw)
        assertEquals(null, info.year)
        assertEquals(BookMetadataMerger.YearParseState.UNPARSEABLE, info.parseState)
    }

    @Test
    fun `简介超长保留原文并标超限备注不截断`() {
        // 红点：超长简介被截断丢弃，或超限备注缺失；本用例长度与备注断言会红。
        val over = "墨".repeat(BookMetadataMerger.DESC_HARD_MAX_LENGTH + 1)
        val src = record("long", Credibility.High, description = over)
        val meta = success(BookMetadataMerger.merge(listOf(src), referenceYear))
        val winner = meta.description.resolved()
        assertEquals(over.length, winner.value.length)
        assertTrue(winner.note != null && winner.note!!.contains("超限"))
    }

    @Test
    fun `十万级来源并列时先出现者胜出 两次调用结果一致`() {
        // 红点：十万级扫描引入非 determinism（哈希序 / 时钟 / 随机），或并列取了后出现者；
        // 本用例胜者序号与两次一致性断言会红。
        val sources = List(100_000) { i ->
            record(if (i == 0) "first" else "s$i", Credibility.Medium, title = "同一名著")
        }
        val first = success(BookMetadataMerger.merge(sources, referenceYear))
        val second = success(BookMetadataMerger.merge(sources, referenceYear))
        assertEquals("first", first.title.resolved().sourceId)
        assertEquals(0, first.title.resolved().sourceIndex)
        assertEquals(second.title.resolved().sourceId, first.title.resolved().sourceId)
        assertEquals(second.title.resolved().value, first.title.resolved().value)
    }

    @Test
    fun `同分并列按原序号小者决胜`() {
        // 红点：并列时按来源标识字典序反序或取后出现者；本用例序号断言会红。
        val a = record("zebra", Credibility.Medium, title = "甲书")
        val b = record("alpha", Credibility.Medium, title = "乙书")
        val meta = success(BookMetadataMerger.merge(listOf(a, b), referenceYear))
        assertEquals(0, meta.title.resolved().sourceIndex)
        assertEquals("zebra", meta.title.resolved().sourceId)
    }

    @Test
    fun `页数纯数字可解析 带单位原文保留且标记不可解析`() {
        // 红点：带单位页数被强行转数字，或纯数字页解析失败；本用例双分支断言会红。
        val a = record("a", Credibility.High, pages = "320")
        val b = record("b", Credibility.Medium, pages = "320页")
        val meta = success(BookMetadataMerger.merge(listOf(a, b), referenceYear))
        assertEquals(320, meta.pages.resolved().value.pageCount)
        assertTrue(meta.pages.resolved().value.parseable)

        val other = success(BookMetadataMerger.merge(listOf(b), referenceYear))
        assertEquals("320页", other.pages.resolved().value.raw)
        assertEquals(320, other.pages.resolved().value.pageCount)
        assertFalse(other.pages.resolved().value.parseable)
    }
}
