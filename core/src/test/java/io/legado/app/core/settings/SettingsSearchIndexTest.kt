package io.legado.app.core.settings

import io.legado.app.core.settings.SettingsSearchIndex.MatchTier
import io.legado.app.core.settings.SettingsSearchIndex.MatchZone
import io.legado.app.core.settings.SettingsSearchIndex.SearchHit
import io.legado.app.core.settings.SettingsSearchIndex.SearchVerdict
import io.legado.app.core.settings.SettingsSearchIndex.SettingItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * [SettingsSearchIndex] 设置项搜索与排序单测（纯 JVM，只用 org.junit）。
 *
 * 锁定口径：标题 > 别名 > 说明三域优先级；同域全等 > 连续子串 > 拼音首字母 > 跳字；
 * 全半角与大小写归一；同分按输入序号稳定序；隐藏项参与匹配并标记；空 / 空白 / 超长 /
 * 无命中 / 同键重复 / 10 万级规模各有封闭分支；查询按字面处理不编译正则；同输入两次结果一致。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class SettingsSearchIndexTest {

    /** 夹具：构造一条设置项；别名与隐藏态按需覆盖。 */
    private fun item(
        key: String,
        title: String,
        subtitle: String = "",
        group: String = "默认组",
        aliases: List<String> = emptyList(),
        hidden: Boolean = false,
    ): SettingItem = SettingItem(
        key = key,
        title = title,
        subtitle = subtitle,
        group = group,
        aliases = aliases,
        hiddenByDependency = hidden,
    )

    /** 夹具：从 Matched 结论取命中列表；非 Matched 直接断言失败。 */
    private fun hitsOf(verdict: SearchVerdict): List<SearchHit> {
        assertEquals(true, verdict is SearchVerdict.Matched, "应为 Matched 结论，实际 $verdict")
        return (verdict as SearchVerdict.Matched).hits
    }

    @Test
    fun `empty catalog returns empty catalog verdict with query preserved`() {
        // 红点：空清单被兜底成空 Matched 或抛异常，下面类型与回带查询断言会红。
        val verdict = SettingsSearchIndex.search(emptyList(), "字体")

        assertEquals(true, verdict is SearchVerdict.EmptyCatalog)
        assertEquals("字体", (verdict as SearchVerdict.EmptyCatalog).query)
    }

    @Test
    fun `blank query returns every item sorted by group then input order`() {
        // 红点：空查询走关键词过滤漏项，或分组序未排，下面命中集与次序断言会红。
        val items = listOf(
            item("b", "亮度", group = "B组"),
            item("a", "字体", group = "A组"),
            item("c", "行距", group = "A组"),
        )

        val verdict = SettingsSearchIndex.search(items, "")

        assertEquals(true, verdict is SearchVerdict.BlankQuery)
        val fallback = (verdict as SearchVerdict.BlankQuery).items
        assertEquals("空查询兜底返回全部三项", listOf("a", "c", "b"), fallback.map { it.key })
    }

    @Test
    fun `whitespace only query including full width space falls back to blank query`() {
        // 红点：纯空白（含全角空格）被当成有效关键词去检索，下面 BlankQuery 类型断言会红。
        val items = listOf(item("a", "字体"))

        val verdict = SettingsSearchIndex.search(items, "　 ")

        assertEquals(true, verdict is SearchVerdict.BlankQuery)
        assertEquals(1, (verdict as SearchVerdict.BlankQuery).items.size)
    }

    @Test
    fun `no matching item returns no match verdict`() {
        // 红点：无命中被兜底成空 Matched 或静默返回全部，下面类型断言会红。
        val items = listOf(item("a", "字体"))

        val verdict = SettingsSearchIndex.search(items, "亮度")

        assertEquals(true, verdict is SearchVerdict.NoMatch)
        assertEquals("亮度", (verdict as SearchVerdict.NoMatch).query)
    }

    @Test
    fun `title hit outranks alias hit which outranks subtitle hit`() {
        // 红点：域优先级倒挂（说明 / 别名压过标题），下面名次断言会红。
        val items = listOf(
            item("subtitle-only", "翻页动画", subtitle = "主题相关说明"),
            item("alias-only", "阅读模式", aliases = listOf("主题词")),
            item("title-only", "主题颜色"),
        )

        val hits = hitsOf(SettingsSearchIndex.search(items, "主题"))

        assertEquals("标题命中第一", "title-only", hits[0].item.key)
        assertEquals("别名命中第二", "alias-only", hits[1].item.key)
        assertEquals("说明命中第三", "subtitle-only", hits[2].item.key)
        assertEquals(MatchTier.TITLE_SUBSTRING, hits[0].tier)
        assertEquals(MatchTier.ALIAS_SUBSTRING, hits[1].tier)
        assertEquals(MatchTier.SUBTITLE_SUBSTRING, hits[2].tier)
    }

    @Test
    fun `title exact match outranks title substring match`() {
        // 红点：全等与子串同档或子串压过全等，下面档次与名次断言会红。
        val items = listOf(
            item("sub", "主题颜色深浅"),
            item("exact", "主题颜色"),
        )

        val hits = hitsOf(SettingsSearchIndex.search(items, "主题颜色"))

        assertEquals("全等项第一", "exact", hits[0].item.key)
        assertEquals(MatchTier.TITLE_EXACT, hits[0].tier)
        assertEquals("子串项第二", "sub", hits[1].item.key)
        assertEquals(MatchTier.TITLE_SUBSTRING, hits[1].tier)
    }

    @Test
    fun `contiguous substring outranks in word skip match`() {
        // 红点：跳字命中压过连续子串，下面档次与名次断言会红。
        val items = listOf(
            item("skip", "字间体"),
            item("contiguous", "字体大小"),
        )

        val hits = hitsOf(SettingsSearchIndex.search(items, "字体"))

        assertEquals("连续子串第一", "contiguous", hits[0].item.key)
        assertEquals(MatchTier.TITLE_SUBSTRING, hits[0].tier)
        assertEquals("跳字项第二", "skip", hits[1].item.key)
        assertEquals(MatchTier.TITLE_SKIP, hits[1].tier)
    }

    @Test
    fun `pinyin initial contiguous hit maps spans back to original characters`() {
        // 红点：拼音通路未命中，或高亮区间停在首字母串上对不上原字，下面档次与区间断言会红。
        val items = listOf(item("pinyin", "字号大小"))

        val hits = hitsOf(SettingsSearchIndex.search(items, "zh"))

        assertEquals(MatchTier.TITLE_PINYIN, hits[0].tier)
        val zone = hits[0].zone
        assertEquals(true, zone is MatchZone.Title)
        val spans = (zone as MatchZone.Title).spans
        assertEquals("首字母 z 对「字」(0)", listOf(0, 1), spans.map { it.start })
    }

    @Test
    fun `full width and half width mixed input normalized case insensitively`() {
        // 红点：未做 NFKC 折全半角或未小写归一，下面全角查询命中断言会红。
        val items = listOf(item("font", "Font Size"))

        val hits = hitsOf(SettingsSearchIndex.search(items, "ｆｏｎｔ"))

        assertEquals("全角小写归一后命中半角标题", "font", hits[0].item.key)
        assertEquals(MatchTier.TITLE_SUBSTRING, hits[0].tier)
    }

    @Test
    fun `regex metacharacters in query are treated as literal characters`() {
        // 红点：查询被编译成正则导致元字符失控或抛异常，下面字面命中与无异常断言会红。
        val items = listOf(item("dot", "a.b*c"))

        val hits = hitsOf(SettingsSearchIndex.search(items, "a.b"))

        assertEquals("点号按字面子串命中", "dot", hits[0].item.key)

        val verdict = SettingsSearchIndex.search(items, "*+?()[]")
        assertEquals(true, verdict is SearchVerdict.NoMatch, "元字符组合无命中也不抛异常")
    }

    @Test
    fun `duplicate stable key returns duplicate key verdict with indexes`() {
        // 红点：同键被静默去重或并入命中结果，下面类型与下标断言会红。
        val items = listOf(item("same", "字体"), item("same", "字号"))

        val verdict = SettingsSearchIndex.search(items, "字体")

        assertEquals(true, verdict is SearchVerdict.DuplicateKey)
        val dup = verdict as SearchVerdict.DuplicateKey
        assertEquals("same", dup.key)
        assertEquals(0, dup.firstIndex)
        assertEquals(1, dup.secondIndex)
    }

    @Test
    fun `hidden by dependency item still participates and is flagged hidden`() {
        // 红点：隐藏项被静默剔除，或命中结果未回带隐藏标记，下面命中集与标记断言会红。
        val items = listOf(
            item("visible", "主题颜色"),
            item("hidden", "主题亮度", hidden = true),
        )

        val hits = hitsOf(SettingsSearchIndex.search(items, "主题"))

        assertEquals("隐藏项仍在命中集", listOf("visible", "hidden"), hits.map { it.item.key })
        assertFalse("可见项未隐藏", hits[0].hidden)
        assertEquals(true, hits[1].hidden, "隐藏项显式标记")
    }

    @Test
    fun `group label is carried through unchanged`() {
        // 红点：分组标签被改写或丢失，下面回带断言会红。
        val items = listOf(item("g1", "字体", group = "阅读设置"))

        val hits = hitsOf(SettingsSearchIndex.search(items, "字体"))

        assertEquals("阅读设置", hits[0].groupLabel)
    }

    @Test
    fun `same score ties keep stable input order`() {
        // 红点：同分并列按标题字符串重排或顺序抖动，下面稳定序断言会红。
        val items = listOf(
            item("first", "主题颜色"),
            item("second", "主题亮度"),
            item("third", "主题大小"),
        )

        val hits = hitsOf(SettingsSearchIndex.search(items, "主题"))

        assertEquals("同分按输入序号收口", listOf("first", "second", "third"), hits.map { it.item.key })
    }

    @Test
    fun `alias zone carries the matched alias text`() {
        // 红点：别名命中未回带被命中的原别名，接线层无法区分多个别名，下面别名断言会红。
        val items = listOf(item("a", "阅读模式", aliases = listOf("夜读", "夜间模式")))

        val hits = hitsOf(SettingsSearchIndex.search(items, "夜读"))

        val zone = hits[0].zone
        assertEquals(true, zone is MatchZone.Alias)
        assertEquals("夜读", (zone as MatchZone.Alias).alias)
    }

    @Test
    fun `subtitle skip match returns per character highlight spans`() {
        // 红点：说明跳字未出区间，或区间合并成一段，下面逐字下标断言会红。
        val items = listOf(item("s", "翻页", subtitle = "字体与行距设置"))

        val hits = hitsOf(SettingsSearchIndex.search(items, "字行"))

        val zone = hits[0].zone
        assertEquals(true, zone is MatchZone.Subtitle)
        val spans = (zone as MatchZone.Subtitle).spans
        assertEquals("跳字逐字区间", listOf(0, 3), spans.map { it.start })
        assertEquals(MatchTier.SUBTITLE_SKIP, hits[0].tier)
    }

    @Test
    fun `query over length limit returns query too long verdict`() {
        // 红点：超长查询被截断后照常检索，或抛异常，下面类型与长度断言会红。
        val items = listOf(item("a", "字体"))
        val longQuery = "字".repeat(SettingsSearchIndex.MAX_QUERY_LENGTH + 1)

        val verdict = SettingsSearchIndex.search(items, longQuery)

        assertEquals(true, verdict is SearchVerdict.QueryTooLong)
        val tooLong = verdict as SearchVerdict.QueryTooLong
        assertEquals(SettingsSearchIndex.MAX_QUERY_LENGTH + 1, tooLong.actualLength)
        assertEquals(SettingsSearchIndex.MAX_QUERY_LENGTH, tooLong.limit)
    }

    @Test
    fun `hundred thousand scale catalog stays deterministic and result capped`() {
        // 红点：10 万级清单下内存 / 遍历失控，或命中未截顶超 MAX_RESULTS，下面条数与一致性断言会红。
        val items = (0 until 100_000).map { index ->
            item("k$index", "设置项 $index")
        }

        val first = SettingsSearchIndex.search(items, "设置项")
        val second = SettingsSearchIndex.search(items, "设置项")

        val hits = hitsOf(first)
        assertEquals("命中截顶到 MAX_RESULTS", SettingsSearchIndex.MAX_RESULTS, hits.size)
        assertEquals("同输入两次结果一致", first, second)
    }

    @Test
    fun `unmapped character stays literal and still matches by original text`() {
        // 红点：拼音表缺口把未收录字丢弃，导致原文字符匹配通路失效，下面命中断言会红。
        val items = listOf(item("u", "龘体设置"))

        val hits = hitsOf(SettingsSearchIndex.search(items, "体"))

        assertEquals("未收录字不影响原字面子串命中", "u", hits[0].item.key)
    }

    @Test
    fun `same input twice yields identical verdict`() {
        // 红点：排序依赖遍历序 / 全局态 / 时钟导致两次结果不一致，下面相等断言会红。
        val items = listOf(
            item("a", "主题颜色"),
            item("b", "字号大小", aliases = listOf("字体")),
            item("c", "阅读行距", subtitle = "主题相关"),
        )

        val first = SettingsSearchIndex.search(items, "主题")
        val second = SettingsSearchIndex.search(items, "主题")

        assertEquals("两次搜索结论一致", first, second)
    }
}
