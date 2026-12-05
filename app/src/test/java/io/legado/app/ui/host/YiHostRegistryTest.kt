package io.legado.app.ui.host

import io.legado.app.ui.book.read.host.PageModeStore
import io.legado.app.ui.discover.FadeSequence
import io.legado.app.ui.timeline.MarxStore
import io.legado.app.ui.timeline.TravelTraceStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 乙组宿主层装配入口单测：登记数量、去重、白名单闭环、关键件反查、describe 文案与空态说明。
 * 口径：[YiHostRegistry] 只持类型引用，测试不实例化任何带参 Store。
 */
class YiHostRegistryTest {

    @Test
    fun `登记类型数量等于 18`() {
        assertEquals(18, YiHostRegistry.declared.size)
    }

    @Test
    fun `名称清单数量等于类型清单数量`() {
        assertEquals(YiHostRegistry.declared.size, YiHostRegistry.names.size)
    }

    @Test
    fun `登记类型无重复条目`() {
        assertEquals(YiHostRegistry.declared.size, YiHostRegistry.declared.distinct().size)
    }

    @Test
    fun `登记名称无重复条目`() {
        assertEquals(YiHostRegistry.names.size, YiHostRegistry.names.distinct().size)
    }

    @Test
    fun `每个登记名都属于已知白名单`() {
        YiHostRegistry.names.forEach { name ->
            assertTrue("登记名 $name 不在白名单内", name in YiHostRegistry.whitelist)
        }
    }

    @Test
    fun `白名单条目数量等于 18`() {
        assertEquals(18, YiHostRegistry.whitelist.size)
    }

    @Test
    fun `白名单集合与登记名集合完全一致`() {
        assertEquals(YiHostRegistry.whitelist, YiHostRegistry.names.toSet())
    }

    @Test
    fun `关键件 PageModeStore 已登记且可反查`() {
        assertNotNull(YiHostRegistry.byName("PageModeStore"))
        assertEquals(PageModeStore::class, YiHostRegistry.byName("PageModeStore"))
    }

    @Test
    fun `关键件 FadeSequence 已登记且可反查`() {
        assertNotNull(YiHostRegistry.byName("FadeSequence"))
        assertEquals(FadeSequence::class, YiHostRegistry.byName("FadeSequence"))
    }

    @Test
    fun `关键件 MarxStore 已登记且可反查`() {
        assertNotNull(YiHostRegistry.byName("MarxStore"))
        assertEquals(MarxStore::class, YiHostRegistry.byName("MarxStore"))
    }

    @Test
    fun `关键件 TravelTraceStore 已登记且可反查`() {
        assertNotNull(YiHostRegistry.byName("TravelTraceStore"))
        assertEquals(TravelTraceStore::class, YiHostRegistry.byName("TravelTraceStore"))
    }

    @Test
    fun `白名单内每个条目都能被反查命中`() {
        YiHostRegistry.whitelist.forEach { name ->
            assertNotNull("白名单条目 $name 反查为空", YiHostRegistry.byName(name))
        }
    }

    @Test
    fun `未登记类型按名反查返回 null`() {
        assertNull(YiHostRegistry.byName("NotARealHostStore"))
    }

    @Test
    fun `describe 文案含登记数量 18`() {
        assertTrue(YiHostRegistry.describe().contains("18"))
    }

    @Test
    fun `describe 文案含关键件名 PageModeStore 与 MarxStore`() {
        val text = YiHostRegistry.describe()
        assertTrue(text.contains("PageModeStore"))
        assertTrue(text.contains("MarxStore"))
    }

    @Test
    fun `describe 文案非空`() {
        assertTrue(YiHostRegistry.describe().isNotEmpty())
    }

    @Test
    fun `空态说明文案非空且点明空登记`() {
        assertTrue(YiHostRegistry.EMPTY_NOTE.isNotEmpty())
        assertTrue(YiHostRegistry.EMPTY_NOTE.contains("空"))
    }

    @Test
    fun `登记清单不含注册表自身`() {
        assertFalse(YiHostRegistry.names.contains("YiHostRegistry"))
    }

    @Test
    fun `阅读宿主域登记 5 件`() {
        val readHost = setOf(
            "HighlightHost2Store",
            "HorizontalPresetStore",
            "PageModeStore",
            "ShareCardStore",
            "ThemeHost2Store",
        )
        assertEquals(5, readHost.size)
        assertTrue(YiHostRegistry.names.containsAll(readHost))
    }

    @Test
    fun `发现页与地图宿主域登记齐全`() {
        val discover = setOf("FadeSequence", "SixCardStore")
        val mapHost = setOf(
            "EraSliderStore",
            "LayerSwitchStore",
            "SolarTermDialStore",
            "SpeakerStateStore",
            "YueLingCardStore",
        )
        assertTrue(YiHostRegistry.names.containsAll(discover))
        assertTrue(YiHostRegistry.names.containsAll(mapHost))
    }

    @Test
    fun `时间线域登记 5 件`() {
        val timeline = setOf(
            "CounterfactualStore",
            "HistoryTimelineStore",
            "LongMarchStore",
            "MarxStore",
            "TravelTraceStore",
        )
        assertEquals(5, timeline.size)
        assertTrue(YiHostRegistry.names.containsAll(timeline))
    }
}
