package io.legado.app.ui.association

import io.legado.app.data.entities.BookSource
import io.legado.app.data.entities.ReplaceRule
import io.legado.app.data.entities.RssSource
import org.junit.Assert.*
import org.junit.Test

/**
 * 手动选择导入候选 · 替换规则命中与跟踪单测（纯 JVM）。
 *
 * 覆盖：书源手动选择用原始源并只跟踪生效规则；RSS 手动选择保留未选候选并编辑原始源；
 * 无效替换仍能标识出改动它的规则；取消选择后回退原始源且生效规则集为空。
 */
class ManualSourceReplacementTest {
    private val change = ReplaceRule(id = 1, pattern = "Seed", replacement = "Seed+",
        scopeSource = true, scopeTitle = true, scopeContent = true, isRegex = false)
    private val noOp = change.copy(id = 2, replacement = "Seed")
    private val disabled = change.copy(id = 3, isEnabled = false)
    private val readerOnly = change.copy(id = 4, scopeSource = false)
    private val rules = listOf(noOp, change, disabled, readerOnly)

    @Test fun bookManualSelectionUsesRawSourceAndTracksChangesOnly() {
        val source = BookSource(bookSourceUrl = "https://example.invalid/one", bookSourceName = "Seed")
        val original = prepareBookSourceImportCandidate(source, emptyList())
        val selected = mapOf(0 to rules.map { it.id })
        val applied = refreshBookSourceImportCandidates(listOf(original), -1, null, rules, selected)
        val appliedReplaced = requireNotNull(applied.single().replaced)
        assertEquals("Seed+", appliedReplaced.bookSourceName)
        assertEquals(listOf(1L), applied.single().effectiveRuleIds)
        val repeated = refreshBookSourceImportCandidates(applied, -1, null, rules, selected)
        val repeatedReplaced = requireNotNull(repeated.single().replaced)
        assertEquals("Seed+", repeatedReplaced.bookSourceName)
        val cleared = refreshBookSourceImportCandidates(repeated, -1, null, rules, emptyMap())
        assertEquals("Seed", cleared.single().source(true).bookSourceName)
        assertEquals(emptyList<Long>(), cleared.single().effectiveRuleIds)
    }

    @Test fun rssManualSelectionKeepsUnselectedCandidateAndEditsItsRawSource() {
        val sources = listOf("one", "two").map {
            prepareRssSourceImportCandidate(RssSource(sourceUrl = "https://example.invalid/$it", sourceName = "Seed"), emptyList())
        }
        val edited = sources[0].original.copy(sourceName = "Draft Seed")
        val applied = refreshRssSourceImportCandidates(sources, 0, edited, rules, mapOf(0 to listOf(1L)))
        assertEquals(listOf("Draft Seed+", "Seed"), applied.map { it.source(true).sourceName })
        assertEquals(listOf(listOf(1L), emptyList<Long>()), applied.map { it.effectiveRuleIds })
        val repeated = refreshRssSourceImportCandidates(applied, -1, null, rules, mapOf(0 to listOf(1L)))
        assertEquals("Draft Seed+", repeated[0].source(true).sourceName)
        assertEquals("Draft Seed", repeated[0].original.sourceName)
    }

    @Test fun invalidReplacementStillIdentifiesTheRuleThatChangedIt() {
        val removeUrl = change.copy(pattern = "https://example.invalid/one", replacement = "")
        val book = prepareBookSourceImportCandidate(BookSource(bookSourceUrl = removeUrl.pattern), listOf(removeUrl))
        val rss = prepareRssSourceImportCandidate(RssSource(sourceUrl = removeUrl.pattern), listOf(removeUrl))
        assertFalse(book.canImport(true))
        assertFalse(rss.canImport(true))
        assertEquals(listOf(1L), book.effectiveRuleIds)
        assertEquals(listOf(1L), rss.effectiveRuleIds)
        assertEquals(removeUrl.pattern, book.original.bookSourceUrl)
        assertEquals(removeUrl.pattern, rss.original.sourceUrl)
    }
}
