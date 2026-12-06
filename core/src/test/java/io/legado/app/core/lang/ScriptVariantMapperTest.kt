package io.legado.app.core.lang

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ScriptVariantMapper] 裁决口径单测：转换后文本、逐字候选数、置信档、原文↔成品偏移
 * 映射逐字可回查。纯 JVM，不依赖平台类型；断言全部落到具体值，不留空断言。
 */
class ScriptVariantMapperTest {

    private val mapper: ScriptVariantMapper get() = ScriptVariantMapper

    private fun stateName(result: ScriptVariantMapper.MapResult): String = when (result) {
        is ScriptVariantMapper.MapResult.Converted -> "Converted"
        is ScriptVariantMapper.MapResult.PartialUnmapped -> "PartialUnmapped"
        is ScriptVariantMapper.MapResult.AllUnmapped -> "AllUnmapped"
        is ScriptVariantMapper.MapResult.Unacceptable -> "Unacceptable"
    }

    private fun asConverted(r: ScriptVariantMapper.MapResult) = r as ScriptVariantMapper.MapResult.Converted
    private fun asPartial(r: ScriptVariantMapper.MapResult) = r as ScriptVariantMapper.MapResult.PartialUnmapped
    private fun asAllUnmapped(r: ScriptVariantMapper.MapResult) = r as ScriptVariantMapper.MapResult.AllUnmapped
    private fun asUnacceptable(r: ScriptVariantMapper.MapResult) = r as ScriptVariantMapper.MapResult.Unacceptable

    /** 二遍回读文本：成品可能落 Converted / PartialUnmapped / AllUnmapped 任一留痕分支，Unacceptable 无成品文。 */
    private fun resultText(r: ScriptVariantMapper.MapResult): String = when (r) {
        is ScriptVariantMapper.MapResult.Converted -> r.text
        is ScriptVariantMapper.MapResult.PartialUnmapped -> r.text
        is ScriptVariantMapper.MapResult.AllUnmapped -> r.text
        is ScriptVariantMapper.MapResult.Unacceptable -> ""
    }

    @Test
    fun s2t_oneToOne_mapsKnownChars() {
        val result = mapper.map("飞龙过国", ScriptVariantMapper.Direction.SIMPLIFIED_TO_TRADITIONAL)
        assertEquals("Converted", stateName(result))
        val converted = asConverted(result)
        assertEquals("飛龍過國", converted.text)
        val fei = converted.records.first { it.sourceChar == "飞" }
        assertEquals("飛", fei.resultChar)
        assertEquals(ScriptVariantMapper.Basis.CHAR_ONE_TO_ONE, fei.basis)
        assertEquals(ScriptVariantMapper.Confidence.HIGH, fei.confidence)
    }

    @Test
    fun t2s_oneToOne_mapsKnownChars() {
        val result = mapper.map("飛龍過國", ScriptVariantMapper.Direction.TRADITIONAL_TO_SIMPLIFIED)
        assertEquals("Converted", stateName(result))
        assertEquals("飞龙过国", asConverted(result).text)
    }

    @Test
    fun s2t_ambiguous_defaultIsFixedNotRandom() {
        val result = mapper.map("发", ScriptVariantMapper.Direction.SIMPLIFIED_TO_TRADITIONAL)
        assertEquals("Converted", stateName(result))
        val converted = asConverted(result)
        assertEquals("發", converted.text)
        assertEquals(1, converted.ambiguities.size)
        val ambiguity = converted.ambiguities.first()
        assertEquals("发", ambiguity.sourceChar)
        assertEquals("發", ambiguity.defaultChoice)
        assertEquals(ScriptVariantMapper.Confidence.LOW, ambiguity.confidence)
        assertTrue(ambiguity.reason.isNotBlank())
        assertTrue(ambiguity.candidates.contains("發"))
        assertTrue(ambiguity.candidates.contains("髮"))
    }

    @Test
    fun ambiguous_candidatesAreSortedStable() {
        val result = mapper.map("发", ScriptVariantMapper.Direction.SIMPLIFIED_TO_TRADITIONAL)
        val ambiguity = asConverted(result).ambiguities.first()
        assertEquals(listOf("發", "髮"), ambiguity.candidates)
    }

    @Test
    fun t2s_ambiguousReverse_resolvesToSimplified() {
        val hair = mapper.map("髮", ScriptVariantMapper.Direction.TRADITIONAL_TO_SIMPLIFIED)
        assertEquals("发", asConverted(hair).text)
        val dry = mapper.map("乾", ScriptVariantMapper.Direction.TRADITIONAL_TO_SIMPLIFIED)
        assertEquals("干", asConverted(dry).text)
    }

    @Test
    fun variantFold_standardizesVariantChar() {
        val result = mapper.map("峯", ScriptVariantMapper.Direction.SIMPLIFIED_TO_TRADITIONAL)
        assertEquals("Converted", stateName(result))
        val record = asConverted(result).records.first()
        assertEquals("峰", record.resultChar)
        assertEquals(ScriptVariantMapper.Basis.VARIANT_FOLD, record.basis)
        assertEquals(ScriptVariantMapper.Confidence.MEDIUM, record.confidence)
    }

    @Test
    fun wordOverride_replacesWholePhrase() {
        val overrides = mapOf("飞龙" to "飛龍")
        val result = mapper.map("飞龙", ScriptVariantMapper.Direction.SIMPLIFIED_TO_TRADITIONAL, overrides)
        assertEquals("Converted", stateName(result))
        val converted = asConverted(result)
        assertEquals("飛龍", converted.text)
        assertTrue(converted.records.all { it.basis == ScriptVariantMapper.Basis.WORD_OVERRIDE })
        assertTrue(converted.records.all { it.confidence == ScriptVariantMapper.Confidence.HIGH })
    }

    @Test
    fun wordOverride_longestPrefixWins() {
        val overrides = mapOf("飞" to "甲", "飞龙" to "乙龍")
        val result = mapper.map("飞龙", ScriptVariantMapper.Direction.SIMPLIFIED_TO_TRADITIONAL, overrides)
        val converted = asConverted(result)
        assertEquals("乙龍", converted.text)
        assertTrue(converted.records.first().detail.contains("飞龙"))
    }

    @Test
    fun protectedSpan_keepsCharsVerbatim() {
        val result = mapper.map("飞龙", ScriptVariantMapper.Direction.SIMPLIFIED_TO_TRADITIONAL,
            protectedSpans = listOf(1..1))
        val converted = asConverted(result)
        assertEquals("飛龙", converted.text)
        val protectedRecord = converted.records.first { it.basis == ScriptVariantMapper.Basis.PROTECTED_SKIP }
        assertEquals("龙", protectedRecord.sourceChar)
        assertEquals("龙", protectedRecord.resultChar)
        assertEquals(ScriptVariantMapper.Confidence.HIGH, protectedRecord.confidence)
    }

    @Test
    fun protectedSpan_outOfBoundsIsClampedNoThrow() {
        val result = mapper.map("飞龙", ScriptVariantMapper.Direction.SIMPLIFIED_TO_TRADITIONAL,
            protectedSpans = listOf(100..120))
        assertEquals("Converted", stateName(result))
        assertEquals("飛龍", asConverted(result).text)
    }

    @Test
    fun partialUnmapped_listsUnmappedChars() {
        val result = mapper.map("飞龙X", ScriptVariantMapper.Direction.SIMPLIFIED_TO_TRADITIONAL)
        assertEquals("PartialUnmapped", stateName(result))
        val partial = asPartial(result)
        assertEquals("飛龍X", partial.text)
        assertTrue(partial.unmapped.any { it.sourceChar == "X" })
    }

    @Test
    fun allUnmapped_whenNothingMatches() {
        val result = mapper.map("abc", ScriptVariantMapper.Direction.SIMPLIFIED_TO_TRADITIONAL)
        assertEquals("AllUnmapped", stateName(result))
        val all = asAllUnmapped(result)
        assertEquals("abc", all.text)
        assertTrue(all.reason.isNotBlank())
    }

    @Test
    fun unacceptable_emptyString() {
        val result = mapper.map("", ScriptVariantMapper.Direction.SIMPLIFIED_TO_TRADITIONAL)
        assertEquals("Unacceptable", stateName(result))
        assertTrue(asUnacceptable(result).reason.isNotBlank())
    }

    @Test
    fun unacceptable_blankOnly() {
        val result = mapper.map("   \t ", ScriptVariantMapper.Direction.SIMPLIFIED_TO_TRADITIONAL)
        assertEquals("Unacceptable", stateName(result))
    }

    @Test
    fun unacceptable_overLength() {
        val longSource = "书".repeat(ScriptVariantMapper.MAX_INPUT_LENGTH + 1)
        val result = mapper.map(longSource, ScriptVariantMapper.Direction.SIMPLIFIED_TO_TRADITIONAL)
        assertEquals("Unacceptable", stateName(result))
    }

    @Test
    fun emoji_surrogatePairKeptWhole() {
        val result = mapper.map("书😀", ScriptVariantMapper.Direction.SIMPLIFIED_TO_TRADITIONAL)
        val partial = asPartial(result)
        assertEquals("書😀", partial.text)
        val emojiRecord = partial.records.first { it.sourceChar.length == 2 }
        assertEquals("😀", emojiRecord.sourceChar)
        assertEquals("😀", emojiRecord.resultChar)
    }

    @Test
    fun mixedEnglishDigit_preserved() {
        val result = mapper.map("书abc123", ScriptVariantMapper.Direction.SIMPLIFIED_TO_TRADITIONAL)
        assertEquals("PartialUnmapped", stateName(result))
        assertEquals("書abc123", asPartial(result).text)
    }

    @Test
    fun crlf_preservedVerbatim() {
        val result = mapper.map("书\r\n", ScriptVariantMapper.Direction.SIMPLIFIED_TO_TRADITIONAL)
        assertTrue(asPartial(result).text.contains("\r\n"))
    }

    @Test
    fun mixedSimplifiedTraditional_handled() {
        val result = mapper.map("書龙", ScriptVariantMapper.Direction.TRADITIONAL_TO_SIMPLIFIED)
        assertEquals("PartialUnmapped", stateName(result))
        assertEquals("书龙", asPartial(result).text)
    }

    @Test
    fun idempotent_s2tSecondPassUnchanged() {
        val first = asConverted(mapper.map("飞龙过国", ScriptVariantMapper.Direction.SIMPLIFIED_TO_TRADITIONAL)).text
        val second = mapper.map(first, ScriptVariantMapper.Direction.SIMPLIFIED_TO_TRADITIONAL)
        assertEquals(first, resultText(second))
    }

    @Test
    fun offsetMap_oneToOne_roundTrips() {
        val offsets = asConverted(mapper.map("飞龙", ScriptVariantMapper.Direction.SIMPLIFIED_TO_TRADITIONAL)).offsets
        assertEquals(0, offsets.mapSource(0))
        assertEquals(1, offsets.mapSource(1))
        assertEquals(0, offsets.mapResult(0))
        assertEquals(1, offsets.mapResult(1))
        assertTrue(offsets.mapSource(99) == null)
    }

    @Test
    fun offsetMap_wordSegment_mapsWholeSegmentToSegmentStart() {
        val overrides = mapOf("书" to "書斋")
        val offsets = asConverted(mapper.map("书", ScriptVariantMapper.Direction.SIMPLIFIED_TO_TRADITIONAL, overrides)).offsets
        assertEquals(0, offsets.mapSource(0))
        assertEquals(0, offsets.mapResult(1))
        val segment = offsets.asSegments().first()
        assertEquals(0, segment.sourceStart)
        assertEquals(1, segment.sourceEndExclusive)
        assertEquals(2, segment.resultEndExclusive)
    }

    @Test
    fun allowCandidatesFalse_suppressesAmbiguityList() {
        val result = mapper.map("发", ScriptVariantMapper.Direction.SIMPLIFIED_TO_TRADITIONAL,
            allowCandidates = false)
        val converted = asConverted(result)
        assertTrue(converted.ambiguities.isEmpty())
        assertTrue(converted.records.any { it.basis == ScriptVariantMapper.Basis.CHAR_ONE_TO_MANY })
    }

    @Test
    fun wordOverride_takesPrecedenceOverCharTable() {
        val overrides = mapOf("龙" to "甲")
        val result = mapper.map("龙", ScriptVariantMapper.Direction.SIMPLIFIED_TO_TRADITIONAL, overrides)
        val converted = asConverted(result)
        assertEquals("甲", converted.text)
        assertEquals(ScriptVariantMapper.Basis.WORD_OVERRIDE, converted.records.first().basis)
    }

    @Test
    fun recordCountEqualsSourceChars() {
        val records = asConverted(mapper.map("飞龙", ScriptVariantMapper.Direction.SIMPLIFIED_TO_TRADITIONAL)).records
        assertEquals(2, records.size)
    }

    @Test
    fun variantFold_worksInBothDirections() {
        val result = mapper.map("峯", ScriptVariantMapper.Direction.TRADITIONAL_TO_SIMPLIFIED)
        assertEquals("峰", asConverted(result).text)
    }

    @Test
    fun t2s_idempotentSecondPassUnchanged() {
        val first = asConverted(mapper.map("飛龍", ScriptVariantMapper.Direction.TRADITIONAL_TO_SIMPLIFIED)).text
        val second = mapper.map(first, ScriptVariantMapper.Direction.TRADITIONAL_TO_SIMPLIFIED)
        assertEquals(first, resultText(second))
    }

    @Test
    fun unmappedChar_isPreservedVerbatim() {
        val result = mapper.map("书X", ScriptVariantMapper.Direction.SIMPLIFIED_TO_TRADITIONAL)
        val partial = asPartial(result)
        val unmapped = partial.records.first { it.basis == ScriptVariantMapper.Basis.UNMAPPED }
        assertEquals("X", unmapped.sourceChar)
        assertEquals("X", unmapped.resultChar)
        assertEquals(ScriptVariantMapper.Confidence.LOW, unmapped.confidence)
    }

    @Test
    fun s2t_directionWireLabel_isTwoWay() {
        assertEquals("简→繁", ScriptVariantMapper.Direction.SIMPLIFIED_TO_TRADITIONAL.wire)
        assertEquals("繁→简", ScriptVariantMapper.Direction.TRADITIONAL_TO_SIMPLIFIED.wire)
    }
}
