package io.legado.app.help.bubble

import io.legado.app.help.chrono.ContextAnchor
import io.legado.app.help.person.ConfidenceTier
import io.legado.app.help.person.PersonDirectory
import io.legado.app.help.person.PersonProfile
import io.legado.app.help.person.PersonSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * W06 · 同场人物 Provider 密封结果分支验收（纯 JVM，JUnit4）。
 *
 * 覆盖：命中（本人 / 别名剔除）、名册未注入（数据不足）、名册空（显式空边界）、
 * 同名歧义、未在册（UnknownPerson → null）、名册称呼查不到档案（保留原称呼不编身份）。
 *
 * 隔离口径：[PersonDirectory] 档案表与 [AppearanceTable] 出场表均为单例内存态、跨用例共享；
 * 本类每用例使用独立 `w06:cp-*` / `w06-cp-*` 前缀，断言按前缀人物读取，不读全表总数。
 */
class CoPresenceProviderTest {

    @Before
    fun setUp() {
        ContextAnchor.reset()
        // 目录是跨测试类共享的单例：先清掉他类合成档案，避免撞名残留把单命中误判成同名歧义。
        PersonDirectory.resetForTest()
        CoPresenceProvider.clearRoster()
    }

    private fun profile(
        id: String,
        name: String,
        aliases: List<String> = emptyList(),
        preferred: Boolean = false,
    ) = PersonProfile(
        personId = id,
        name = name,
        nationality = "合成国",
        identity = "合成身份",
        biography = "合成小传",
        aliases = aliases,
        notableEvent = "合成事迹",
        source = PersonSource.Classic("《合成典籍·合成列传》"),
        tier = ConfidenceTier.L1,
        preferred = preferred,
    )

    // ---------- 1. 命中：名册内他人列入同场名单，本人本名 / 别名剔除 ----------

    @Test
    fun `命中 名册内他人列入同场名单 本人本名与别名剔除`() {
        PersonDirectory.register(
            listOf(
                profile("w06:cp-a1", "同场甲", aliases = listOf("甲氏")),
                profile("w06:cp-a2", "同场乙"),
                profile("w06:cp-a3", "同场丙"),
            ),
        )
        CoPresenceProvider.bindRoster(listOf("同场甲", "同场乙", "同场丙", "甲氏"))

        val result = CoPresenceProvider.resolve("同场甲", ContextAnchor)
        assertTrue("应命中为 Hit", result is CoPresenceResult.Hit)
        val hit = result as CoPresenceResult.Hit

        assertEquals(listOf("同场乙", "同场丙"), hit.others.map { it.display })
        assertEquals("w06:cp-a2", hit.others.first().personId)

        val bubble = CoPresenceProvider.query("同场甲", ContextAnchor)
        assertNotNull(bubble)
        assertEquals("同场甲 · 同场 2 人", bubble!!.headline)
        assertFalse("命中条目不开放联网入口", bubble.allowWebSearch)
    }

    // ---------- 2. 名册未注入：显式数据不足分支，不冒充空名单 ----------

    @Test
    fun `名册未注入 返回 InsufficientRoster 气泡明示数据不足`() {
        PersonDirectory.register(listOf(profile("w06:cp-b1", "同场丁")))

        val result = CoPresenceProvider.resolve("同场丁", ContextAnchor)
        assertTrue("名册未注入应为 InsufficientRoster", result is CoPresenceResult.InsufficientRoster)

        val bubble = CoPresenceProvider.query("同场丁", ContextAnchor)
        assertNotNull("数据不足仍出一张显式气泡，不落 null", bubble)
        assertTrue(bubble!!.body.contains("名册尚未载入"))
        assertEquals(emptyList<BubbleCandidate>(), bubble.candidates)
        assertFalse("数据不足不塞同场假名单", bubble.allowNotebook)
    }

    // ---------- 3. 名册已注入但为空：显式空边界 ----------

    @Test
    fun `名册为空 返回 EmptyRoster 显式空边界 不是数据不足`() {
        PersonDirectory.register(listOf(profile("w06:cp-c1", "同场戊")))
        CoPresenceProvider.bindRoster(emptyList())

        val result = CoPresenceProvider.resolve("同场戊", ContextAnchor)
        assertTrue("名册已加载但为空应为 EmptyRoster", result is CoPresenceResult.EmptyRoster)

        val bubble = CoPresenceProvider.query("同场戊", ContextAnchor)
        assertNotNull(bubble)
        assertTrue(bubble!!.body.contains("可辨人物为零"))
    }

    // ---------- 4. 同名多人且锚点未锁定：歧义分支，不默认命中 ----------

    @Test
    fun `同名多人无优先项且无锚点 返回 Ambiguous 候选全列`() {
        PersonDirectory.register(
            listOf(
                profile("w06:cp-d1", "同名甲"),
                profile("w06:cp-d2", "同名甲"),
            ),
        )
        CoPresenceProvider.bindRoster(listOf("同名甲", "旁证人"))

        val result = CoPresenceProvider.resolve("同名甲", ContextAnchor)
        assertTrue("无锚点多名同名应为 Ambiguous", result is CoPresenceResult.Ambiguous)
        val ambiguous = result as CoPresenceResult.Ambiguous
        assertEquals(2, ambiguous.candidates.size)

        val bubble = CoPresenceProvider.query("同名甲", ContextAnchor)
        assertNotNull(bubble)
        assertTrue(bubble!!.body.contains("同名 2 人"))
        assertEquals(2, bubble.candidates.size)
    }

    // ---------- 5. 未在册称呼：UnknownPerson，query 落 null ----------

    @Test
    fun `未在册称呼 返回 UnknownPerson query 落 null 交链下落`() {
        val result = CoPresenceProvider.resolve("w06:cp-无人", ContextAnchor)
        assertTrue(result is CoPresenceResult.UnknownPerson)
        assertNull(CoPresenceProvider.query("w06:cp-无人", ContextAnchor))
    }

    // ---------- 6. 名册称呼查不到档案：保留原称呼，personId 为 null，不编身份 ----------

    @Test
    fun `名册条目查不到档案 保留原称呼 personId 为 null 不编身份`() {
        PersonDirectory.register(listOf(profile("w06:cp-e1", "同场己")))
        CoPresenceProvider.bindRoster(listOf("同场己", "野称子"))

        val result = CoPresenceProvider.resolve("同场己", ContextAnchor)
        val hit = result as CoPresenceResult.Hit
        assertEquals(1, hit.others.size)
        val other = hit.others.first()
        assertEquals("野称子", other.display)
        assertEquals("野称子", other.query)
        assertNull("查不到档案不发假主键", other.personId)
    }
}
