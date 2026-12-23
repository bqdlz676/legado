package io.legado.app.model.contentgate

import io.legado.app.model.ContentGate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * MEDIA_URL 媒体探针规则纯 JVM 单测（R62）。
 *
 * 时长只由 [ContentGate.MediaProbe.durationMs] 输入（既有播放器采样）；探针未知时长时
 * 时长规则不生效，回落原 URL 判定，绝不放宽成 Allow。白名单注入返回 false，不触碰
 * CacheManager / appDb，不依赖 Android 运行时。
 */
class MediaProbeRuleProviderTest {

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

    @Test
    fun `short cross-domain clip with sampled duration drops`() {
        val url = "https://cdn.other.com/audio/clip.mp3"
        val probe = ContentGate.MediaProbe(durationMs = 6_000, redirectHops = 0)
        val v = provider.siftMediaUrl(ctx(ContentGate.Kind.MEDIA_URL), url, probe)
        assertTrue(v is ContentGate.Verdict.Drop)
        assertEvidence(v, "MD_SHORT_AD_CLIP", ContentGate.Kind.MEDIA_URL)
    }

    @Test
    fun `same clip without sampled duration falls back to allow without relaxation`() {
        val url = "https://cdn.other.com/audio/clip.mp3"
        val v = provider.siftMediaUrl(ctx(ContentGate.Kind.MEDIA_URL), url, ContentGate.MediaProbe.UNKNOWN)
        // 时长未知：不命中短切片规则，原 URL 判定为正常媒体；不得因新增逻辑判 Drop 以外的放宽。
        assertTrue(v is ContentGate.Verdict.Allow)
    }

    @Test
    fun `ad domain media host drops`() {
        val url = "https://doubleclick.net/promo/clip.mp3"
        val v = provider.siftMediaUrl(ctx(ContentGate.Kind.MEDIA_URL), url, ContentGate.MediaProbe.UNKNOWN)
        assertTrue(v is ContentGate.Verdict.Drop)
        assertEvidence(v, "MD_AD_DOMAIN", ContentGate.Kind.MEDIA_URL)
    }

    @Test
    fun `deep redirect chain goes review`() {
        val url = "https://jump.src-book.com/redirect?url=https://ad.net/x&next=https://ad.net/y"
        val v = provider.siftMediaUrl(ctx(ContentGate.Kind.MEDIA_URL), url, ContentGate.MediaProbe.UNKNOWN)
        assertTrue(v is ContentGate.Verdict.Review)
        assertEvidence(v, "MD_DEEP_REDIRECT_CHAIN", ContentGate.Kind.MEDIA_URL)
    }

    @Test
    fun `long normal media with sampled duration is allowed`() {
        val url = "https://cdn.src-book.com/audio/01.mp3"
        val probe = ContentGate.MediaProbe(durationMs = 180_000, redirectHops = 0)
        val v = provider.siftMediaUrl(ctx(ContentGate.Kind.MEDIA_URL), url, probe)
        assertTrue(v is ContentGate.Verdict.Allow)
    }
}
