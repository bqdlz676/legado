package io.legado.app.core.i18n.fallback

import io.legado.app.core.i18n.fallback.ChainLookup.LookupResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [LocaleFallbackChain] / [ChainLookup] / [ChainTrail] / [MissingKeyFallback] 单测。
 * 纯 JVM，只用 org.junit；覆盖逐级剥段、命中级别、未中留痕、键名兜底与归一比对。
 */
class FallbackChainTest {

    /** 1. 标签剥段链：zh-Hans-CN → zh-Hans → zh → en，顺序固定。 */
    @Test
    fun chainPeelsSubtags() {
        val chain = LocaleFallbackChain.buildChain("zh-Hans-CN")
        assertEquals(listOf("zh-hans-cn", "zh-hans", "zh", "en"), chain.ordered)
        assertTrue(!chain.invalid)
    }

    /** 2. 含非法字符标签不猜主语言，链只留缺省标签并标 invalid。 */
    @Test
    fun chainInvalidTag() {
        val chain = LocaleFallbackChain.buildChain("zh!Hans")
        assertTrue(chain.invalid)
        assertEquals(listOf("en"), chain.ordered)
    }

    /** 3. 空标签同样落 invalid 链。 */
    @Test
    fun chainEmptyTagInvalid() {
        val chain = LocaleFallbackChain.buildChain("")
        assertTrue(chain.invalid)
    }

    /** 4. 精确命中落链级 0，文案逐字返回。 */
    @Test
    fun lookupExactHit() {
        val chain = LocaleFallbackChain.buildChain("zh-Hans-CN")
        val result = ChainLookup.lookup(chain, mapOf("zh-hans-cn" to "你好"))
        assertTrue(result is LookupResult.Resolved)
        assertEquals(0, (result as LookupResult.Resolved).hit.level)
    }

    /** 5. 精确 / 区域段未中，主语言段 zh 命中落链级 2。 */
    @Test
    fun lookupPeelPrimary() {
        val chain = LocaleFallbackChain.buildChain("zh-Hans-CN")
        val result = ChainLookup.lookup(chain, mapOf("zh" to "你好（简）"))
        val hit = (result as LookupResult.Resolved).hit
        assertEquals(2, hit.level)
        assertEquals("zh", hit.matchedTag)
    }

    /** 6. 前三级未中，缺省语言 en 命中落链级 3。 */
    @Test
    fun lookupDefaultHit() {
        val chain = LocaleFallbackChain.buildChain("zh-Hans-CN")
        val result = ChainLookup.lookup(chain, mapOf("en" to "Hello"))
        assertEquals(3, (result as LookupResult.Resolved).hit.level)
    }

    /** 7. 全链未中落 Miss，带回完整已尝试链路。 */
    @Test
    fun lookupMiss() {
        val chain = LocaleFallbackChain.buildChain("zh-Hans-CN")
        val result = ChainLookup.lookup(chain, mapOf("ja" to "こんにちは"))
        assertTrue(result is LookupResult.Miss)
        assertEquals(4, (result as LookupResult.Miss).attempted.size)
    }

    /** 8. 候选表为空直接 Miss，不抛异常。 */
    @Test
    fun lookupEmptyTableMiss() {
        val chain = LocaleFallbackChain.buildChain("en")
        val result = ChainLookup.lookup(chain, emptyMap())
        assertTrue(result is LookupResult.Miss)
    }

    /** 9. 留痕展开：命中级 HIT，其余 MISS，汇总 hit 为真。 */
    @Test
    fun trailHitStatuses() {
        val chain = LocaleFallbackChain.buildChain("zh")
        val result = ChainLookup.lookup(chain, mapOf("zh" to "在"))
        val trail = ChainTrail.fromLookup(chain, result)
        assertTrue(trail.hit)
        assertEquals(1, trail.records.count { it.status == ChainTrail.Status.HIT })
    }

    /** 10. 兜底组合入口命中时出 RESOLVED 口径，上屏候选文案。 */
    @Test
    fun fallbackResolved() {
        val outcome = MissingKeyFallback.resolve(
            key = "greeting",
            localeTag = "zh",
            table = mapOf("zh" to "你好"),
        )
        assertEquals(MissingKeyFallback.Outcome.RESOLVED, outcome.outcome)
        assertEquals("你好", outcome.display)
    }

    /** 11. 全缺时回显键名本身，落 KEY_NAME_FALLBACK，留痕完整。 */
    @Test
    fun fallbackKeyName() {
        val outcome = MissingKeyFallback.resolve(
            key = "greeting",
            localeTag = "zh",
            table = emptyMap(),
        )
        assertEquals(MissingKeyFallback.Outcome.KEY_NAME_FALLBACK, outcome.outcome)
        assertEquals("greeting", outcome.display)
    }

    /** 12. 候选键下划线 / 大小写与链标签归一后仍能比对命中。 */
    @Test
    fun caseUnderscoreNormalized() {
        val chain = LocaleFallbackChain.buildChain("zh-Hans")
        val result = ChainLookup.lookup(chain, mapOf("zh_Hans" to "归一命中"))
        assertEquals("归一命中", (result as LookupResult.Resolved).hit.value)
    }

    /** 13. 自定义缺省标签进入链尾，并可被命中。 */
    @Test
    fun customDefaultTag() {
        val chain = LocaleFallbackChain.buildChain("fr", defaultTag = "ja")
        assertEquals("ja", chain.ordered.last())
        val result = ChainLookup.lookup(chain, mapOf("ja" to "やあ"))
        assertTrue(result is LookupResult.Resolved)
    }
}
