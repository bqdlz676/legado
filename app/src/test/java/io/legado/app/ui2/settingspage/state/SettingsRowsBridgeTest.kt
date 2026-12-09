package io.legado.app.ui2.settingspage.state

import io.legado.app.core.host.settingsrows.RowsHostState
import io.legado.app.core.host.settingsrows.SettingsRowsStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 设置行检索桥接行为单测：经 [SettingsRowsBridge] 对 core `settingsrows` 宿主做断言。
 * 断言对象为命中条目 / 宿主收口态 / 累计统计，数值按 core 实现真实输出手算得出，
 * 改坏行为即变红，不做子串放宽。
 */
class SettingsRowsBridgeTest {

    private fun groups() = listOf(
        SettingGroup(
            id = "g1",
            title = "阅读",
            items = listOf(
                SettingItem("toggle-line", "行距开关", "行距随章节调整", SettingKind.Toggle(false)),
                SettingItem("slider-size", "字号大小", "pt 步进", SettingKind.Slider(12f, 8f, 20f, 1f)),
                SettingItem("choice-font", "正文字体", "宋体楷体仿宋", SettingKind.Choice(listOf("宋体"), 0)),
            ),
        ),
        SettingGroup(
            id = "g2",
            title = "外观",
            items = listOf(
                SettingItem("plain-theme", "主题版本", "RicePaperPure 内置", SettingKind.Plain("1.0")),
            ),
        ),
    )

    private fun seeded(q: String?): SettingsRowsBridge {
        val bridge = SettingsRowsBridge()
        bridge.dataReady(groups())
        if (q != null) bridge.search(q)
        return bridge
    }

    @Test
    fun `title hit maps back to original item`() {
        val matches = seeded("字号").matches()
        assertEquals(listOf("slider-size"), matches.map { it.id })
    }

    @Test
    fun `subtitle hit maps back to original item`() {
        val matches = seeded("章节").matches()
        assertEquals(listOf("toggle-line"), matches.map { it.id })
    }

    @Test
    fun `title match is case insensitive`() {
        val matches = seeded("ricepaperpure").matches()
        assertEquals(listOf("plain-theme"), matches.map { it.id })
    }

    @Test
    fun `subtitle match is case insensitive`() {
        val matches = seeded("PT").matches()
        assertEquals(listOf("slider-size"), matches.map { it.id })
    }

    @Test
    fun `no match yields empty and empty stage`() {
        val bridge = seeded("网络代理")
        assertTrue(bridge.matches().isEmpty())
        assertTrue(bridge.state() is RowsHostState.Empty)
    }

    @Test
    fun `no search keeps all seeded rows`() {
        val bridge = seeded(null)
        assertEquals(4, bridge.snapshot().rows.size)
        assertTrue(bridge.state() is RowsHostState.Ready)
    }

    @Test
    fun `multiple matches keep flat group order`() {
        val matches = seeded("体").matches()
        assertEquals(listOf("choice-font"), matches.map { it.id })
    }

    @Test
    fun `stats record ready data and search events`() {
        val stats: SettingsRowsStats = seeded("字号").stats()
        assertEquals(2, stats.events)
        assertEquals(0, stats.deduped)
        assertEquals(0, stats.hiddenGroups)
        assertEquals(0, stats.rejected)
        assertEquals(0, stats.invalid)
    }

    @Test
    fun `stats snapshot exposes fixed keys`() {
        val snapshot = seeded("字号").stats().snapshot()
        assertEquals(
            setOf("events", "rejected", "invalid", "deduped", "hiddenGroups"),
            snapshot.keys,
        )
    }
}
