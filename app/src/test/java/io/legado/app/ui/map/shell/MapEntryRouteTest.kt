package io.legado.app.ui.map.shell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D17 入口集合路由单测：六主 + 二附 + 专题联动 九类入口各自落到正确的地域 / 视图位；
 * 固定归属优先于 world 提示；聚焦目标随入口透传。
 */
class MapEntryRouteTest {

    @Test
    fun `discover map tag opens china 2d`() {
        val state = resolveEntry(MapEntryRequest(MapEntrySource.DISCOVER_MAP))
        assertEquals(MapRegion.CHINA, state.region)
        assertEquals(MapViewMode.MAP_2D, state.view)
        assertFalse(state.partyMode)
    }

    @Test
    fun `discover world tag opens world 2d`() {
        val state = resolveEntry(MapEntryRequest(MapEntrySource.DISCOVER_WORLD))
        assertEquals(MapRegion.WORLD, state.region)
        assertEquals(MapViewMode.MAP_2D, state.view)
    }

    @Test
    fun `marx card opens world trace map`() {
        val state = resolveEntry(MapEntryRequest(MapEntrySource.MARX_CARD))
        assertEquals(MapRegion.WORLD, state.region)
        assertEquals(MapViewMode.MAP_2D, state.view)
    }

    @Test
    fun `party card opens china party mode`() {
        val state = resolveEntry(MapEntryRequest(MapEntrySource.PARTY_CARD))
        assertEquals(MapRegion.CHINA, state.region)
        assertTrue(state.partyMode)
    }

    @Test
    fun `battle card china campaign opens sandbox`() {
        val state = resolveEntry(
            MapEntryRequest(MapEntrySource.BATTLE_CARD, campaignId = "chibi", world = false),
        )
        assertEquals(MapRegion.CHINA, state.region)
        assertEquals(MapViewMode.SANDBOX_3D, state.view)
        assertEquals("chibi", state.campaignId)
    }

    @Test
    fun `battle card world campaign opens globe`() {
        val state = resolveEntry(
            MapEntryRequest(MapEntrySource.BATTLE_CARD, campaignId = "gaugamela", world = true),
        )
        assertEquals(MapRegion.WORLD, state.region)
        assertEquals(MapViewMode.GLOBE_3D, state.view)
    }

    @Test
    fun `place bubble defaults to china 2d with place name`() {
        val state = resolveEntry(
            MapEntryRequest(MapEntrySource.PLACE_BUBBLE, placeName = "长安"),
        )
        assertEquals(MapRegion.CHINA, state.region)
        assertEquals(MapViewMode.MAP_2D, state.view)
        assertEquals("长安", state.placeName)
    }

    @Test
    fun `place bubble world hint opens world`() {
        val state = resolveEntry(
            MapEntryRequest(MapEntrySource.PLACE_BUBBLE, placeName = "雅典", world = true),
        )
        assertEquals(MapRegion.WORLD, state.region)
        assertEquals("雅典", state.placeName)
    }

    @Test
    fun `person trace follows world hint`() {
        val china = resolveEntry(MapEntryRequest(MapEntrySource.PERSON_TRACE, placeName = "李白"))
        assertEquals(MapRegion.CHINA, china.region)
        val world = resolveEntry(MapEntryRequest(MapEntrySource.PERSON_TRACE, placeName = "马可·波罗", world = true))
        assertEquals(MapRegion.WORLD, world.region)
    }

    @Test
    fun `book geography follows world hint`() {
        val china = resolveEntry(MapEntryRequest(MapEntrySource.BOOK_GEOGRAPHY, placeName = "史记"))
        assertEquals(MapRegion.CHINA, china.region)
        val world = resolveEntry(MapEntryRequest(MapEntrySource.BOOK_GEOGRAPHY, world = true))
        assertEquals(MapRegion.WORLD, world.region)
    }

    @Test
    fun `topic map icon opens current page place list`() {
        val state = resolveEntry(
            MapEntryRequest(MapEntrySource.TOPIC_MAP_ICON, placeName = "成都"),
        )
        assertEquals(MapRegion.CHINA, state.region)
        assertEquals(MapEntryGroup.TOPIC, MapEntrySource.TOPIC_MAP_ICON.group)
        assertEquals("成都", state.placeName)
    }

    @Test
    fun `entry without place or campaign leaves focus null`() {
        val state = resolveEntry(MapEntryRequest(MapEntrySource.DISCOVER_MAP))
        assertNull(state.placeName)
        assertNull(state.campaignId)
    }

    @Test
    fun `fixed card attribution beats world hint`() {
        // 党史卡即便带 world 提示也恒落中国；世界标签即便不带提示也恒落世界。
        val party = resolveEntry(MapEntryRequest(MapEntrySource.PARTY_CARD, world = true))
        assertEquals(MapRegion.CHINA, party.region)
        val worldTag = resolveEntry(MapEntryRequest(MapEntrySource.DISCOVER_WORLD, world = false))
        assertEquals(MapRegion.WORLD, worldTag.region)
    }
}
