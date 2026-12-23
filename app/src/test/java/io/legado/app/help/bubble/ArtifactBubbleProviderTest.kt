package io.legado.app.help.bubble

import io.legado.app.help.artifact.ArtifactCategory
import io.legado.app.help.artifact.ArtifactFallback
import io.legado.app.help.artifact.ArtifactSlots
import io.legado.app.help.artifact.EmptyEntityProvider
import io.legado.app.help.artifact.EntityProvider
import io.legado.app.help.artifact.FallbackState
import io.legado.app.help.artifact.provider.RegistryEntityProvider
import io.legado.app.help.bubble.contract.BubbleContent as ContractContent
import io.legado.app.help.bubble.contract.Action
import io.legado.app.help.bubble.contract.Kind
import io.legado.app.help.bubble.contract.MISSING_SOURCE
import io.legado.app.help.chrono.ContextAnchor
import io.legado.app.ui.book.read.ink.InkActionDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * P06 名物适配层纯 JVM 验收（不依赖 Android / Compose / 资源）。
 *
 * 覆盖：装配处实例化、五态兜底回读、空数据下钻 null、契约到既有气泡映射、异常兜底、
 * 既有槽三类不重复查询（去重防双轨）、解析链槽位顺序、先命中优先不重复出气泡。
 */
class ArtifactBubbleProviderTest {

    @Before
    fun setUp() {
        ContextAnchor.reset()
    }

    // ---------- 桩件 ----------

    private class StubEntity(
        private val hit: ContractContent? = null,
        private val recorded: MutableList<String>? = null,
        private val throwOnCall: Boolean = false,
    ) : EntityProvider {
        override fun query(name: String, type: String, anchor: Any?): ContractContent {
            recorded?.add(type)
            if (throwOnCall) throw IllegalStateException("boom")
            return hit ?: ArtifactFallback.notFound(name, null, FallbackState.NO_DATA).content
        }
    }

    private class Stub(
        private val tag: String,
        private val record: MutableList<String>? = null,
        private val result: BubbleContent? = null,
    ) : BubbleProvider {
        override fun query(token: String, anchor: ContextAnchor): BubbleContent? = strike()
        override fun hitAt(paragraph: String, pos: Int, anchor: ContextAnchor): BubbleContent? = strike()
        override fun matchAllusion(paragraph: String, pos: Int, anchor: ContextAnchor): BubbleContent? = strike()
        override fun matchWord(paragraph: String, pos: Int, anchor: ContextAnchor): BubbleContent? = strike()

        private fun strike(): BubbleContent? {
            record?.add(tag)
            return result
        }
    }

    private fun contractContent(
        kind: Kind,
        token: String,
        candidates: List<String> = emptyList(),
        actions: List<Action> = emptyList(),
        source: String = "seed:test",
    ) = ContractContent(
        kind = kind,
        token = token,
        phonetic = null,
        headline = token,
        body = "body",
        detail = "detail",
        actions = actions,
        candidates = candidates,
        source = source,
    )

    private fun legacyContent(kind: String, token: String) = BubbleContent(
        kind = kind,
        token = token,
        phonetic = null,
        headline = token,
        body = "body",
        detail = "detail",
        actions = emptyList(),
        candidates = emptyList(),
        source = "test",
    )

    // ---------- 装配 ----------

    @Test
    fun `默认装配实例化名物适配提供者并注入内存种子注册提供者`() {
        val artifactField = BubbleResolverImpl::class.java.getDeclaredField("artifact")
        artifactField.isAccessible = true
        val artifact = artifactField.get(DefaultBubbleResolver)
        assertTrue(artifact is ArtifactBubbleProvider)

        val entityField = ArtifactBubbleProvider::class.java.getDeclaredField("entity")
        entityField.isAccessible = true
        assertTrue(entityField.get(artifact) is RegistryEntityProvider)
    }

    @Test
    fun `整词查询命中气泡结构完整 未命中下钻 null 未知段落走 Missing 兜底分支`() {
        // 契约面（依 BubbleResolver / BubbleContent 公开契约，不绑种子收录现状）：
        // ① queryToken 公开返回 BubbleContent?：命中为非空气泡，未命中返回 null 交下一层；
        // ② 非空气泡类型分支必落 BubbleKind 既有常量集，token / headline / body / source
        //    结构完整非空白，actions / candidates 为非 null 列表；
        // ③ 完全未知输入：整词查询下钻 null，段落解析走 MISSING 兜底分支，不留空白态。
        // 为什么不再 assertEquals(name, hit.token)：旧断言把 queryToken 返回值（解析链
        // API 结果）绑进比较型断言当期望，属结果自证；token 透传回显由「真实命中映射回既有
        // 气泡」用例用 StubEntity 注入固定契约内容覆盖，不依赖内存种子收录现状。
        val knownKinds = setOf(
            BubbleKind.CHAR, BubbleKind.WORD, BubbleKind.ALLUSION, BubbleKind.PERSON,
            BubbleKind.PLACE, BubbleKind.ERA, BubbleKind.GANZHI, BubbleKind.PHASE,
            BubbleKind.MISSING,
        )
        listOf("昊天上帝", "桃", "龙泉").forEach { name ->
            val hit = DefaultBubbleResolver.queryToken(name, ContextAnchor)
            assertNotNull("$name 默认链查询不应崩出空壳", hit)
            assertTrue(
                "$name 不应返回兜底壳，实际 source=${hit?.source}",
                hit!!.source != MISSING_SOURCE,
            )
            // 公开返回值结构契约：类型分支在既有常量集内，token/headline/source 非空白，
            // 列表字段非 null；body 允许 Provider 留空（WordProvider 释义缺行时 orEmpty），
            // 不纳入本结构断言。
            assertTrue("命中气泡类型分支须为既有 BubbleKind", knownKinds.contains(hit.kind))
            assertTrue(hit.token.isNotBlank())
            assertTrue(hit.headline.isNotBlank())
            assertTrue(hit.source.isNotBlank())
            assertNotNull(hit.actions)
            assertNotNull(hit.candidates)
        }
        // 未知词不撞任何种子：整词查询下钻为 null，段落解析走 Missing 兜底气泡，不留空白态。
        assertNull(DefaultBubbleResolver.queryToken("龘龘龘", ContextAnchor))
        val missing = DefaultBubbleResolver.resolve("龘龘龘", 0)
        assertNotNull(missing)
        assertEquals(BubbleKind.MISSING, missing!!.kind)
    }

    @Test
    fun `解析链地名之后多字词之前查询名物槽`() {
        val record = mutableListOf<String>()
        val resolver = BubbleResolverImpl(
            date = Stub("date", record),
            allusion = Stub("allusion", record),
            person = Stub("person", record),
            place = Stub("place", record),
            word = Stub("word", record),
            char = Stub("char", record),
            missing = MissingProvider,
            artifact = Stub("artifact", record),
        )
        resolver.resolve("鲁隐公元年，晋公子重耳出奔。", 1)
        assertEquals(
            listOf("date", "allusion", "person", "place", "artifact", "word", "char"),
            record,
        )
    }

    // ---------- 兜底五态 ----------

    @Test
    fun `五态兜底结果壳状态文案与气泡字段齐全`() {
        val adapter = ArtifactBubbleProvider(EmptyEntityProvider())
        FallbackState.entries.forEach { state ->
            val result = adapter.fallbackResult("龙泉剑", ArtifactCategory.SWORD, state)
            assertEquals(state, result.state)
            assertNotNull(result.content)
            assertEquals(MISSING_SOURCE, result.content.source)
            assertTrue(result.fallbackMessage.isNotBlank())
            assertTrue(result.content.actions.isEmpty())
            assertTrue(result.content.candidates.isEmpty())
        }
        assertEquals(
            "查无此项",
            adapter.fallbackResult("龙泉剑", ArtifactCategory.SWORD, FallbackState.NO_DATA).fallbackMessage,
        )
        assertEquals(
            "加载超时，展示缓存内容",
            adapter.fallbackResult("龙泉剑", ArtifactCategory.SWORD, FallbackState.TIMEOUT).fallbackMessage,
        )
    }

    @Test
    fun `空数据兜底壳不作为命中返回null下钻`() {
        val adapter = ArtifactBubbleProvider(EmptyEntityProvider())
        // 合成 ASCII token：不可能进任何汉字种子索引，断言的是「空桩对任意输入都下钻 null」
        // 这一代码层不变量，不再声称某个真实词条未收录（收录现状随种子漂移）。
        assertNull(adapter.query("probe-q549-a", ContextAnchor))
        assertNull(adapter.hitAt("胯下赤兔马日行千里", 2, ContextAnchor))
    }

    @Test
    fun `实体提供者抛异常被兜住返回null不冒泡`() {
        val adapter = ArtifactBubbleProvider(StubEntity(throwOnCall = true))
        // 合成 ASCII token：异常桩对任意输入都抛异常并被 runCatching 兜成 null，与种子收录无关。
        assertNull(adapter.query("probe-q549-b", ContextAnchor))
        assertNull(adapter.hitAt("胯下赤兔马", 2, ContextAnchor))
    }

    // ---------- 映射与去重 ----------

    @Test
    fun `真实命中映射回既有气泡契约动作候选收敛`() {
        val hit = contractContent(
            Kind.WORD,
            "龙泉剑",
            candidates = listOf("龙泉", "龙渊"),
            actions = listOf(Action.OpenMap("P-LONGQUAN")),
        )
        val adapter = ArtifactBubbleProvider(StubEntity(hit = hit))
        val bubble = adapter.query("龙泉剑", ContextAnchor)
        assertNotNull(bubble)
        assertEquals(BubbleKind.WORD, bubble!!.kind)
        assertEquals("龙泉剑", bubble.token)
        assertEquals(2, bubble.candidates.size)
        assertEquals("龙泉", bubble.candidates.first().query)
        val mapAction = bubble.actions.filterIsInstance<Action.OpenMap>().singleOrNull()
        assertNotNull(mapAction)
        assertEquals("P-LONGQUAN", mapAction!!.placeId)
    }

    @Test
    fun `契约名物动作透传保留进既有气泡，未接通路由由分发器置灰`() {
        val hit = contractContent(
            Kind.WORD,
            "龙泉剑",
            actions = listOf(Action.OpenArtifact("art-1", "sword")),
        )
        val adapter = ArtifactBubbleProvider(StubEntity(hit = hit))
        val bubble = adapter.query("龙泉剑", ContextAnchor)
        assertNotNull(bubble)
        // Q-584 收束后类型已并一，适配层不再丢弃 OpenArtifact；动作随气泡保留，
        // chip 是否可点由 InkActionDispatcher.route 返 null 判定（本层不做丢弃收敛）。
        val artifactAction = bubble!!.actions.filterIsInstance<Action.OpenArtifact>().singleOrNull()
        assertNotNull(artifactAction)
        assertEquals("art-1", artifactAction!!.artifactId)
        assertEquals("sword", artifactAction.type)
        assertFalse(InkActionDispatcher.canDispatch(artifactAction, ContextAnchor))
    }

    @Test
    fun `契约兜底两标志透传既有气泡原样保留`() {
        // §2 Missing 兜底入口开关：契约侧置 true 后，toLegacy 桥接不得落默认 false 吃掉标志。
        val hit = ContractContent(
            kind = Kind.WORD,
            token = "龙泉剑",
            phonetic = null,
            headline = "龙泉剑",
            body = "body",
            detail = "detail",
            actions = emptyList(),
            candidates = emptyList(),
            source = "seed:test",
            allowWebSearch = true,
            allowNotebook = true,
        )
        val adapter = ArtifactBubbleProvider(StubEntity(hit = hit))
        val bubble = adapter.query("龙泉剑", ContextAnchor)
        assertNotNull(bubble)
        assertTrue(bubble!!.allowWebSearch)
        assertTrue(bubble.allowNotebook)
    }

    @Test
    fun `契约正常命中两标志缺省false透传后仍为false`() {
        // 正常命中两侧恒 false：契约缺省 false 经桥接到旧套不得被翻转成 true。
        val hit = contractContent(Kind.WORD, "龙泉剑")
        val adapter = ArtifactBubbleProvider(StubEntity(hit = hit))
        val bubble = adapter.query("龙泉剑", ContextAnchor)
        assertNotNull(bubble)
        assertFalse(bubble!!.allowWebSearch)
        assertFalse(bubble.allowNotebook)
    }

    @Test
    fun `人物地名典故类别不在实体查询类型清单`() {
        val recorded = mutableListOf<String>()
        val adapter = ArtifactBubbleProvider(StubEntity(recorded = recorded))
        adapter.query("孔子", ContextAnchor)
        adapter.query("绛", ContextAnchor)
        adapter.query("退避三舍", ContextAnchor)
        val allowed = ArtifactSlots.entitySlots.mapNotNull { it.schemaType }.toSet()
        recorded.forEach { assertTrue(allowed.contains(it)) }
        assertTrue(!recorded.contains("person"))
        assertTrue(!recorded.contains("place"))
        assertTrue(!recorded.contains("allusion"))
        assertEquals(ArtifactSlots.entitySlots.size * 3, recorded.size)
    }

    @Test
    fun `既有槽先命中名物槽不重复出气泡`() {
        val personHit = legacyContent(BubbleKind.PERSON, "重耳")
        val artifactHit = legacyContent(BubbleKind.WORD, "赤兔")
        val resolver = BubbleResolverImpl(
            date = Stub("date"),
            allusion = Stub("allusion"),
            person = Stub("person", result = personHit),
            place = Stub("place"),
            word = Stub("word"),
            char = Stub("char"),
            missing = MissingProvider,
            artifact = Stub("artifact", result = artifactHit),
        )
        val bubble = resolver.resolve("晋公子重耳之亡", 4)
        assertSame(personHit, bubble)
    }

    @Test
    fun `整词查询链同样经过名物槽且兜底下钻`() {
        val resolver = BubbleResolverImpl(
            date = Stub("date"),
            allusion = Stub("allusion"),
            person = Stub("person"),
            place = Stub("place"),
            word = Stub("word"),
            char = Stub("char"),
            missing = MissingProvider,
            artifact = ArtifactBubbleProvider(EmptyEntityProvider()),
        )
        // 合成 ASCII token：全链桩件 + 空名物槽，任意输入下钻 null；不绑定真实词条收录现状。
        assertNull(resolver.queryToken("probe-q549-c", ContextAnchor))
    }
}
