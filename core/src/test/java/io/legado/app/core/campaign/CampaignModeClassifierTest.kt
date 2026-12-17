package io.legado.app.core.campaign

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 战役双模式裁决单测（纯 JVM）。
 * 覆盖：小范围战区 → PLANAR；跨洲 / 全球 → SPHERE；阈值边界归属；缺省范围兜底；
 * 跨海标记 → SPHERE。
 */
class CampaignModeClassifierTest {

    @Test
    fun `small inland theater resolves to planar`() {
        // 长平之战量级：纬度 0.3°、经度 0.3°，对角里程数十公里。
        val range = CampaignGeoRange(
            minLat = 35.70, maxLat = 36.00,
            minLng = 112.70, maxLng = 113.00,
        )
        val decision = CampaignModeClassifier.classify(range)
        assertEquals(CampaignMode.PLANAR, decision.mode)
        assertFalse(decision.defaulted)
    }

    @Test
    fun `global or transcontinental range resolves to sphere`() {
        val global = CampaignGeoRange(
            minLat = -60.0, maxLat = 60.0, minLng = -170.0, maxLng = 170.0,
            global = true,
        )
        assertEquals(CampaignMode.SPHERE, CampaignModeClassifier.classify(global).mode)

        // 经度跨度 130°，无场景标记也落球面。
        val transcon = CampaignGeoRange(
            minLat = 30.0, maxLat = 35.0, minLng = -10.0, maxLng = 120.0,
        )
        assertEquals(CampaignMode.SPHERE, CampaignModeClassifier.classify(transcon).mode)
    }

    @Test
    fun `lng span boundary stays planar at threshold and passes over`() {
        // 高纬度取余弦折减，使经度 30° 对角里程仍在沙盘半径内。
        val atThreshold = CampaignGeoRange(
            minLat = 69.95, maxLat = 70.05, minLng = 0.0, maxLng = 30.0,
        )
        val atDecision = CampaignModeClassifier.classify(atThreshold)
        assertEquals(CampaignMode.PLANAR, atDecision.mode)

        val overThreshold = CampaignGeoRange(
            minLat = 69.95, maxLat = 70.05, minLng = 0.0, maxLng = 30.01,
        )
        assertEquals(CampaignMode.SPHERE, CampaignModeClassifier.classify(overThreshold).mode)
    }

    @Test
    fun `missing range fields fall back to planar marked defaulted`() {
        val missing = CampaignGeoRange(minLat = null, maxLat = null, minLng = null, maxLng = null)
        val decision = CampaignModeClassifier.classify(missing)
        assertEquals(CampaignMode.PLANAR, decision.mode)
        assertTrue(decision.defaulted)

        // 只给部分字段同样走缺省兜底，不抛异常。
        val partial = CampaignGeoRange(minLat = 35.0, maxLat = null, minLng = null, maxLng = null)
        val partialDecision = CampaignModeClassifier.classify(partial)
        assertEquals(CampaignMode.PLANAR, partialDecision.mode)
        assertTrue(partialDecision.defaulted)
    }

    @Test
    fun `crosses sea marker resolves to sphere`() {
        val sea = CampaignGeoRange(
            minLat = 30.0, maxLat = 31.0, minLng = 110.0, maxLng = 111.0,
            crossesSea = true,
        )
        val decision = CampaignModeClassifier.classify(sea)
        assertEquals(CampaignMode.SPHERE, decision.mode)
        assertFalse(decision.defaulted)
    }
}
