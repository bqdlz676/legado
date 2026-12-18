package io.legado.app.core.search.defaults

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * NAV-SEARCH-01 搜索页离线默认数据内核单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源：断网仍返最近阅读 / 历史 / 热门；清历史后空态卡非空白；空结果三要素；
 * 默认数据缺失 / 坏 JSON 回落占位框；空查询与非空查询分流；空列表 / null 不崩；
 * 三态互斥；历史去重与上限；热门为空回退最近阅读；offline=false 不影响；合法 JSON 解析。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class SearchDefaultsKernelTest {

    private fun sampleHistory() = listOf(
        HistoryEntry("红楼梦", 3L),
        HistoryEntry("西游记", 2L),
        HistoryEntry("三国演义", 1L),
    )

    private fun sampleRecent() = listOf(
        RecentBookEntry("b1", "红楼梦", "曹雪芹", "第 12 回", 9L),
        RecentBookEntry("b2", "西游记", "吴承恩", "第 3 回", 8L),
    )

    private fun sampleHot() = listOf(HotEntry("论语", "国学"), HotEntry("唐诗"))

    @Test
    fun `断网仍返回最近阅读历史热门三组`() {
        // 红点：离线分支把本地内置组清空，或断网直接出空白 / 占位框。
        val state = SearchPageStateBuilder.build(
            query = "", offline = true,
            history = sampleHistory(), recent = sampleRecent(), hot = sampleHot(),
        )
        assertTrue(state is SearchPageState.Content)
        val content = state as SearchPageState.Content
        assertEquals(2, content.defaults.recent.size)
        assertEquals(3, content.defaults.history.size)
        assertEquals(2, content.defaults.hot.size)
    }

    @Test
    fun `清历史后为空态卡且不是空白态`() {
        // 红点：全空时返回空白态（无标识无引导），或误出占位框。
        val state = SearchPageStateBuilder.build(
            query = "", offline = false,
            history = emptyList(), recent = emptyList(), hot = emptyList(),
        )
        assertTrue(state is SearchPageState.EmptyCard)
        val card = (state as SearchPageState.EmptyCard).card
        assertEquals(SearchEmptyKind.HISTORY_CLEARED, card.kind)
        assertTrue(card.guide.isNotBlank())
        assertTrue(card.copy.reason.isNotBlank())
        assertTrue(card.copy.action.isNotBlank())
        assertTrue(card.copy.alternative.isNotBlank())
    }

    @Test
    fun `空结果给可行动文案三要素`() {
        // 红点：NOT_FOUND 文案缺原因 / 动作 / 替代任一项，或三要素为空串。
        val state = SearchPageStateBuilder.build(
            query = "不存在的书", offline = false,
            history = sampleHistory(), recent = sampleRecent(), hot = sampleHot(),
        )
        assertTrue(state is SearchPageState.EmptyCard)
        val empty = state as SearchPageState.EmptyCard
        assertEquals(SearchEmptyKind.NOT_FOUND, empty.card.kind)
        assertEquals("不存在的书", empty.query)
        assertTrue(empty.card.copy.reason.isNotBlank())
        assertTrue(empty.card.copy.action.isNotBlank())
        assertTrue(empty.card.copy.alternative.isNotBlank())
    }

    @Test
    fun `内置热门 JSON 空白缺失回落占位输入框`() {
        // 红点：默认数据缺失时白屏 / 抛异常，或占位框 placeholder 为空。
        val state = SearchPageStateBuilder.build(
            query = "", offline = true,
            history = sampleHistory(), recent = sampleRecent(), hot = emptyList(),
            builtInHotJson = "",
        )
        assertTrue(state is SearchPageState.Placeholder)
        val input = (state as SearchPageState.Placeholder).input
        assertTrue(input.placeholder.isNotBlank())
        assertTrue(input.enabled)
        assertFalse(input.readonly)
    }

    @Test
    fun `坏 JSON 回落占位输入框且不抛异常`() {
        // 红点：坏 JSON 直接抛异常中断装配；或占位框不可输入。
        val decoded = HotJsonDecoder.decode("{{{坏 json 未闭合")
        assertEquals(null, decoded)
        val state = SearchPageStateBuilder.build(
            query = "红楼梦", offline = true,
            history = emptyList(), recent = emptyList(), hot = emptyList(),
            builtInHotJson = "{\"term\": 未闭合",
        )
        assertTrue(state is SearchPageState.Placeholder)
        val input = (state as SearchPageState.Placeholder).input
        assertTrue(input.enabled)
        assertFalse(input.readonly)
        assertTrue(input.placeholder.isNotBlank())
    }

    @Test
    fun `空查询与非空查询状态分流`() {
        // 红点：空查询误出 NOT_FOUND 空态；非空查询误带默认面板列表。
        val blank = SearchPageStateBuilder.build(
            query = "  ", offline = false,
            history = sampleHistory(), recent = sampleRecent(), hot = sampleHot(),
        )
        assertTrue(blank is SearchPageState.Content)

        val queried = SearchPageStateBuilder.build(
            query = "红楼梦", offline = false,
            history = sampleHistory(), recent = sampleRecent(), hot = sampleHot(),
        )
        assertTrue(queried is SearchPageState.EmptyCard)
        assertEquals(SearchEmptyKind.NOT_FOUND, (queried as SearchPageState.EmptyCard).card.kind)
    }

    @Test
    fun `空列表与 null 入参不崩`() {
        // 红点：null / 空表触发 NPE 或过滤异常。
        val provider = SearchDefaultsProvider()
        val assembled = provider.assemble(null, null, null, offline = true)
        assertTrue(assembled.recent.isEmpty())
        assertTrue(assembled.history.isEmpty())
        assertTrue(assembled.hot.isEmpty())

        val state = SearchPageStateBuilder.build(
            query = "", offline = true,
            history = emptyList(), recent = emptyList(), hot = emptyList(),
        )
        assertTrue(state is SearchPageState.EmptyCard)
        assertEquals(SearchEmptyKind.OFFLINE_EMPTY, (state as SearchPageState.EmptyCard).card.kind)
    }

    @Test
    fun `三态互斥`() {
        // 红点：一个状态同时携带两类 payload，或 sealed 分支互相穿透。
        val content = SearchPageStateBuilder.build(
            "", offline = true, sampleHistory(), sampleRecent(), sampleHot(),
        )
        val empty = SearchPageStateBuilder.build(
            "书", offline = true, sampleHistory(), sampleRecent(), sampleHot(),
        )
        val placeholder = SearchPageStateBuilder.build(
            "", offline = true, emptyList(), emptyList(), emptyList(), builtInHotJson = "坏",
        )

        assertTrue(content is SearchPageState.Content)
        assertFalse(content is SearchPageState.EmptyCard)
        assertFalse(content is SearchPageState.Placeholder)

        assertTrue(empty is SearchPageState.EmptyCard)
        assertFalse(empty is SearchPageState.Content)
        assertFalse(empty is SearchPageState.Placeholder)

        assertTrue(placeholder is SearchPageState.Placeholder)
        assertFalse(placeholder is SearchPageState.Content)
        assertFalse(placeholder is SearchPageState.EmptyCard)
    }

    @Test
    fun `历史去重并按上限保留最近`() {
        // 红点：重复词未去重；超上限未截断；可配置上限被忽略。
        val raw = mutableListOf<HistoryEntry>()
        repeat(25) { raw.add(HistoryEntry("词$it", it.toLong())) }
        raw.add(HistoryEntry("词0", 999L)) // 重复词，应保留首次（最近在前）

        val defaultProvider = SearchDefaultsProvider()
        val capped = defaultProvider.normalizeHistory(raw)
        assertEquals(20, capped.size)
        assertEquals("词0", capped.first().query)
        assertEquals(1, capped.count { it.query == "词0" })

        val smallProvider = SearchDefaultsProvider(SearchDefaultsConfig(historyCap = 5))
        assertEquals(5, smallProvider.normalizeHistory(raw).size)
    }

    @Test
    fun `热门为空离线仍不空白回退最近阅读优先`() {
        // 红点：热门一空整页空白；或最近阅读被热门缺失连带清掉。
        val state = SearchPageStateBuilder.build(
            query = "", offline = true,
            history = emptyList(), recent = sampleRecent(), hot = emptyList(),
        )
        assertTrue(state is SearchPageState.Content)
        val content = state as SearchPageState.Content
        assertEquals(2, content.defaults.recent.size)
        assertTrue(content.defaults.hot.isEmpty())
        assertTrue(content.defaults.history.isEmpty())
    }

    @Test
    fun `offline 标记不影响同输入装配结果`() {
        // 红点：offline=false 分支丢弃本地组，或两态结果不一致。
        val online = SearchPageStateBuilder.build(
            "", offline = false, sampleHistory(), sampleRecent(), sampleHot(),
        )
        val offline = SearchPageStateBuilder.build(
            "", offline = true, sampleHistory(), sampleRecent(), sampleHot(),
        )
        assertTrue(online is SearchPageState.Content)
        assertTrue(offline is SearchPageState.Content)
        val a = online as SearchPageState.Content
        val b = offline as SearchPageState.Content
        assertEquals(a.defaults.recent.size, b.defaults.recent.size)
        assertEquals(a.defaults.history.size, b.defaults.history.size)
        assertEquals(a.defaults.hot.size, b.defaults.hot.size)
    }

    @Test
    fun `合法 JSON 解析字符串与对象混合形态`() {
        // 红点：字符串形态 / 对象形态解析失败，或 tag 字段丢失。
        val list = HotJsonDecoder.decode("""["红楼梦", {"term": "西游记", "tag": "名著"}]""")
        assertNotNull(list)
        assertEquals(2, list!!.size)
        assertEquals("红楼梦", list[0].term)
        assertEquals("", list[0].tag)
        assertEquals("西游记", list[1].term)
        assertEquals("名著", list[1].tag)
    }
}
