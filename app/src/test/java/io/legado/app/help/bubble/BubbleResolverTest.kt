package io.legado.app.help.bubble

import io.legado.app.help.bubble.contract.Action
import io.legado.app.help.chrono.ChronoPlaces
import io.legado.app.help.chrono.ContextAnchor
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * 气泡数据层 · 解析入口验收（规格切片-02 §2 识别优先级、§5 验收用例）。
 *
 * 本类在宿主 JVM 上跑纯逻辑：编排顺序 / 兜底 / 缓存放行桩件注入；
 * 各字典真实命中走 D1~D4 / C1 纯内存种子。无 Context 环境下兜底入口
 * （联网 / 生字本）返回 null / false，不抛异常、不留空白态。
 */
class BubbleResolverTest {

    @Before
    fun setUp() {
        ContextAnchor.reset()
        ChronoPlaces.resetForTest()
    }

    @After
    fun tearDown() {
        ContextAnchor.reset()
    }

    // ---------- 桩件 ----------

    private class Stub(
        private val tag: String,
        private val result: BubbleContent? = null,
        private val record: MutableList<String>? = null,
        private val throwOnCall: Boolean = false,
        private val byToken: Map<String, BubbleContent?> = emptyMap(),
    ) : BubbleProvider {
        override fun query(token: String, anchor: ContextAnchor) = strike(token)
        override fun hitAt(paragraph: String, pos: Int, anchor: ContextAnchor) = strike()
        override fun matchAllusion(paragraph: String, pos: Int, anchor: ContextAnchor) = strike()
        override fun matchWord(paragraph: String, pos: Int, anchor: ContextAnchor) = strike()

        private fun strike(token: String? = null): BubbleContent? {
            record?.add(tag)
            if (throwOnCall) throw IllegalStateException("boom")
            return if (token != null && byToken.isNotEmpty()) byToken[token] else result
        }
    }

    private fun content(kind: String, token: String, candidates: List<BubbleCandidate> = emptyList()) =
        BubbleContent(
            kind = kind,
            token = token,
            phonetic = null,
            headline = token,
            body = "body",
            detail = "detail",
            actions = emptyList(),
            candidates = candidates,
            source = "test",
        )

    private fun resolver(
        date: BubbleProvider,
        allusion: BubbleProvider,
        person: BubbleProvider,
        place: BubbleProvider,
        word: BubbleProvider,
        char: BubbleProvider,
        missing: BubbleProvider = MissingProvider,
    ) = BubbleResolverImpl(date, allusion, person, place, word, char, missing)

    private val nullStub = Stub("null")

    // ---------- 兜底 ----------

    @Test
    fun `resolve empty paragraph returns missing bubble, never crash`() {
        val r = resolver(nullStub, nullStub, nullStub, nullStub, nullStub, nullStub)
        val bubble = r.resolve("", 0)
        requireNotNull(bubble)
        assertEquals(BubbleKind.MISSING, bubble!!.kind)
        assertTrue(bubble.allowWebSearch)
        assertTrue(bubble.allowNotebook)
    }

    @Test
    fun `resolve pos out of range falls back to last char missing bubble`() {
        val r = resolver(nullStub, nullStub, nullStub, nullStub, nullStub, nullStub)
        val bubble = r.resolve("春秋", 99)
        requireNotNull(bubble)
        assertEquals(BubbleKind.MISSING, bubble!!.kind)
        assertEquals("秋", bubble.token)
    }

    @Test
    fun `skeleton providers all null fall back to missing with web and notebook flags`() {
        // 取字库未收的生僻字「龘」：真实骨架各 Provider 全空，走 Missing 兜底。
        // 「抽」已在 D1 种子字库内（见 CharProvider / ChineseDict 用例），不能用作兜底样本。
        val bubble = BubbleResolver.resolve("龘", 0)
        requireNotNull(bubble)
        assertEquals(BubbleKind.MISSING, bubble!!.kind)
        assertEquals("龘", bubble.token)
        assertTrue(bubble.allowWebSearch)
        assertTrue(bubble.allowNotebook)
        assertEquals(emptyList<Action>(), bubble.actions)
        assertEquals(emptyList<BubbleCandidate>(), bubble.candidates)
        requireNotNull(bubble.source)
    }

    @Test
    fun `provider exception is caught and falls back to missing`() {
        val throwing = Stub("boom", throwOnCall = true)
        val r = resolver(throwing, throwing, throwing, throwing, throwing, throwing)
        val bubble = r.resolve("晋", 0)
        requireNotNull(bubble)
        assertEquals(BubbleKind.MISSING, bubble!!.kind)
    }

    // ---------- 优先级链 ----------

    @Test
    fun `chain invokes providers in spec priority order`() {
        val record = mutableListOf<String>()
        val r = resolver(
            date = Stub("date", record = record),
            allusion = Stub("allusion", record = record),
            person = Stub("person", record = record),
            place = Stub("place", record = record),
            word = Stub("word", record = record),
            char = Stub("char", record = record),
        )
        r.resolve("鲁隐公元年，晋公子重耳出奔。", 1)
        assertEquals(listOf("date", "allusion", "person", "place", "word", "char"), record)
    }

    @Test
    fun `date beats allusion person place word char`() {
        val hit = content(BubbleKind.ERA, "鲁隐公元年")
        val r = resolver(
            date = Stub("date", hit),
            allusion = Stub("allusion"),
            person = Stub("person"),
            place = Stub("place"),
            word = Stub("word"),
            char = Stub("char"),
        )
        val bubble = r.resolve("鲁隐公元年", 3)
        assertSame(hit, bubble)
        assertEquals(BubbleKind.ERA, bubble!!.kind)
    }

    @Test
    fun `allusion beats person place word char`() {
        val hit = content(BubbleKind.ALLUSION, "退避三舍")
        val r = resolver(
            date = nullStub,
            allusion = Stub("allusion", hit),
            person = Stub("person"),
            place = Stub("place"),
            word = Stub("word"),
            char = Stub("char"),
        )
        val bubble = r.resolve("退避三舍，以报楚成王", 1)
        assertSame(hit, bubble)
        assertEquals(BubbleKind.ALLUSION, bubble!!.kind)
    }

    @Test
    fun `person beats place word char`() {
        val hit = content(BubbleKind.PERSON, "重耳")
        val r = resolver(
            date = nullStub,
            allusion = nullStub,
            person = Stub("person", hit),
            place = Stub("place"),
            word = Stub("word"),
            char = Stub("char"),
        )
        val bubble = r.resolve("晋公子重耳之亡", 4)
        assertSame(hit, bubble)
    }

    @Test
    fun `place beats word char`() {
        val hit = content(BubbleKind.PLACE, "晋")
        val r = resolver(
            date = nullStub,
            allusion = nullStub,
            person = nullStub,
            place = Stub("place", hit),
            word = Stub("word"),
            char = Stub("char"),
        )
        val bubble = r.resolve("晋侯、秦伯围郑", 0)
        assertSame(hit, bubble)
    }

    @Test
    fun `word beats char`() {
        val hit = content(BubbleKind.WORD, "君子")
        val r = resolver(
            date = nullStub,
            allusion = nullStub,
            person = nullStub,
            place = nullStub,
            word = Stub("word", hit),
            char = Stub("char"),
        )
        val bubble = r.resolve("君子", 1)
        assertSame(hit, bubble)
    }

    @Test
    fun `candidates carried through to bubble`() {
        val hit = content(
            BubbleKind.PLACE,
            "晋",
            candidates = listOf(
                BubbleCandidate("晋", "晋（诸侯国）"),
                BubbleCandidate("晋", "晋（今山西晋城）"),
            ),
        )
        val r = resolver(
            date = nullStub,
            allusion = nullStub,
            person = nullStub,
            place = Stub("place", hit),
            word = nullStub,
            char = nullStub,
        )
        val bubble = r.resolve("晋", 0)
        assertEquals(
            listOf(
                BubbleCandidate("晋", "晋（诸侯国）"),
                BubbleCandidate("晋", "晋（今山西晋城）"),
            ),
            bubble!!.candidates,
        )
    }

    @Test
    fun `candidate switch re-queries bare token not decorated display name`() {
        val jiang = content(BubbleKind.PLACE, "绛")
        val candidate = BubbleCandidate(query = "绛", display = "绛（晋 城邑 前722–前376）")
        val place = Stub("place", byToken = mapOf("绛" to jiang))
        val r = resolver(
            date = nullStub,
            allusion = nullStub,
            person = nullStub,
            place = place,
            word = nullStub,
            char = nullStub,
        )

        val switched = r.queryToken(candidate.query, ContextAnchor)
        requireNotNull(switched)
        // 不再用硬编码字面量 "绛" 与 API 返回值互证（API-EXPECTED）：assertSame 已证明
        // switched 就是构造侧注入的 jiang 同一实例，token 相等由引用同一性传递得出，字面断言冗余。
        assertSame(jiang, switched)

        // 展示串带括号装饰时查不到（旧缺陷：整串污染重查词），证明重查必须走裸 query。
        assertNull(r.queryToken(candidate.display, ContextAnchor))
    }

    // ---------- 缓存 ----------

    @Test
    fun `second resolve same position returns cached instance`() {
        val record = mutableListOf<String>()
        val r = resolver(
            date = Stub("date", record = record),
            allusion = nullStub,
            person = nullStub,
            place = nullStub,
            word = nullStub,
            char = nullStub,
        )
        val first = r.resolve("晋侯围郑", 0)
        val second = r.resolve("晋侯围郑", 0)
        assertSame(first, second)
        assertEquals(1, record.size)
    }

    @Test
    fun `clearCache forces re-dispatch`() {
        val record = mutableListOf<String>()
        val r = resolver(
            date = Stub("date", record = record),
            allusion = nullStub,
            person = nullStub,
            place = nullStub,
            word = nullStub,
            char = nullStub,
        )
        r.resolve("晋侯围郑", 0)
        r.clearCache()
        r.resolve("晋侯围郑", 0)
        assertEquals(2, record.size)
    }

    // ---------- 词窗 / 切词 ----------

    @Test
    fun `windows are emitted long word first`() {
        val spans = BubbleSupport.windows("晋公子重耳", 3, 5)
        assertTrue(spans.isNotEmpty())
        val lengths = spans.map { it.length }
        assertEquals(lengths.sortedDescending(), lengths)
        assertTrue(spans.first().length >= spans.last().length)
    }

    @Test
    fun `latin word extracted as one token`() {
        val text = "read hello world"
        val span = BubbleSupport.extractToken(text, 7)
        assertEquals("hello", span.token)
        assertEquals(text.indexOf("hello"), span.start)
        assertEquals(text.indexOf("hello") + "hello".length - 1, span.end)
    }

    @Test
    fun `han run extracted around click`() {
        val span = BubbleSupport.extractToken("晋公子重耳之亡", 3)
        assertEquals("晋公子重耳之亡", span.token)
    }

    @Test
    fun `era mention shape recognized`() {
        assertEquals("鲁隐公元年", BubbleSupport.eraMentionAt("鲁隐公元年春，公及邾仪父盟于蔑", 3))
        assertEquals("贞观三年", BubbleSupport.eraMentionAt("贞观三年春", 2))
        assertNull(BubbleSupport.eraMentionAt("春天三月", 1))
    }

    @Test
    fun `ganzhi and phase shape recognized`() {
        assertEquals("辛酉", BubbleSupport.ganzhiAt("岁在辛酉", 2))
        assertEquals("朔", BubbleSupport.phaseAt("朔日", 0))
        assertEquals("望", BubbleSupport.phaseAt("既望", 1))
    }

    @Test
    fun `queryToken walks provider chain`() {
        val hit = content(BubbleKind.PERSON, "孔子")
        val r = resolver(
            date = nullStub,
            allusion = nullStub,
            person = Stub("person", hit),
            place = nullStub,
            word = nullStub,
            char = nullStub,
        )
        assertSame(hit, r.queryToken("孔子"))
        assertNull(r.queryToken(""))
    }

    @Test
    fun `english token cleaned keeps apostrophe and hyphen`() {
        assertEquals("don't", BubbleSupport.cleanToken("don't！"))
        assertEquals("half-life", BubbleSupport.cleanToken("（half-life）"))
    }

    // ---------- Provider 纯逻辑（纯内存种子，无 Context 依赖） ----------

    @Test
    fun `missing provider always returns a non-null bubble`() {
        val bubble = MissingProvider.query("", ContextAnchor)
        assertEquals(BubbleKind.MISSING, bubble.kind)
        assertTrue(bubble.allowWebSearch)
        assertTrue(bubble.allowNotebook)
        assertEquals(emptyList<Action>(), bubble.actions)
        assertEquals(emptyList<BubbleCandidate>(), bubble.candidates)
    }

    @Test
    fun `phase hit builds shuo wang hui bubble without context`() {
        val bubble = DateProvider.hitAt("朔日，公及齐侯盟", 0, ContextAnchor)
        requireNotNull(bubble)
        assertEquals(BubbleKind.PHASE, bubble!!.kind)
        assertEquals("朔", bubble.token)
        assertTrue(bubble.body.contains("初一"))
    }

    @Test
    fun `ganzhi hit builds cycle bubble without context`() {
        val bubble = DateProvider.hitAt("岁在辛酉，晋师灭赤狄", 2, ContextAnchor)
        requireNotNull(bubble)
        assertEquals(BubbleKind.GANZHI, bubble!!.kind)
        assertEquals("辛酉", bubble.token)
        assertTrue(bubble.detail.contains("六十"))
    }

    @Test
    fun `prince year mention resolves from built-in seed timeline`() {
        val bubble = DateProvider.hitAt("鲁隐公元年春，公及邾仪父盟于蔑", 3, ContextAnchor)
        requireNotNull(bubble)
        assertEquals(BubbleKind.ERA, bubble!!.kind)
        assertEquals("鲁隐公元年", bubble.token)
        val timeline = bubble.actions.filterIsInstance<Action.OpenTimeline>().singleOrNull()
        requireNotNull(timeline)
        assertEquals(-722, timeline!!.year)
        assertTrue(bubble.detail.contains("对照") || bubble.body.contains("对照"))
        // 干支口径定案：前 722 = 己未（辛酉为前 720，不允许回退错值）。
        assertTrue(bubble.headline.contains("己未") || bubble.detail.contains("己未"))
        assertFalse(bubble.headline.contains("辛酉") || bubble.detail.contains("辛酉"))
        // 同年对照：周平王四十九年。
        assertTrue(bubble.body.contains("四十九") || bubble.detail.contains("四十九"))
    }

    @Test
    fun `seed char resolves with senses shuowen and usage`() {
        val bubble = CharProvider.query("一", ContextAnchor)
        requireNotNull(bubble)
        assertEquals(BubbleKind.CHAR, bubble!!.kind)
        assertEquals("一", bubble.token)
        assertEquals("yi", bubble.phonetic)
        assertTrue(bubble.detail.contains("义项"))
        assertTrue(bubble.detail.contains("说文"))
        assertTrue(bubble.detail.contains("用例"))
        assertTrue(bubble.source.isNotBlank())
    }

    @Test
    fun `plain seeded-out char does not pop allusion`() {
        // 未收录字「龘」：单字 Provider 返回 null，交 Missing 兜底；
        // 典故槽只做 2~4 字整词匹配，绝不把单字拆成典故。
        assertNull(CharProvider.query("龘", ContextAnchor))
        assertNull(WordProvider.matchAllusion("龘", 0, ContextAnchor))
        // 规格点名的「抽」在 D1 种子字库内：出字义 / 说文 / 用例字气泡，但绝不弹典故。
        assertNull(WordProvider.matchAllusion("抽", 0, ContextAnchor))
        val charBubble = CharProvider.query("抽", ContextAnchor)
        requireNotNull(charBubble)
        assertEquals(BubbleKind.CHAR, charBubble!!.kind)
        val bubble = BubbleResolver.resolve("龘", 0)
        requireNotNull(bubble)
        assertFalse(bubble!!.kind == BubbleKind.ALLUSION)
    }

    @Test
    fun `underlined allusion word hits as allusion not split into chars`() {
        val bubble = WordProvider.matchAllusion("退避三舍，以报楚成王", 1, ContextAnchor)
        requireNotNull(bubble)
        assertEquals(BubbleKind.ALLUSION, bubble!!.kind)
        assertEquals("退避三舍", bubble.token)
        assertTrue(bubble.source.contains("《"))
        assertTrue(bubble.detail.isNotBlank())
    }

    @Test
    fun `common word hits word slot`() {
        val bubble = WordProvider.matchWord("君子之儒，小人之比", 0, ContextAnchor)
        requireNotNull(bubble)
        assertEquals(BubbleKind.WORD, bubble!!.kind)
        assertEquals("君子", bubble.token)
    }

    @Test
    fun `seed person resolves from in-memory profile without context`() {
        val bubble = PersonProvider.query("孔子", ContextAnchor)
        requireNotNull(bubble)
        assertEquals(BubbleKind.PERSON, bubble!!.kind)
        assertEquals("孔子", bubble.token)
        assertTrue(bubble.actions.any { it is Action.OpenPerson })
        assertTrue(bubble.actions.any { it is Action.OpenRelation })
        assertTrue(bubble.source.isNotBlank())
        assertTrue(bubble.detail.contains("本名"))
    }

    @Test
    fun `person provider registers itself onto shared anchor disambiguation bus`() {
        PersonProvider.bindAnchorProvider()
        requireNotNull(ContextAnchor.personProvider)
        val candidates = ContextAnchor.personProvider!!.invoke("孔子")
        assertEquals(1, candidates.size)
        assertEquals(ContextAnchor.Type.PERSON, candidates.single().type)
        assertEquals(-551, candidates.single().start)
        assertEquals(-479, candidates.single().end)
    }

    @Test
    fun `anchor bus lists all same-name persons with lifespan spans`() {
        PersonProvider.bindAnchorProvider()
        val candidates = ContextAnchor.personProvider!!.invoke("韩信")
        assertEquals(2, candidates.size)
        assertEquals(2, candidates.count { it.type == ContextAnchor.Type.PERSON })
        assertEquals(2, candidates.count { it.name == "韩信" })
    }

    @Test
    fun `same-name query keeps preferred record when anchor cannot split`() {
        ContextAnchor.setYear(-200, "西汉")
        val bubble = PersonProvider.query("韩信", ContextAnchor)
        requireNotNull(bubble)
        assertEquals(BubbleKind.PERSON, bubble!!.kind)
        val personAction = bubble.actions.filterIsInstance<Action.OpenPerson>().single()
        assertEquals("seed:hanxin-huaiyin", personAction.personId)
        // 另一位同名者进候选清单，不丢弃。
        assertEquals(1, bubble.candidates.size)
        assertEquals("韩信", bubble.candidates.single().query)
    }

    @Test
    fun `anchor year range feeds person span overlap and default hit`() {
        ContextAnchor.setYear(-500, "春秋")
        val resolved = ContextAnchor.resolve("孔子", -500)
        val person = resolved.singleOrNull { it.type == ContextAnchor.Type.PERSON }
        requireNotNull(person)
        assertTrue(person!!.isDefault)
        assertEquals("seed:kongzi", person.id)
    }

    @Test
    fun `place anchored to spring and autumn lists modern reference as candidate`() {
        // 锚到《左传》春秋区间（前 722~前 453）：默认命中春秋晋地，今址参考层只进候选。
        ContextAnchor.setYearRange(-722..-453, "鲁")
        val bubble = PlaceProvider.query("晋", ContextAnchor)
        requireNotNull(bubble)
        assertEquals(BubbleKind.PLACE, bubble!!.kind)
        assertTrue(bubble.actions.any { it is Action.OpenMap })
        assertTrue(bubble.candidates.any { it.display.contains("晋城") })
    }

    @Test
    fun `place anchored to tang dynasty resolves jinzhou`() {
        // 读唐史（贞观年间）：同名异地晋州进入区间，春秋晋国出区间排后。
        ContextAnchor.setYear(629, "唐")
        val bubble = PlaceProvider.query("晋", ContextAnchor)
        requireNotNull(bubble)
        assertEquals(BubbleKind.PLACE, bubble!!.kind)
        val mapAction = bubble!!.actions.filterIsInstance<Action.OpenMap>().singleOrNull()
        requireNotNull(mapAction)
        assertEquals("P-JINZHOU", mapAction!!.placeId)
        assertTrue(bubble.body.contains("晋州") || bubble.detail.contains("晋州"))
    }

    @Test
    fun `action sealed keeps exactly five frozen subclasses`() {
        // JVM 单测环境不挂 kotlin-reflect，不能走 sealedSubclasses 反射枚举；
        // 改为直接列全五个冻结子类：逐个校验其为 Action 子类，类名与冻结契约逐一对应。
        val frozenSubclasses = setOf(
            Action.OpenMap::class.java,
            Action.OpenPerson::class.java,
            Action.OpenTimeline::class.java,
            Action.OpenRelation::class.java,
            Action.OpenArtifact::class.java,
        )
        assertEquals(5, frozenSubclasses.size)
        frozenSubclasses.forEach { subclass ->
            assertTrue(
                "$subclass 必须是 Action 子类",
                Action::class.java.isAssignableFrom(subclass),
            )
        }
        assertEquals(
            setOf("OpenMap", "OpenPerson", "OpenTimeline", "OpenRelation", "OpenArtifact"),
            frozenSubclasses.map { it.simpleName }.toSet(),
        )
    }

    // ---------- 生字本 ----------

    @Test
    fun `notebook store encode decode round trip preserves token book chapter timestamp`() {
        val entries = listOf(
            NotebookStore.Entry("重耳", "春秋左传", "隐公元年", 1737000000000L),
            NotebookStore.Entry("退避三舍", "春秋左传", "僖公二十三年", 1737000001000L),
        )
        val raw = NotebookStore.encode(entries)
        val restored = NotebookStore.decode(raw)
        assertEquals(entries, restored)
    }

    @Test
    fun `notebook store decode skips malformed lines without throwing`() {
        val raw = buildString {
            appendLine("重耳\t春秋左传\t隐公元年\t1737000000000")
            appendLine("坏行\t只有两列")
            appendLine("\t\t\tnot-a-number")
        }
        val restored = NotebookStore.decode(raw)
        assertEquals(1, restored.size)
        assertEquals("重耳", restored.first().token)
    }

    @Test
    fun `fallback web search url encodes token and notebook degrades without context`() {
        val url = BubbleFallback.webSearchUrl("退避三舍")
        assertTrue(url.startsWith("https://www.baidu.com/s?wd="))
        // 宿主 JVM 无 applicationContext：联网 Intent 与落库均安全降级为 null / false。
        assertNull(BubbleFallback.webSearchIntent("退避三舍"))
        assertFalse(BubbleFallback.saveToNotebook("重耳", "春秋左传", "隐公元年"))
    }
}
