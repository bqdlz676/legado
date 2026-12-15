package io.legado.app.ui2.emptystate

import io.legado.app.ui.components.EmptyAction
import io.legado.app.ui.components.EmptyActionChannel
import io.legado.app.ui.components.channel
import io.legado.app.ui.components.EMPTY_RECOMMENDATION_LIMIT
import io.legado.app.ui.components.emptyActionVisible
import io.legado.app.ui.components.offlineBookCountText
import io.legado.app.ui.components.resolveEmptyRecommendations
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态数据装配纯 JVM 校验（不实例化 Compose）。
 *
 * 钉死三条验收锚点：
 *  1. 三变体各有动作键且动作键与变体一一对应；
 *  2. 离线册数文案取注入的真实统计值，组件内不出现写死常量与占位「xx」；
 *  3. 推荐候选为空时走既定搜索引导兜底，不伪造书名。
 *
 * 每条用例标注改坏哪条规则会让它红。
 */
class EmptyStateDataTest {

    // ── 一、三变体动作键 ──────────────────────────────────────────

    @Test
    fun `三变体各有一个非空动作键`() {
        // 红点：任一变体 action 为 null 或空文案，空态退化成只能看的死页面，本用例红。
        EmptyVariant.values().forEach { variant ->
            val action = variant.descriptor.action
            assertTrue(variant.name, action.label.isNotBlank())
        }
    }

    @Test
    fun `首启空架动作接去发现页`() {
        assertEquals(EmptyAction.GoDiscover, EmptyVariant.FirstRun.descriptor.action)
    }

    @Test
    fun `检索无果动作接去搜索换词`() {
        // 红点：SearchNoResult 没有可点动作（原偏差），本用例红。
        assertEquals(EmptyAction.GoSearch, EmptyVariant.SearchNoResult.descriptor.action)
    }

    @Test
    fun `不可用动作接重试`() {
        assertEquals(EmptyAction.Retry, EmptyVariant.Unavailable.descriptor.action)
    }

    @Test
    fun `默认文案动作键与枚举动作一致`() {
        // 红点：文案枚举与动作枚举两处漂移（同键两套文案），本用例红。
        EmptyVariant.values().forEach { variant ->
            assertEquals(variant.descriptor.action.label, variant.defaultCopy.actionLabel)
        }
    }

    @Test
    fun `动作枚举出口文案齐全`() {
        EmptyAction.values().forEach { action ->
            assertTrue(action.name, action.label.isNotBlank())
        }
        assertEquals(
            setOf(EmptyAction.GoDiscover, EmptyAction.GoSearch, EmptyAction.GoShelf, EmptyAction.Retry),
            EmptyAction.values().toSet(),
        )
    }

    @Test
    fun `动作键到宿主回调通道映射逐键钉死`() {
        // 红点：动作键对到错误通道（如重试键挂到发现导航），空态出口跳到错误入口，本用例红。
        assertEquals(EmptyActionChannel.Discover, EmptyAction.GoDiscover.channel)
        assertEquals(EmptyActionChannel.SearchRefocus, EmptyAction.GoSearch.channel)
        assertEquals(EmptyActionChannel.Shelf, EmptyAction.GoShelf.channel)
        assertEquals(EmptyActionChannel.Retry, EmptyAction.Retry.channel)
    }

    @Test
    fun `动作键与回调通道一一对应不漏键`() {
        // 红点：新增动作键未补通道映射，channel 落到未覆盖分支或两个键挤同一通道，本用例红。
        assertEquals(
            EmptyActionChannel.values().toSet(),
            EmptyAction.values().map { it.channel }.toSet(),
        )
    }

    @Test
    fun `空回调不落出口按钮有回调才落键`() {
        // 红点：回调为 null 仍渲染按钮（死键 / 空格吞槽位），或非空回调被闸掉，本用例红。
        assertFalse(emptyActionVisible(null))
        assertTrue(emptyActionVisible {})
    }

    // ── 二、推荐候选解析 ──────────────────────────────────────────

    @Test
    fun `真实候选清洗去重后取前三行`() {
        val candidates = listOf("  史记 ", "史记", "诗经·周南", "陶渊明集", "世说新语")
        val resolved = resolveEmptyRecommendations(candidates)
        // 红点：未去空白 / 未去重 / 超过三行，三行节奏被破坏，本用例红。
        assertEquals(listOf("史记", "诗经·周南", "陶渊明集"), resolved)
        assertEquals(EMPTY_RECOMMENDATION_LIMIT, resolved.size)
    }

    @Test
    fun `候选为空回落三行搜索引导`() {
        val resolved = resolveEmptyRecommendations(emptyList())
        assertEquals(EMPTY_RECOMMENDATION_LIMIT, resolved.size)
        resolved.forEach { assertTrue("兜底引导不许为空: $it", it.isNotBlank()) }
    }

    @Test
    fun `候选全为空白回落三行搜索引导`() {
        val resolved = resolveEmptyRecommendations(listOf("   ", "\t", ""))
        assertEquals(EMPTY_RECOMMENDATION_LIMIT, resolved.size)
    }

    @Test
    fun `兜底引导不伪造经典书名`() {
        // 红点：兜底行回填了静态经典书目（伪造书名），违反「书名必须来自真实数据源」，本用例红。
        val resolved = resolveEmptyRecommendations(emptyList())
        val forged = setOf("诗经·周南", "史记·项羽本纪", "陶渊明集")
        assertFalse(resolved.any { it in forged })
    }

    // ── 三、离线册数文案 ──────────────────────────────────────────

    @Test
    fun `离线册数取注入的真实统计值`() {
        // 红点：册数写死成常量（0 或固定数），不随宿主统计变化，本用例红。
        assertEquals("本地已有 7 本书可离线阅读", offlineBookCountText(7, null))
        assertEquals("本地已有 128 本书可离线阅读", offlineBookCountText(128, null))
    }

    @Test
    fun `宿主整句优先于册数装配`() {
        assertEquals(
            "全架 32 卷中，本机留存可离线翻阅",
            offlineBookCountText(7, "全架 32 卷中，本机留存可离线翻阅"),
        )
    }

    @Test
    fun `册数缺失回落无占位引导句`() {
        // 红点：取不到统计仍出现占位「xx」或假册数，本用例红。
        val text = offlineBookCountText(null, null)
        assertTrue(text.isNotBlank())
        assertFalse(text.contains("xx"))
        assertFalse(Regex("\\d+").containsMatchIn(text))
    }

    @Test
    fun `册数为负夹到零`() {
        assertEquals("本地已有 0 本书可离线阅读", offlineBookCountText(-5, null))
    }
}
