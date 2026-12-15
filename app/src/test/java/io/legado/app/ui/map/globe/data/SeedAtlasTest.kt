package io.legado.app.ui.map.globe.data

import io.legado.app.ui.map.globe.replay.marker.PlaceTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 内置种子地名兜底（纯 JVM，离线可跑）。
 *
 * 守的规格：切片 19——都城任何缩放级别可见，一般地名放大后浮出，远距淡出避免标签堆叠。
 *
 * 历史背景：本类对应 2026-11-23 提交 eeebe1455「拆除旧 GLES 地球仪包」连带删掉的
 * 旧 `ui/globe/SeedAtlasTest.kt`；按新链路 `data/SeedAtlas` 重建。
 */
class SeedAtlasTest {

    @Test
    fun `种子地名非空且含都城`() {
        assertTrue(SeedAtlas.places.isNotEmpty())
        assertTrue(SeedAtlas.places.any { it.tier == PlaceTier.CAPITAL })
    }

    @Test
    fun `远距都城常显，一般地名淡出`() {
        val visible = SeedAtlas.visible(4.0)
        visible.forEach { (place, fade) ->
            if (place.tier == PlaceTier.CAPITAL) assertEquals(1f, fade, 1e-6f)
            else assertEquals(0f, fade, 1e-6f)
        }
    }

    @Test
    fun `近距一般地名浮现且系数大于 0`() {
        val visible = SeedAtlas.visible(0.5)
        val normal = visible.first { it.first.tier == PlaceTier.NORMAL }
        assertTrue(normal.second > 0f)
    }

    @Test
    fun `距离比阈值边界：恰在阈值处一般地名淡出`() {
        val visible = SeedAtlas.visible(SeedAtlas.NORMAL_LABEL_NEAR_RATIO)
        visible.forEach { (place, fade) ->
            if (place.tier == PlaceTier.NORMAL) assertEquals(0f, fade, 1e-6f)
        }
    }

    @Test
    fun `地名经纬度落在合法范围`() {
        SeedAtlas.places.forEach {
            assertTrue("纬度越界: ${it.lat}", it.lat in -90.0..90.0)
            assertTrue("经度越界: ${it.lng}", it.lng in -180.0..180.0)
        }
    }

    @Test
    fun `每个地名带名称与区域归属`() {
        SeedAtlas.places.forEach {
            assertTrue(it.name.isNotBlank())
            assertTrue(it.region.isNotBlank())
        }
    }
}
