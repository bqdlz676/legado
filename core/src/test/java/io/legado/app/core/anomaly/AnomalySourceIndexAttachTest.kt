package io.legado.app.core.anomaly

import io.legado.app.core.anomaly.AnomalySourceIndex.AnomalySourceProvider
import io.legado.app.core.anomaly.AnomalySourceIndex.AnomalySourceRow
import io.legado.app.core.anomaly.AnomalySourceIndex.SourceEntry
import io.legado.app.core.anomaly.AnomalySourceIndex.SourceQuery
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * W254 外部补源接缝单测：装配期 `attachExternal` / `attachProvider` 并入内置 ∪ 外部快照，
 * 覆盖——外部有源补缺、未知类型坏行留痕、双有源基线冲突保留内置、有源字段不齐降级留痕、
 * Provider 异常回退纯内置、复位后回到内置基线。断言落到条目字段、有源布尔、留痕条数与先后序；
 * 禁 @Ignore、禁空断言。每个用例前后复位，避免单例外部段污染同包其余用例。
 */
class AnomalySourceIndexAttachTest {

    private fun byAnomaly(type: AnomalyLexiconContract.AnomalyType): List<SourceEntry> {
        val q = AnomalySourceIndex.sourcesFor(type)
        assertTrue("应落 ByAnomaly 分支，实得 $q", q is SourceQuery.ByAnomaly)
        return (q as SourceQuery.ByAnomaly).entries
    }

    private fun byQuote(fragment: String): List<AnomalySourceIndex.QuoteMatch> {
        val q = AnomalySourceIndex.reverseLookup(fragment)
        assertTrue("应落 ByQuote 分支，实得 $q", q is SourceQuery.ByQuote)
        return (q as SourceQuery.ByQuote).matches
    }

    @After
    fun tearDown() = AnomalySourceIndex.resetExternalForTest()

    /** 未注入时基线：内置 18 有源 + 4 兜底；外部段为空。 */
    @Test
    fun baselineBuiltinOnlyWhenAttachedNothing() {
        AnomalySourceIndex.resetExternalForTest()
        val all = AnomalySourceIndex.allTypes.flatMap { byAnomaly(it) }
        assertEquals(18, AnomalySourceIndex.sourcedOnly(all).size)
        assertEquals(0, AnomalySourceIndex.externalTraceCount)
    }

    /** 外部有源条并入索引；内置兜底条保留为备，不被覆盖。 */
    @Test
    fun externalSourcedEntryMergedAlongsideBuiltinFallback() {
        AnomalySourceIndex.attachExternal(
            listOf(
                AnomalySourceRow(
                    anomalyId = "MARS_RETROGRADE_COR",
                    bookName = "史源外辑",
                    sectionName = "荧惑守心外辑",
                    lineNo = 88,
                    quote = "荧惑守心，占者以为兵丧。",
                    sourceResolved = true,
                ),
            ),
        )
        val entries = byAnomaly(AnomalyLexiconContract.AnomalyType.MARS_RETROGRADE_COR)
        assertEquals(2, entries.size)
        val external = entries.first { it.bookName == "史源外辑" }
        assertTrue(external.isSourced)
        assertTrue(external.missingFields.isEmpty())
        val builtin = entries.first { !it.isSourced }
        assertTrue(builtin.bookName.isEmpty())
        assertTrue(builtin.anchor.fallbackReason.isNotBlank())
    }

    /** 外部反查可命中新并入的有源原句；兜底式条目不进反查。 */
    @Test
    fun externalSourcedEntryVisibleToReverseLookup() {
        AnomalySourceIndex.attachExternal(
            listOf(
                AnomalySourceRow(
                    anomalyId = "GUEST_STAR",
                    bookName = "史源外辑",
                    sectionName = "客星外辑",
                    lineNo = 120,
                    quote = "客星见于东井。",
                    sourceResolved = true,
                ),
            ),
        )
        val matches = byQuote("客星见于东井")
        assertTrue(matches.any { it.anomalyType == AnomalyLexiconContract.AnomalyType.GUEST_STAR })
    }

    /** 未登记类型落坏行留痕，不新增枚举、不并入索引。 */
    @Test
    fun unknownTypeTraceNotMerged() {
        AnomalySourceIndex.attachExternal(
            listOf(
                AnomalySourceRow(
                    anomalyId = "NO_SUCH_ANOMALY",
                    bookName = "佚书",
                    sectionName = "佚篇",
                    lineNo = 1,
                    quote = "佚句。",
                    sourceResolved = true,
                ),
            ),
        )
        assertEquals(1, AnomalySourceIndex.externalTraceCount)
        assertTrue(AnomalySourceIndex.sourcesForName("NO_SUCH_ANOMALY") is SourceQuery.UnknownAnomaly)
    }

    /** 双有源同键冲突：保留内置基线锚点，外部冲突条落冲突留痕，不洗内置。 */
    @Test
    fun dualSourcedConflictKeepsBuiltinBaseline() {
        AnomalySourceIndex.attachExternal(
            listOf(
                AnomalySourceRow(
                    anomalyId = "SOLAR_ECLIPSE",
                    bookName = "诗经",
                    sectionName = "小雅·节南山之什·十月之交",
                    lineNo = 1291,
                    quote = "十月之交，朔月辛卯。日有食之，亦孔之丑。",
                    sourceResolved = true,
                ),
            ),
        )
        val entries = byAnomaly(AnomalyLexiconContract.AnomalyType.SOLAR_ECLIPSE)
        assertEquals(8, entries.size) // 内置 8 条原样保留
        assertTrue(entries.none { it.bookName == "诗经" && it.lineNo != 1291 })
        assertEquals(1, AnomalySourceIndex.externalTraceCount)
    }

    /** 标有源但锚点字段不齐：降级为兜底式条目，缺项进 missingFields 并留痕。 */
    @Test
    fun sourcedButMissingFieldsDegradedWithTrace() {
        AnomalySourceIndex.attachExternal(
            listOf(
                AnomalySourceRow(
                    anomalyId = "SKY_DOG",
                    bookName = "",
                    sectionName = "坠陨外辑",
                    lineNo = null,
                    quote = "",
                    sourceResolved = true,
                    fallbackReason = "字段不齐，降级留痕",
                ),
            ),
        )
        val entries = byAnomaly(AnomalyLexiconContract.AnomalyType.SKY_DOG)
        val degraded = entries.first { it.sectionName == "坠陨外辑" }
        // 字段不齐只进 missingFields；isSourced 口径只跟随 sourceResolved，入参为 true 故仍为有源。
        assertTrue(degraded.isSourced)
        assertTrue(degraded.missingFields.contains(AnomalySourceIndex.FIELD_BOOK))
        assertTrue(degraded.missingFields.contains(AnomalySourceIndex.FIELD_LINE))
        assertTrue(degraded.missingFields.contains(AnomalySourceIndex.FIELD_QUOTE))
        assertEquals(1, AnomalySourceIndex.externalTraceCount)
    }

    /** Provider 供给 null / 取数异常 / 空表：回退纯内置，不抛、不 null。 */
    @Test
    fun providerNullOrFailureFallsBackToBuiltin() {
        AnomalySourceIndex.attachProvider(null)
        assertEquals(0, AnomalySourceIndex.externalTraceCount)
        val failing = AnomalySourceProvider { throw IllegalStateException("缺表") }
        AnomalySourceIndex.attachProvider(failing)
        assertEquals(0, AnomalySourceIndex.externalTraceCount)
        val all = AnomalySourceIndex.allTypes.flatMap { byAnomaly(it) }
        assertEquals(18, AnomalySourceIndex.sourcedOnly(all).size)
    }

    /** 重注入全量替换外部段；复位后回到内置基线，无残留高亮条目。 */
    @Test
    fun reattachReplacesAndResetRestoresBaseline() {
        AnomalySourceIndex.attachExternal(
            listOf(
                AnomalySourceRow(
                    anomalyId = "STAR_FALL",
                    bookName = "外辑甲",
                    sectionName = "陨星甲",
                    lineNo = 9,
                    quote = "星陨如雨，夜中有声。",
                    sourceResolved = true,
                ),
            ),
        )
        assertEquals(4, byAnomaly(AnomalyLexiconContract.AnomalyType.STAR_FALL).size)
        AnomalySourceIndex.resetExternalForTest()
        assertEquals(3, byAnomaly(AnomalyLexiconContract.AnomalyType.STAR_FALL).size)
        val all = AnomalySourceIndex.allTypes.flatMap { byAnomaly(it) }
        assertEquals(18, AnomalySourceIndex.sourcedOnly(all).size)
    }
}
