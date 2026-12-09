package io.legado.app.ui.rss.read

import io.legado.app.data.entities.RssArticle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadRssTitleTest {

    @Test
    fun `intent title takes precedence`() {
        assertEquals(
            "Article title",
            resolveRssReadTitle(
                intentTitle = "Article title",
                sourceName = "Source name",
                origin = "https://example.com/feed",
            ),
        )
    }

    @Test
    fun `missing intent title falls back to source name`() {
        assertEquals(
            "Source name",
            resolveRssReadTitle(
                intentTitle = null,
                sourceName = "Source name",
                origin = "https://example.com/feed",
            ),
        )
    }

    @Test
    fun `missing source falls back to origin`() {
        assertEquals(
            "https://example.com/feed",
            resolveRssReadTitle(
                intentTitle = null,
                sourceName = null,
                origin = "https://example.com/feed",
            ),
        )
    }

    @Test
    fun `cached article content is used before source rules`() {
        val article = RssArticle(
            origin = "https://example.com/feed",
            title = "Title",
            order = 1L,
            link = "https://example.com/article",
            description = "Cached content",
        )

        assertEquals(
            RssReadLoadTarget.CachedContent("Cached content"),
            resolveRssReadLoadTarget(
                article = article,
                historyLink = "https://example.com/history",
                historyOrigin = "https://example.com/feed",
                ruleContent = "article rule",
            ),
        )
    }

    @Test
    fun `article without cached content uses source rule`() {
        val article = RssArticle(
            origin = "https://example.com/feed",
            title = "Title",
            order = 1L,
            link = "https://example.com/article",
        )

        assertEquals(
            RssReadLoadTarget.RuleContent(article, "article rule"),
            resolveRssReadLoadTarget(
                article = article,
                historyLink = "https://example.com/history",
                historyOrigin = "https://example.com/feed",
                ruleContent = "article rule",
            ),
        )
    }

    @Test
    fun `missing cached article loads the history link directly`() {
        assertEquals(
            RssReadLoadTarget.Url(
                url = "https://example.com/history",
                baseUrl = "https://example.com/feed",
            ),
            resolveRssReadLoadTarget(
                article = null,
                historyLink = "https://example.com/history",
                historyOrigin = "https://example.com/feed",
                ruleContent = "article rule",
            ),
        )
    }

    @Test
    fun `article without cached content or source rule loads its url`() {
        val article = RssArticle(
            origin = "https://example.com/feed",
            title = "Title",
            order = 1L,
            link = "https://example.com/article",
        )

        assertEquals(
            RssReadLoadTarget.Url(
                url = "https://example.com/article",
                baseUrl = "https://example.com/feed",
            ),
            resolveRssReadLoadTarget(
                article = article,
                historyLink = "https://example.com/history",
                historyOrigin = "https://example.com/feed",
                ruleContent = null,
            ),
        )
    }

    @Test
    fun `description source preserves the article when refreshing`() {
        // 刷新保留：缓存正文命中（CachedContent）或无正文规则直连（Url），均不触发规则重抓。
        val cached = RssArticle(
            origin = "https://example.com/feed",
            title = "Title",
            order = 1L,
            link = "https://example.com/article",
            description = "Cached content",
        )

        assertTrue(
            resolveRssReadLoadTarget(
                article = cached,
                historyLink = "https://example.com/history",
                historyOrigin = "https://example.com/feed",
                ruleContent = "article rule",
            ).preservedOnRefresh(),
        )
        assertTrue(
            resolveRssReadLoadTarget(
                article = cached,
                historyLink = "https://example.com/history",
                historyOrigin = "https://example.com/feed",
                ruleContent = null,
            ).preservedOnRefresh(),
        )
        assertTrue(
            resolveRssReadLoadTarget(
                article = null,
                historyLink = "https://example.com/history",
                historyOrigin = "https://example.com/feed",
                ruleContent = null,
            ).preservedOnRefresh(),
        )
    }

    @Test
    fun `content source refreshes through its content rule`() {
        val noCached = RssArticle(
            origin = "https://example.com/feed",
            title = "Title",
            order = 1L,
            link = "https://example.com/article",
        )

        assertFalse(
            resolveRssReadLoadTarget(
                article = noCached,
                historyLink = "https://example.com/history",
                historyOrigin = "https://example.com/feed",
                ruleContent = "article rule",
            ).preservedOnRefresh(),
        )
        assertFalse(
            resolveRssReadLoadTarget(
                article = noCached.copy(description = "  "),
                historyLink = "https://example.com/history",
                historyOrigin = "https://example.com/feed",
                ruleContent = "article rule",
            ).preservedOnRefresh(),
        )
    }

    // 刷新是否保留现有文章：仅 RuleContent 分支会按正文规则重抓并替换缓存；
    // 分支顺序与 ReadRssViewModel.refresh()（ReadRssViewModel.kt:170）一致。
    private fun RssReadLoadTarget.preservedOnRefresh(): Boolean =
        this !is RssReadLoadTarget.RuleContent
}
