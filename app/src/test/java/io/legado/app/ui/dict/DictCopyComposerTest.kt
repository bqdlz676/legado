package io.legado.app.ui.dict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DictCopyComposer] 两档拼装、省略回报、例句截断与边界拒绝单测。
 * 纯 JVM，不引平台 / 视图类型；断言都打到状态类型、原因码、文本逐行、省略字段与截断标记，可失败。
 */
class DictCopyComposerTest {

    private fun entry(
        headword: String = "读者",
        phonetic: String? = "dú zhě",
        partOfSpeech: String? = "名",
        senses: List<String> = listOf("阅读书籍的人"),
        examples: List<String> = listOf("看书的人是读者"),
    ) = DictCopyEntry(headword, phonetic, partOfSpeech, senses, examples)

    private fun assembled(state: DictCopyState): DictCopyState.Assembled {
        assertTrue(state is DictCopyState.Assembled)
        return state as DictCopyState.Assembled
    }

    private fun rejected(state: DictCopyState): DictCopyState.Rejected {
        assertTrue(state is DictCopyState.Rejected)
        return state as DictCopyState.Rejected
    }

    @Test
    fun `plain text full entry assembles header senses examples`() {
        val state = DictCopyComposer.compose(entry(), DictCopyTier.PLAIN_TEXT)

        val out = assembled(state)
        assertEquals(
            "读者 ／ dú zhě ／ 名\n" +
                "· 阅读书籍的人\n" +
                "例：看书的人是读者",
            out.text,
        )
        assertEquals(out.text.length, out.actualLength)
        assertFalse(out.truncated)
        assertTrue(out.omittedFields.isEmpty())
    }

    @Test
    fun `markdown full entry assembles bold italic bullet quote`() {
        val state = DictCopyComposer.compose(entry(), DictCopyTier.MARKDOWN)

        val out = assembled(state)
        assertEquals(
            "**读者** *dú zhě* *名*\n" +
                "- 阅读书籍的人\n" +
                "> 看书的人是读者",
            out.text,
        )
        assertEquals(out.text.length, out.actualLength)
        assertFalse(out.truncated)
    }

    @Test
    fun `two tiers differ in separators emphasis and list markers`() {
        val plain = assembled(DictCopyComposer.compose(entry(), DictCopyTier.PLAIN_TEXT)).text
        val markdown = assembled(DictCopyComposer.compose(entry(), DictCopyTier.MARKDOWN)).text

        assertTrue(plain.contains(" ／ "))
        assertTrue(plain.contains("· "))
        assertTrue(plain.contains("例："))
        assertFalse(plain.contains("**"))
        assertFalse(plain.contains("- "))
        assertFalse(plain.contains("> "))

        assertTrue(markdown.contains("**读者**"))
        assertTrue(markdown.contains("*dú zhě*"))
        assertTrue(markdown.contains("- 阅读书籍的人"))
        assertTrue(markdown.contains("> 看书的人是读者"))
        assertFalse(markdown.contains(" ／ "))
    }

    @Test
    fun `blank phonetic is omitted and reported`() {
        val state = DictCopyComposer.compose(
            entry(phonetic = "   "),
            DictCopyTier.PLAIN_TEXT,
        )

        val out = assembled(state)
        assertEquals("读者 ／ 名", out.text.lineSequence().first())
        assertEquals(listOf(DictCopyField.PHONETIC), out.omittedFields)
    }

    @Test
    fun `blank part of speech is omitted and reported`() {
        val state = DictCopyComposer.compose(
            entry(partOfSpeech = null),
            DictCopyTier.MARKDOWN,
        )

        val out = assembled(state)
        assertEquals("**读者** *dú zhě*", out.text.lineSequence().first())
        assertEquals(listOf(DictCopyField.PART_OF_SPEECH), out.omittedFields)
    }

    @Test
    fun `both optional fields omitted reports both in fixed order`() {
        val state = DictCopyComposer.compose(
            entry(phonetic = "", partOfSpeech = "  "),
            DictCopyTier.PLAIN_TEXT,
        )

        val out = assembled(state)
        assertEquals("读者", out.text.lineSequence().first())
        assertEquals(
            listOf(DictCopyField.PHONETIC, DictCopyField.PART_OF_SPEECH),
            out.omittedFields,
        )
    }

    @Test
    fun `examples over limit are truncated and marked`() {
        val examples = List(DictCopyLimits.MAX_EXAMPLE_COUNT + 3) { "例句${it + 1}" }
        val state = DictCopyComposer.compose(entry(examples = examples), DictCopyTier.PLAIN_TEXT)

        val out = assembled(state)
        assertTrue(out.truncated)
        val exampleLines = out.text.lineSequence().filter { it.startsWith("例：") }.toList()
        assertEquals(DictCopyLimits.MAX_EXAMPLE_COUNT, exampleLines.size)
        assertEquals("例：例句1", exampleLines.first())
        assertEquals("例：例句5", exampleLines.last())
    }

    @Test
    fun `examples at limit are kept without truncation`() {
        val examples = List(DictCopyLimits.MAX_EXAMPLE_COUNT) { "例句${it + 1}" }
        val state = DictCopyComposer.compose(entry(examples = examples), DictCopyTier.MARKDOWN)

        val out = assembled(state)
        assertFalse(out.truncated)
        val quoteLines = out.text.lineSequence().filter { it.startsWith("> ") }.toList()
        assertEquals(DictCopyLimits.MAX_EXAMPLE_COUNT, quoteLines.size)
    }

    @Test
    fun `total over hard limit is rejected`() {
        val longSenses = List(21) { "义".repeat(200) }
        val state = DictCopyComposer.compose(
            entry(senses = longSenses, examples = emptyList()),
            DictCopyTier.PLAIN_TEXT,
        )

        val rejected = rejected(state)
        assertEquals(DictCopyRejectReason.TOTAL_TOO_LONG, rejected.reasonCode)
        assertTrue(rejected.reason.contains(DictCopyLimits.MAX_TOTAL_LENGTH.toString()))
    }

    @Test
    fun `blank headword is rejected`() {
        val state = DictCopyComposer.compose(entry(headword = "   "), DictCopyTier.PLAIN_TEXT)

        val rejected = rejected(state)
        assertEquals(DictCopyRejectReason.BLANK_HEADWORD, rejected.reasonCode)
    }

    @Test
    fun `null tier is rejected as unknown`() {
        val state = DictCopyComposer.compose(entry(), null)

        val rejected = rejected(state)
        assertEquals(DictCopyRejectReason.UNKNOWN_TIER, rejected.reasonCode)
        assertTrue(rejected.reason.isNotEmpty())
    }

    @Test
    fun `empty senses is rejected`() {
        val state = DictCopyComposer.compose(
            entry(senses = listOf("", "  ")),
            DictCopyTier.PLAIN_TEXT,
        )

        val rejected = rejected(state)
        assertEquals(DictCopyRejectReason.EMPTY_SENSES, rejected.reasonCode)
    }

    @Test
    fun `single sense over field limit is rejected`() {
        val tooLong = "释".repeat(DictCopyLimits.MAX_FIELD_LENGTH + 1)
        val state = DictCopyComposer.compose(entry(senses = listOf(tooLong)), DictCopyTier.PLAIN_TEXT)

        val rejected = rejected(state)
        assertEquals(DictCopyRejectReason.FIELD_TOO_LONG, rejected.reasonCode)
        assertTrue(rejected.reason.contains("释义"))
        assertTrue(rejected.reason.contains(DictCopyLimits.MAX_FIELD_LENGTH.toString()))
    }

    @Test
    fun `overlong phonetic is rejected as field too long`() {
        val tooLong = "音".repeat(DictCopyLimits.MAX_FIELD_LENGTH + 1)
        val state = DictCopyComposer.compose(entry(phonetic = tooLong), DictCopyTier.MARKDOWN)

        val rejected = rejected(state)
        assertEquals(DictCopyRejectReason.FIELD_TOO_LONG, rejected.reasonCode)
        assertTrue(rejected.reason.contains("音标"))
    }

    @Test
    fun `same input composes identically on repeated calls`() {
        val source = entry(
            senses = listOf("甲义", "乙义"),
            examples = listOf("例句一", "例句二"),
        )

        val first = DictCopyComposer.compose(source, DictCopyTier.MARKDOWN)
        val second = DictCopyComposer.compose(source, DictCopyTier.MARKDOWN)

        assertEquals(first, second)
    }

    @Test
    fun `senses and examples keep input order deterministically`() {
        val source = entry(
            senses = listOf("乙义", "甲义", "丙义"),
            examples = listOf("例三", "例一", "例二"),
        )

        val out = assembled(DictCopyComposer.compose(source, DictCopyTier.PLAIN_TEXT))
        val lines = out.text.lineSequence().toList()
        assertEquals("· 乙义", lines[1])
        assertEquals("· 甲义", lines[2])
        assertEquals("· 丙义", lines[3])
        assertEquals("例：例三", lines[4])
        assertEquals("例：例一", lines[5])
        assertEquals("例：例二", lines[6])
    }

    @Test
    fun `large sample sampling stays consistent across both tiers`() {
        val sample = List(40) { index ->
            DictCopyEntry(
                headword = "词$index",
                phonetic = if (index % 2 == 0) "p$index" else null,
                partOfSpeech = if (index % 3 == 0) "名" else "  ",
                senses = listOf("义项$index"),
                examples = List(index % 9) { "例句$it" },
            )
        }

        sample.forEach { source ->
            listOf(DictCopyTier.PLAIN_TEXT, DictCopyTier.MARKDOWN).forEach { tier ->
                val state = DictCopyComposer.compose(source, tier)
                if (state is DictCopyState.Assembled) {
                    assertEquals(state.text.length, state.actualLength)
                    val nonBlankExamples = source.examples.count { it.isNotBlank() }
                    assertEquals(nonBlankExamples > DictCopyLimits.MAX_EXAMPLE_COUNT, state.truncated)
                    val expectedOmitted = mutableListOf<DictCopyField>()
                    if (source.phonetic.isNullOrBlank()) expectedOmitted += DictCopyField.PHONETIC
                    if (source.partOfSpeech.isNullOrBlank()) expectedOmitted += DictCopyField.PART_OF_SPEECH
                    assertEquals(expectedOmitted, state.omittedFields)
                } else {
                    val rejected = state as DictCopyState.Rejected
                    assertTrue(rejected.reasonCode != null)
                    assertTrue(rejected.reason.isNotEmpty())
                }
            }
        }
    }

    @Test
    fun `rejected state keeps original headword for echo`() {
        val state = DictCopyComposer.compose(
            entry(headword = "  生词  ", senses = emptyList()),
            DictCopyTier.PLAIN_TEXT,
        )

        val rejected = rejected(state)
        assertEquals("  生词  ", rejected.headword)
    }

    @Test
    fun `omitted fields never include required headword or sense`() {
        val state = DictCopyComposer.compose(
            entry(phonetic = null, partOfSpeech = null),
            DictCopyTier.MARKDOWN,
        )

        val out = assembled(state)
        assertFalse(out.omittedFields.contains(DictCopyField.HEADWORD))
        assertFalse(out.omittedFields.contains(DictCopyField.SENSE))
        assertFalse(out.omittedFields.contains(DictCopyField.EXAMPLE))
    }
}
