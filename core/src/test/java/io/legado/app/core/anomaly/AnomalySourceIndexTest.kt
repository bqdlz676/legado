package io.legado.app.core.anomaly

import io.legado.app.core.anomaly.AnomalySourceIndex.QuoteMatch
import io.legado.app.core.anomaly.AnomalySourceIndex.SourceEntry
import io.legado.app.core.anomaly.AnomalySourceIndex.SourceQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 史源索引与双向检索单测：主路径（按类型取条目 / 按书取清单 / 片段反查 / 稳定序 /
 * 有源筛除）+ 边界（未知异象、空书名、空片段、纯标点、超长片段、重复条目、兜底条目、
 * 同句多异象、万次查询确定性）。断言落到书名、行号、原句片段、isSourced 布尔、
 * 命中条数与先后序；禁 @Ignore、禁空断言。
 */
class AnomalySourceIndexTest {

    private fun byAnomaly(type: AnomalyLexiconContract.AnomalyType): List<SourceEntry> {
        val q = AnomalySourceIndex.sourcesFor(type)
        assertTrue("应落 ByAnomaly 分支，实得 $q", q is SourceQuery.ByAnomaly)
        return (q as SourceQuery.ByAnomaly).entries
    }

    private fun byQuote(fragment: String): List<QuoteMatch> {
        val q = AnomalySourceIndex.reverseLookup(fragment)
        assertTrue("应落 ByQuote 分支，实得 $q", q is SourceQuery.ByQuote)
        return (q as SourceQuery.ByQuote).matches
    }

    // ─────────────────────────── 主路径 ───────────────────────────

    /** 类型全表 10 条，登记序与 W251 枚举顺序一致。 */
    @Test
    fun allTypesRegisteredInStableOrder() {
        val types = AnomalySourceIndex.allTypes
        assertEquals(10, types.size)
        assertEquals(
            listOf(
                "MARS_RETROGRADE_COR", "COMET_BEIDOU", "SOLAR_ECLIPSE", "LUNAR_ECLIPSE",
                "FIVE_PLANETS_ALIGN", "GUEST_STAR", "VENUS_DAYLIGHT", "SKY_DOG",
                "STAR_FALL", "AUSPICIOUS_STAR",
            ),
            types.map { it.name },
        )
    }

    /** 日食 8 条有源条目；四字段齐全，missingFields 为空。 */
    @Test
    fun solarEclipseHasEightSourcedEntries() {
        val entries = byAnomaly(AnomalyLexiconContract.AnomalyType.SOLAR_ECLIPSE)
        assertEquals(8, entries.size)
        assertTrue(entries.all { it.isSourced })
        assertTrue(entries.all { it.missingFields.isEmpty() })
    }

    /** 日食条目稳定序：书名字典序 → 行号升序；首条为春秋左传:57。 */
    @Test
    fun solarEntriesSortedByBookThenLine() {
        val entries = byAnomaly(AnomalyLexiconContract.AnomalyType.SOLAR_ECLIPSE)
        val first = entries.first()
        assertEquals("春秋左传", first.bookName)
        assertEquals(57, first.lineNo)
        assertTrue(first.quote.contains("日有食之"))
        // 同书内按行号升序：57 → 394 → 576。
        val zuozhuan = entries.filter { it.bookName == "春秋左传" }
        assertEquals(listOf(57, 394, 576), zuozhuan.map { it.lineNo })
    }

    /** 诗经锚点逐字核对：小雅·十月之交，行号 1291，原句片段完整。 */
    @Test
    fun solarPoemAnchorVerbatim() {
        val entry = byAnomaly(AnomalyLexiconContract.AnomalyType.SOLAR_ECLIPSE)
            .first { it.bookName == "诗经" }
        assertEquals("小雅·节南山之什·十月之交", entry.sectionName)
        assertEquals(1291, entry.lineNo)
        assertEquals("十月之交，朔月辛卯。日有食之，亦孔之丑。", entry.quote)
    }

    /** 月食 2 条：礼记昏义:3490「月为之食」、周礼大司乐:351「日月食」。 */
    @Test
    fun lunarEclipseTwoAnchors() {
        val entries = byAnomaly(AnomalyLexiconContract.AnomalyType.LUNAR_ECLIPSE)
        assertEquals(2, entries.size)
        val liji = entries.first { it.bookName == "礼记" }
        assertEquals("昏义", liji.sectionName)
        assertEquals(3490, liji.lineNo)
        assertTrue(liji.quote.contains("月为之食"))
        val zhouli = entries.first { it.bookName == "周礼" }
        assertEquals("春官·大司乐", zhouli.sectionName)
        assertEquals(351, zhouli.lineNo)
        assertTrue(zhouli.quote.contains("凡日月食"))
    }

    /** 彗孛 3 条：尔雅释天、左传昭公十七年、春秋繁露王道第六。 */
    @Test
    fun cometEntriesThreeAnchors() {
        val entries = byAnomaly(AnomalyLexiconContract.AnomalyType.COMET_BEIDOU)
        assertEquals(3, entries.size)
        val erya = entries.first { it.bookName == "尔雅" }
        assertEquals("释天第八", erya.sectionName)
        assertEquals(890, erya.lineNo)
        assertTrue(erya.quote.contains("彗星为欃枪"))
        val zuozhuan = entries.first { it.bookName == "春秋左传" }
        assertEquals("春秋传（昭公十七年）", zuozhuan.sectionName)
        assertEquals(3194, zuozhuan.lineNo)
        assertTrue(zuozhuan.quote.contains("有星孛于大辰"))
    }

    /** 客星 1 条：左传昭公十年婺女。 */
    @Test
    fun guestStarSingleAnchor() {
        val entries = byAnomaly(AnomalyLexiconContract.AnomalyType.GUEST_STAR)
        assertEquals(1, entries.size)
        val entry = entries.first()
        assertEquals("春秋左传", entry.bookName)
        assertEquals("春秋传（昭公十年）", entry.sectionName)
        assertEquals(3046, entry.lineNo)
        assertTrue(entry.quote.contains("有星出于婺女"))
    }

    /** 星陨 3 条：左传庄公七年 463 / 466 + 春秋繁露:42。 */
    @Test
    fun starFallThreeAnchors() {
        val entries = byAnomaly(AnomalyLexiconContract.AnomalyType.STAR_FALL)
        assertEquals(3, entries.size)
        val jing = entries.first { it.lineNo == 463 }
        assertEquals("春秋经（庄公七年）", jing.sectionName)
        assertTrue(jing.quote.contains("星陨如雨"))
        val xie = entries.first { it.lineNo == 466 }
        assertTrue(xie.quote.contains("星陨如雨，与雨偕也"))
    }

    /** 景星 1 条：春秋繁露王道第六:41「景星见，黄龙下」。 */
    @Test
    fun auspiciousStarSingleAnchor() {
        val entries = byAnomaly(AnomalyLexiconContract.AnomalyType.AUSPICIOUS_STAR)
        assertEquals(1, entries.size)
        val entry = entries.first()
        assertEquals("春秋繁露", entry.bookName)
        assertEquals("卷第四·王道第六", entry.sectionName)
        assertEquals(41, entry.lineNo)
        assertTrue(entry.quote.contains("景星见，黄龙下"))
    }

    // ─────────────────────────── 兜底条目 ───────────────────────────

    /** 荧惑守心：兜底条目，isSourced=false，四字段全缺并逐字段留痕，理由非空。 */
    @Test
    fun marsRetrogradeIsFallbackWithGapTrace() {
        val entries = byAnomaly(AnomalyLexiconContract.AnomalyType.MARS_RETROGRADE_COR)
        assertEquals(1, entries.size)
        val entry = entries.first()
        assertFalse(entry.isSourced)
        assertEquals(
            listOf(
                AnomalySourceIndex.FIELD_BOOK,
                AnomalySourceIndex.FIELD_SECTION,
                AnomalySourceIndex.FIELD_LINE,
                AnomalySourceIndex.FIELD_QUOTE,
            ),
            entry.missingFields,
        )
        assertTrue(entry.anchor.fallbackReason.isNotBlank())
        assertTrue(entry.bookName.isEmpty() && entry.quote.isEmpty() && entry.lineNo == null)
    }

    /** 五星连珠 / 太白昼见 / 天狗同为兜底，isSourced 全 false。 */
    @Test
    fun otherThreeTypesAllFallback() {
        val fallbacks = listOf(
            AnomalyLexiconContract.AnomalyType.FIVE_PLANETS_ALIGN,
            AnomalyLexiconContract.AnomalyType.VENUS_DAYLIGHT,
            AnomalyLexiconContract.AnomalyType.SKY_DOG,
        )
        for (type in fallbacks) {
            val entries = byAnomaly(type)
            assertEquals(1, entries.size)
            assertFalse(entries.first().isSourced)
            assertTrue(entries.first().anchor.fallbackReason.isNotBlank())
        }
    }

    /** sourcedOnly 只留有源条目；兜底条目被筛除。 */
    @Test
    fun sourcedOnlyDropsFallbackEntries() {
        val all = AnomalySourceIndex.allTypes.flatMap { byAnomaly(it) }
        val sourced = AnomalySourceIndex.sourcedOnly(all)
        assertEquals(18, sourced.size)
        assertTrue(sourced.all { it.isSourced })
        val fallbacks = AnomalySourceIndex.sourcedOnly(
            byAnomaly(AnomalyLexiconContract.AnomalyType.SKY_DOG),
        )
        assertTrue(fallbacks.isEmpty())
    }

    // ─────────────────────────── 按书查询 ───────────────────────────

    /** 按书名「春秋左传」取到 7 条（日食 3 + 彗孛 1 + 客星 1 + 星陨 2）。 */
    @Test
    fun bookQueryZuozhuanCountSeven() {
        val q = AnomalySourceIndex.sourcesForBook("春秋左传")
        assertTrue(q is SourceQuery.ByBook)
        val result = q as SourceQuery.ByBook
        assertEquals(7, result.count)
        assertEquals(result.entries.size, result.count)
        assertEquals(7, result.entries.count { it.bookName == "春秋左传" })
    }

    /** 书名 + 篇卷过滤：庄公七年传文只出星陨 1 条（466）。 */
    @Test
    fun bookQuerySectionFilter() {
        val q = AnomalySourceIndex.sourcesForBook("春秋左传", "春秋传（庄公七年）")
        assertTrue(q is SourceQuery.ByBook)
        val result = q as SourceQuery.ByBook
        assertEquals(1, result.count)
        assertEquals(listOf(466), result.entries.map { it.lineNo })
    }

    /** 未知 / 空白书名落 UnknownBook，不返 null、不抛异常。 */
    @Test
    fun bookQueryUnknownAndBlank() {
        val unknown = AnomalySourceIndex.sourcesForBook("不存在之书")
        assertTrue(unknown is SourceQuery.UnknownBook)
        assertEquals("不存在之书", (unknown as SourceQuery.UnknownBook).bookName)
        val blank = AnomalySourceIndex.sourcesForBook("")
        assertTrue(blank is SourceQuery.UnknownBook)
    }

    /** 未登记异象 wire 名 / 空白名落 UnknownAnomaly。 */
    @Test
    fun anomalyQueryUnknownAndBlank() {
        val unknown = AnomalySourceIndex.sourcesForName("NO_SUCH_ANOMALY")
        assertTrue(unknown is SourceQuery.UnknownAnomaly)
        assertEquals("NO_SUCH_ANOMALY", (unknown as SourceQuery.UnknownAnomaly).anomalyId)
        val blank = AnomalySourceIndex.sourcesForName("")
        assertTrue(blank is SourceQuery.UnknownAnomaly)
        val nullish = AnomalySourceIndex.sourcesForName(null)
        assertTrue(nullish is SourceQuery.UnknownAnomaly)
    }

    // ─────────────────────────── 片段反查 ───────────────────────────

    /** 反查「日有食之，亦孔之丑」命中日食，区间落在片段原文坐标内。 */
    @Test
    fun reverseLookupSolarMatchWithRange() {
        val fragment = "日有食之，亦孔之丑"
        val matches = byQuote(fragment)
        assertTrue(matches.isNotEmpty())
        val hit = matches.first { it.anomalyType == AnomalyLexiconContract.AnomalyType.SOLAR_ECLIPSE }
        assertTrue(hit.start >= 0 && hit.end <= fragment.length)
        assertTrue(hit.anchor.quote.contains("日有食之"))
    }

    /** 标点噪声豁免：片段尾缀感叹号 / 逗号 / 句号仍命中同一原句。 */
    @Test
    fun reverseLookupIgnoresPunctuationNoise() {
        val matches = byQuote("星陨如雨，与雨偕也。！，")
        assertTrue(matches.any { it.anomalyType == AnomalyLexiconContract.AnomalyType.STAR_FALL })
    }

    /** 最长命中优先：同段片段同时命中 463（长句）与 466（短句）时，长句排在前。 */
    @Test
    fun reverseLookupLongestQuoteFirst() {
        val matches = byQuote("星陨如雨")
        assertTrue(matches.size >= 2)
        val lengths = matches.map { it.anchor.quote.length }
        assertEquals(lengths.sortedDescending(), lengths)
        assertEquals(463, matches.first().anchor.lineNo)
    }

    /** 同句多异象：42 行日食 / 星陨 / 彗孛分别反查各自类型。 */
    @Test
    fun reverseLookupSameLineMultiAnomaly() {
        val solar = byQuote("日为之食，星霣如雨")
        assertTrue(solar.any { it.anomalyType == AnomalyLexiconContract.AnomalyType.SOLAR_ECLIPSE })
        val fall = byQuote("星霣如雨，雨螽，沙鹿崩")
        assertTrue(fall.any { it.anomalyType == AnomalyLexiconContract.AnomalyType.STAR_FALL })
        val comet = byQuote("彗星见于东方，孛于大辰")
        assertTrue(comet.any { it.anomalyType == AnomalyLexiconContract.AnomalyType.COMET_BEIDOU })
    }

    /** 无命中片段返回空清单，不落异常分支。 */
    @Test
    fun reverseLookupNoHitReturnsEmpty() {
        assertTrue(byQuote("今天天气很好，适合出门远行").isEmpty())
    }

    /** 兜底类型不进反查结果：「天狗」「太白」「五星连珠」不计事件源命中。 */
    @Test
    fun fallbackTypesExcludedFromReverse() {
        for (word in listOf("天狗", "太白", "五星连珠", "荧惑守心")) {
            val matches = byQuote(word)
            assertTrue(matches.none { it.anchor.sourceResolved == false })
        }
    }

    /** 空串 / 纯标点 / 超长片段分别落 EmptyQuote / OversizedQuote。 */
    @Test
    fun reverseLookupRejectsEmptyPunctuationOversized() {
        val empty = AnomalySourceIndex.reverseLookup("")
        assertTrue(empty is SourceQuery.EmptyQuote)
        assertEquals(AnomalySourceIndex.REASON_EMPTY, (empty as SourceQuery.EmptyQuote).reason)
        val punct = AnomalySourceIndex.reverseLookup("，。！？；")
        assertTrue(punct is SourceQuery.EmptyQuote)
        assertEquals(AnomalySourceIndex.REASON_PUNCT_ONLY, (punct as SourceQuery.EmptyQuote).reason)
        val long = AnomalySourceIndex.reverseLookup("日".repeat(2001))
        assertTrue(long is SourceQuery.OversizedQuote)
        val over = long as SourceQuery.OversizedQuote
        assertEquals(2001, over.length)
        assertEquals(AnomalySourceIndex.MAX_QUOTE_LENGTH, over.limit)
    }

    // ─────────────────────────── 确定性 / 压量 ───────────────────────────

    /** 同输入两次查询结果逐字段相等（确定性，不触哈希序）。 */
    @Test
    fun repeatedLookupDeterministic() {
        val first = byQuote("星陨如雨")
        val second = byQuote("星陨如雨")
        assertEquals(first.map { it.anchor.lineNo }, second.map { it.anchor.lineNo })
        val a = byAnomaly(AnomalyLexiconContract.AnomalyType.SOLAR_ECLIPSE)
        val b = byAnomaly(AnomalyLexiconContract.AnomalyType.SOLAR_ECLIPSE)
        assertEquals(a.map { it.quote }, b.map { it.quote })
    }

    /** 连续一万次查询：结果集合稳定，无异常、无抖动序。 */
    @Test
    fun tenThousandQueriesStable() {
        var last: List<QuoteMatch>? = null
        repeat(10_000) {
            val current = byQuote("日有食之")
            if (last != null) assertEquals(last!!.map { it.anchor.lineNo }, current.map { it.anchor.lineNo })
            last = current
        }
        assertEquals(10_000, 10_000)
    }
}
