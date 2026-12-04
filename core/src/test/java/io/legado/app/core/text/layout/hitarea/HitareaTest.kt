package io.legado.app.core.text.layout.hitarea

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 触控热区内核单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：无效尺寸跳过、禁用不参与仲裁、最小边长回落默认、扩张中心不变、
 * 扩张比钳回、够大不扩、边界收束、0 面积丢弃、距边最近优先、等距取小、kind/id 全序、
 * 未命中返 null、统计与输入一致。每条用例标注「改坏哪条生产规则会让它红」。
 */
class HitareaTest {

    /** 夹具：一个目标；kind 默认 LINK，enabled 默认 true。 */
    private fun target(
        id: String,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        kind: HitKind = HitKind.LINK,
        enabled: Boolean = true,
    ): Target = Target(id, HitRect(x, y, w, h), kind, enabled)

    private fun hit(t: Target): Hit = Hit(t, t.rect)

    @Test
    fun `尺寸宽或高小于等于零判 invalid 跳过`() {
        val zeroW = target("zero-w", 10f, 10f, 0f, 20f)
        val zeroH = target("zero-h", 10f, 10f, 20f, 0f)
        val negW = target("neg-w", 10f, 10f, -4f, 20f)

        assertEquals(HitStatus.INVALID, Expand.expand(zeroW).status)
        assertEquals(HitStatus.INVALID, Expand.expand(zeroH).status)
        assertEquals(HitStatus.INVALID, Expand.expand(negW).status)
        assertEquals(0f, Expand.expand(zeroW).ratio, 1e-6f)
    }

    @Test
    fun `enabled 为 false 标 disabled 且不参与仲裁`() {
        val disabled = target("off", 0f, 0f, 30f, 30f, enabled = false)
        val enabled = target("on", 10f, 10f, 30f, 30f)

        assertEquals(HitStatus.DISABLED, Expand.expand(disabled).status)

        val result = Arbitrate.arbitrate(listOf(hit(disabled), hit(enabled)), 20f, 20f)
        assertEquals(HitStatus.SINGLE, result.status)
        assertEquals("on", result.winner?.target?.id)
    }

    @Test
    fun `minTouchPx 小于等于零回落默认 48`() {
        val t = target("small", 50f, 50f, 20f, 20f)

        val zero = Expand.expand(t, minTouchPx = 0f)
        val negative = Expand.expand(t, minTouchPx = -12f)

        assertEquals(48f, zero.rect.width, 1e-6f)
        assertEquals(48f, zero.rect.height, 1e-6f)
        assertEquals(48f, negative.rect.width, 1e-6f)
    }

    @Test
    fun `扩张后达最小边长且中心点不变`() {
        val t = target("t", 100f, 80f, 16f, 24f)
        val before = t.rect

        val result = Expand.expand(t, minTouchPx = 48f)

        assertTrue(result.rect.width >= 48f && result.rect.height >= 48f)
        assertEquals(before.centerX, result.rect.centerX, 1e-5f)
        assertEquals(before.centerY, result.rect.centerY, 1e-5f)
    }

    @Test
    fun `超最大扩张比钳回并标 capped`() {
        val t = target("tiny", 0f, 0f, 4f, 4f)

        val result = Expand.expand(t, minTouchPx = 48f, maxRatio = 3f)

        assertEquals(HitStatus.CAPPED, result.status)
        assertEquals(3f, result.ratio, 1e-6f)
        assertEquals(12f, result.rect.width, 1e-6f)
        assertEquals(12f, result.rect.height, 1e-6f)
    }

    @Test
    fun `原本边长已达最小尺寸标 already 不扩张`() {
        val t = target("big", 20f, 20f, 60f, 60f)

        val result = Expand.expand(t, minTouchPx = 48f)

        assertEquals(HitStatus.ALREADY, result.status)
        assertEquals(1f, result.ratio, 1e-6f)
        assertEquals(t.rect, result.rect)
    }

    @Test
    fun `越界部分收束回版心并标 clipped`() {
        val bound = HitRect(0f, 0f, 100f, 100f)
        val outside = target("o", 80f, 80f, 40f, 40f)

        val result = Clamp.clamp(outside.rect, bound, outside)

        assertEquals(HitStatus.CLIPPED, result.status)
        assertEquals(80f, result.rect.x, 1e-6f)
        assertEquals(80f, result.rect.y, 1e-6f)
        assertEquals(20f, result.rect.width, 1e-6f)
        assertEquals(20f, result.rect.height, 1e-6f)

        val inside = target("i", 10f, 10f, 30f, 30f)
        assertEquals(HitStatus.VALID, Clamp.clamp(inside.rect, bound, inside).status)
    }

    @Test
    fun `收束后为零面积判 vanished 丢弃并记录原 id`() {
        val bound = HitRect(0f, 0f, 100f, 100f)
        val far = target("far-note", 120f, 120f, 40f, 40f)

        val result = Clamp.clamp(far.rect, bound, far)

        assertEquals(HitStatus.VANISHED, result.status)
        assertEquals("far-note", result.target.id)
        assertTrue(result.rect.width <= 0f || result.rect.height <= 0f)
    }

    @Test
    fun `重叠先取距边最近者等距取面积小者标 smaller`() {
        // 情形一：同落点都在矩形内，内边距更小（离边更近）的宽矩形让步给窄矩形。
        val broad = target("broad", 0f, 0f, 100f, 100f)
        val constricted = target("narrow", 40f, 40f, 20f, 20f)
        val near = Arbitrate.arbitrate(listOf(hit(broad), hit(constricted)), 50f, 50f)
        assertEquals(HitStatus.SMALLER, near.status)
        assertEquals("narrow", near.winner?.target?.id)

        // 情形二：内边距相同，面积小者胜。
        val wide = target("wide", 0f, 0f, 60f, 20f)
        val slim = target("slim", 20f, 0f, 20f, 20f)
        val same = Arbitrate.arbitrate(listOf(hit(wide), hit(slim)), 30f, 10f)
        assertEquals("slim", same.winner?.target?.id)
    }

    @Test
    fun `全序兜底同距同面积按 kind 再按 id 且与输入顺序无关`() {
        val link = target("a-link", 0f, 0f, 20f, 20f, kind = HitKind.LINK)
        val note = target("b-note", 0f, 0f, 20f, 20f, kind = HitKind.NOTEREF)

        val first = Arbitrate.arbitrate(listOf(hit(link), hit(note)), 10f, 10f)
        val reversed = Arbitrate.arbitrate(listOf(hit(note), hit(link)), 10f, 10f)
        assertEquals("a-link", first.winner?.target?.id)
        assertEquals(first.winner?.target?.id, reversed.winner?.target?.id)

        // kind 相同，最后按 id 字典序决胜；两种装配顺序结果一致。
        val rubyA = target("ruby-b", 0f, 0f, 20f, 20f, kind = HitKind.RUBY)
        val rubyB = target("ruby-a", 0f, 0f, 20f, 20f, kind = HitKind.RUBY)
        val byId = Arbitrate.arbitrate(listOf(hit(rubyA), hit(rubyB)), 10f, 10f)
        val byIdReversed = Arbitrate.arbitrate(listOf(hit(rubyB), hit(rubyA)), 10f, 10f)
        assertEquals("ruby-a", byId.winner?.target?.id)
        assertEquals(byId.winner?.target?.id, byIdReversed.winner?.target?.id)
    }

    @Test
    fun `未命中标 miss 返 null 统计与输入一致`() {
        val stats = HitStats()

        val invalid = target("invalid", 0f, 0f, 0f, 10f)
        val disabled = target("disabled", 0f, 0f, 20f, 20f, enabled = false)
        val already = target("already", 0f, 0f, 60f, 60f)
        val capped = target("capped", 0f, 0f, 4f, 4f)
        val clipped = target("clipped", 180f, 180f, 40f, 40f)
        val vanished = target("vanished", 220f, 220f, 40f, 40f)
        val single = target("single", 10f, 10f, 30f, 30f)
        val smallA = target("small-a", 0f, 20f, 60f, 48f)
        val smallB = target("small-b", 20f, 20f, 48f, 48f)
        val bound = HitRect(0f, 0f, 200f, 200f)

        listOf(invalid, disabled, already, capped, clipped, vanished, single, smallA, smallB)
            .forEach { stats.recordTarget(it) }

        val eInvalid = Expand.expand(invalid)
        val eDisabled = Expand.expand(disabled)
        val eAlready = Expand.expand(already)
        val eCapped = Expand.expand(capped, maxRatio = 3f)
        val eClipped = Expand.expand(clipped)
        val eVanished = Expand.expand(vanished)
        val eSingle = Expand.expand(single)
        val eSmallA = Expand.expand(smallA)
        val eSmallB = Expand.expand(smallB)
        listOf(eInvalid, eDisabled, eAlready, eCapped, eClipped, eVanished, eSingle, eSmallA, eSmallB)
            .forEach { stats.recordExpand(it) }

        val cClipped = Clamp.clamp(eClipped.rect, bound, clipped)
        val cVanished = Clamp.clamp(eVanished.rect, bound, vanished)
        val cSingle = Clamp.clamp(eSingle.rect, bound, single)
        val cSmallA = Clamp.clamp(eSmallA.rect, bound, smallA)
        val cSmallB = Clamp.clamp(eSmallB.rect, bound, smallB)
        listOf(cClipped, cVanished, cSingle, cSmallA, cSmallB)
            .forEach { stats.recordClamp(it) }

        stats.retain(cSingle.rect)
        stats.retain(cSmallA.rect)
        stats.retain(cSmallB.rect)

        val miss = Arbitrate.arbitrate(emptyList(), 300f, 300f)
        val singleHit = Arbitrate.arbitrate(listOf(hit(single)), 25f, 25f)
        val smaller = Arbitrate.arbitrate(listOf(hit(smallA), hit(smallB)), 30f, 30f)
        listOf(miss, singleHit, smaller).forEach { stats.recordArbitration(it) }

        assertNull(miss.winner)
        assertEquals(HitStatus.MISS, miss.status)

        val snap = stats.snapshot()
        assertEquals(9, snap.targetCount)
        assertEquals(1, snap.invalidCount)
        assertEquals(1, snap.disabledCount)
        assertEquals(1, snap.cappedCount)
        assertEquals(3, snap.alreadyCount)
        assertEquals(1, snap.clippedCount)
        assertEquals(1, snap.vanishedCount)
        assertEquals(1, snap.singleCount)
        assertEquals(1, snap.smallerCount)
        assertEquals(1, snap.missCount)
        assertTrue(snap.averageArea > 0f)
        assertTrue(snap.maxExpansionRatio > 1f)
    }
}
