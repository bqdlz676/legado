package io.legado.app.model.contentgate

import io.legado.app.model.ContentGate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R20 闸门规则 provider 纯 JVM 单测。
 *
 * 覆盖 CHAPTER_TEXT / IMAGE_URL / MEDIA_URL 三类 Kind；正例（广告 / 注入被拦）
 * 与反例（正常正文、正常大图、正常 m3u8 不被误杀）成对出现。
 * 白名单注入返回 false，不触碰 CacheManager / appDb，不依赖 Android 运行时。
 */
class DefaultGateRuleProviderTest {

    private val provider = DefaultGateRuleProvider { _, _ -> false }

    private fun ctx(kind: ContentGate.Kind) = ContentGate.Context(
        bookUrl = "https://www.src-book.com/book/1",
        bookName = "测试书",
        bookOrigin = "https://www.src-book.com",
        chapterUrl = "https://www.src-book.com/book/1/10",
        chapterTitle = "第十章",
        kind = kind,
    )

    private fun assertEvidence(verdict: ContentGate.Verdict, ruleId: String, kind: ContentGate.Kind) {
        val evidence = when (verdict) {
            is ContentGate.Verdict.Drop -> verdict.evidence
            is ContentGate.Verdict.Review -> verdict.evidence
            is ContentGate.Verdict.Allow -> error("期望 Drop/Review，实际 Allow")
        }
        assertEquals(ruleId, evidence.ruleId)
        assertFalse(evidence.ruleName.isNullOrBlank())
        assertTrue(evidence.excerpt.isNotBlank())
        assertEquals(kind, evidence.kind)
    }

    // region CHAPTER_TEXT

    @Test
    fun `promo watermark paragraph drops with evidence`() {
        val content = "第十章 风云再起\n本章由笔趣阁提供，最新章节请关注公众号。"
        val v = provider.siftText(ctx(ContentGate.Kind.CHAPTER_TEXT), content)
        assertTrue(v is ContentGate.Verdict.Drop)
        assertEvidence(v, "CH_AD_PROMO_PARAGRAPH", ContentGate.Kind.CHAPTER_TEXT)
    }

    @Test
    fun `injected script tag drops`() {
        val content = "正文段落\n<script>alert('x')</script>"
        val v = provider.siftText(ctx(ContentGate.Kind.CHAPTER_TEXT), content)
        assertTrue(v is ContentGate.Verdict.Drop)
        assertEvidence(v, "CH_INJECTED_HTML_SCRIPT", ContentGate.Kind.CHAPTER_TEXT)
    }

    @Test
    fun `iframe and javascript link drop`() {
        val content = "<iframe src=\"https://ads.example.com/x\"></iframe> <a href=\"javascript:alert(1)\">x</a>"
        val v = provider.siftText(ctx(ContentGate.Kind.CHAPTER_TEXT), content)
        assertTrue(v is ContentGate.Verdict.Drop)
        assertEvidence(v, "CH_INJECTED_HTML_SCRIPT", ContentGate.Kind.CHAPTER_TEXT)
    }

    @Test
    fun `regex bomb nested quantifier drops`() {
        val content = "正常开头 (a+)+ 结尾"
        val v = provider.siftText(ctx(ContentGate.Kind.CHAPTER_TEXT), content)
        assertTrue(v is ContentGate.Verdict.Drop)
        assertEvidence(v, "CH_REGEX_BOMB", ContentGate.Kind.CHAPTER_TEXT)
    }

    @Test
    fun `gibberish long blob drops`() {
        // 触发阈值按 R20 §1.1：整行无 CJK 且 80+ 位连续字母数字 / Base64 样 blob 才判混淆串。
        val blob = "Kx9pQ2mZ8vLcR4nT7wY3hD6fJ1sA5eU0oI9uY2tR8wP4qM7nB3vC6xZ1kL0jH5gF2sR8tW4yN6bV1cX7zK3jM9pQ2wE5rTyU"
        val content = "前缀\n$blob\n后缀"
        val v = provider.siftText(ctx(ContentGate.Kind.CHAPTER_TEXT), content)
        assertTrue(v is ContentGate.Verdict.Drop)
        assertEvidence(v, "CH_GIBBERISH_BLOB", ContentGate.Kind.CHAPTER_TEXT)
    }

    @Test
    fun `jump page copy goes review`() {
        val content = "正文\n点击这里继续阅读下一章"
        val v = provider.siftText(ctx(ContentGate.Kind.CHAPTER_TEXT), content)
        assertTrue(v is ContentGate.Verdict.Review)
        assertEvidence(v, "CH_JUMP_PAGE_COPY", ContentGate.Kind.CHAPTER_TEXT)
    }

    @Test
    fun `overlong single line goes review`() {
        val content = "第" + "字".repeat(LONG_LINE)
        val v = provider.siftText(ctx(ContentGate.Kind.CHAPTER_TEXT), content)
        assertTrue(v is ContentGate.Verdict.Review)
        assertEvidence(v, "CH_LONG_LINE", ContentGate.Kind.CHAPTER_TEXT)
    }

    @Test
    fun `normal prose mentioning ad is allowed`() {
        val content = "他沿街走着，路边的广告灯箱一闪一闪，照得路面发亮。"
        val v = provider.siftText(ctx(ContentGate.Kind.CHAPTER_TEXT), content)
        assertTrue(v is ContentGate.Verdict.Allow)
    }

    @Test
    fun `normal prose mentioning official account is allowed`() {
        val content = "作者在后记里提到公众号，是为了方便读者反馈问题。"
        val v = provider.siftText(ctx(ContentGate.Kind.CHAPTER_TEXT), content)
        assertTrue(v is ContentGate.Verdict.Allow)
    }

    @Test
    fun `clean chapter prose is allowed`() {
        val content = """
            清晨的雾气还没散去，山路两旁的松林被风吹得沙沙作响。
            他背着行囊一步一步往上走，心里盘算着今晚该在哪处山坳落脚。
            远处传来几声鸟鸣，林子深处隐约有溪水流动的声音。
        """.trimIndent()
        val v = provider.siftText(ctx(ContentGate.Kind.CHAPTER_TEXT), content)
        assertTrue(v is ContentGate.Verdict.Allow)
    }

    @Test
    fun `blank opaque content falls back to review not allow`() {
        val v = provider.siftText(ctx(ContentGate.Kind.CHAPTER_TEXT), "")
        assertTrue(v is ContentGate.Verdict.Review)
        assertEvidence(v, "GATE_FALLBACK_REVIEW", ContentGate.Kind.CHAPTER_TEXT)
    }

    @Test
    fun `whitelisted chapter allows through provider`() {
        val p = DefaultGateRuleProvider { _, _ -> true }
        val v = p.siftText(ctx(ContentGate.Kind.CHAPTER_TEXT), "本章由XX提供")
        assertTrue(v is ContentGate.Verdict.Allow)
    }

    // endregion

    // region IMAGE_URL

    @Test
    fun `ad network domain drops`() {
        val url = "https://doubleclick.net/pagead/320x50/banner.jpg"
        val v = provider.siftImageUrl(ctx(ContentGate.Kind.IMAGE_URL), url)
        assertTrue(v is ContentGate.Verdict.Drop)
        assertEvidence(v, "IM_AD_DOMAIN", ContentGate.Kind.IMAGE_URL)
    }

    @Test
    fun `strong ad token with banner size drops`() {
        val url = "https://cdn.example.com/ads/banner-300x250.jpg"
        val v = provider.siftImageUrl(ctx(ContentGate.Kind.IMAGE_URL), url)
        assertTrue(v is ContentGate.Verdict.Drop)
        assertEvidence(v, "IM_AD_BANNER_TOKEN", ContentGate.Kind.IMAGE_URL)
    }

    @Test
    fun `weak ad token alone goes review`() {
        val url = "https://cdn.example.com/ads/poster.jpg"
        val v = provider.siftImageUrl(ctx(ContentGate.Kind.IMAGE_URL), url)
        assertTrue(v is ContentGate.Verdict.Review)
        assertEvidence(v, "IM_AD_BANNER_WEAK", ContentGate.Kind.IMAGE_URL)
    }

    @Test
    fun `placeholder blank image goes review`() {
        val url = "https://img.src-book.com/placeholder/blank.gif"
        val v = provider.siftImageUrl(ctx(ContentGate.Kind.IMAGE_URL), url)
        assertTrue(v is ContentGate.Verdict.Review)
        assertEvidence(v, "IM_PLACEHOLDER", ContentGate.Kind.IMAGE_URL)
    }

    @Test
    fun `redirect chain image goes review`() {
        val url = "https://go.src-book.com/link?url=https://ad.example.com/banner.png"
        val v = provider.siftImageUrl(ctx(ContentGate.Kind.IMAGE_URL), url)
        assertTrue(v is ContentGate.Verdict.Review)
        assertEvidence(v, "IM_SUSPECT_REDIRECT", ContentGate.Kind.IMAGE_URL)
    }

    @Test
    fun `normal vertical manga image is allowed`() {
        val url = "https://img.src-book.com/comic/1080x1920/1001.jpg"
        val v = provider.siftImageUrl(ctx(ContentGate.Kind.IMAGE_URL), url)
        assertTrue(v is ContentGate.Verdict.Allow)
    }

    @Test
    fun `inline data uri image is allowed`() {
        val url = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUg=="
        val v = provider.siftImageUrl(ctx(ContentGate.Kind.IMAGE_URL), url)
        assertTrue(v is ContentGate.Verdict.Allow)
    }

    @Test
    fun `normal cover image is allowed`() {
        val url = "https://img.src-book.com/book/cover.jpg"
        val v = provider.siftImageUrl(ctx(ContentGate.Kind.IMAGE_URL), url)
        assertTrue(v is ContentGate.Verdict.Allow)
    }

    // endregion

    // region MEDIA_URL

    @Test
    fun `javascript media address drops`() {
        val url = "javascript:alert(1)"
        val v = provider.siftMediaUrl(ctx(ContentGate.Kind.MEDIA_URL), url)
        assertTrue(v is ContentGate.Verdict.Drop)
        assertEvidence(v, "MD_BLOCKED_SCHEME", ContentGate.Kind.MEDIA_URL)
    }

    @Test
    fun `cross domain ad segment drops`() {
        val url = "https://adcdn.other.com/ads/seg0.ts"
        val v = provider.siftMediaUrl(ctx(ContentGate.Kind.MEDIA_URL), url)
        assertTrue(v is ContentGate.Verdict.Drop)
        assertEvidence(v, "MD_AD_SEGMENT", ContentGate.Kind.MEDIA_URL)
    }

    @Test
    fun `m3u8 playlist with ad segment drops`() {
        val playlist = """
            #EXTM3U
            #EXT-X-AD:1
            #EXTINF:10, ad
            https://cdn.src-book.com/ads/seg.ts
        """.trimIndent()
        val v = provider.siftMediaUrl(ctx(ContentGate.Kind.MEDIA_URL), playlist)
        assertTrue(v is ContentGate.Verdict.Drop)
        assertEvidence(v, "MD_AD_SEGMENT", ContentGate.Kind.MEDIA_URL)
    }

    @Test
    fun `jump page media url goes review`() {
        val url = "https://jump.src-book.com/redirect?url=https://ad.net/x"
        val v = provider.siftMediaUrl(ctx(ContentGate.Kind.MEDIA_URL), url)
        assertTrue(v is ContentGate.Verdict.Review)
        assertEvidence(v, "MD_JUMP_PAGE_URL", ContentGate.Kind.MEDIA_URL)
    }

    @Test
    fun `unknown protocol media goes review`() {
        val url = "rtmp://stream.src-book.com/live/1"
        val v = provider.siftMediaUrl(ctx(ContentGate.Kind.MEDIA_URL), url)
        assertTrue(v is ContentGate.Verdict.Review)
        assertEvidence(v, "MD_UNKNOWN_PROTOCOL", ContentGate.Kind.MEDIA_URL)
    }

    @Test
    fun `normal m3u8 playlist is allowed`() {
        val url = "https://cdn.src-book.com/video/playlist.m3u8"
        val v = provider.siftMediaUrl(ctx(ContentGate.Kind.MEDIA_URL), url)
        assertTrue(v is ContentGate.Verdict.Allow)
    }

    @Test
    fun `normal audio mp3 is allowed`() {
        val url = "https://cdn.src-book.com/audio/01.mp3"
        val v = provider.siftMediaUrl(ctx(ContentGate.Kind.MEDIA_URL), url)
        assertTrue(v is ContentGate.Verdict.Allow)
    }

    // endregion

    private companion object {
        /** 超长单行阈值以上，确保命中 CH_LONG_LINE。 */
        const val LONG_LINE = 2001
    }
}
