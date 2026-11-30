package io.legado.app.core.campaign

import io.legado.app.core.campaign.MapLayerContract.CampaignLayer
import io.legado.app.core.campaign.MapLayerContract.LayerAction
import io.legado.app.core.campaign.MapLayerContract.LayerState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D17 图层开关契约单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 锁定四条迁移口径：开 / 关 / 互斥组收束 / 保底一层拒绝关闭；另锁「关层只拉渲染闸门、
 * 数据留存」的派生口径（[LayerState.hidden] 仍可枚举被关层）。
 */
class MapLayerContractTest {

    private fun state(visible: Set<CampaignLayer>) = LayerState(visible)

    @Test
    fun `default snapshot carries realm city river per spec`() {
        // D17 原文默认开三项：疆域 + 城池 + 河流（落文-原文-10:29）。
        val default = LayerState.DEFAULT
        assertTrue("默认可见疆域", default.visible.contains(CampaignLayer.REALM))
        assertTrue("默认可见城池", default.visible.contains(CampaignLayer.CITY))
        assertTrue("默认可见河流", default.visible.contains(CampaignLayer.RIVER))
        assertEquals("默认三层可见", 3, default.visible.size)
    }

    @Test
    fun `disable overlay closes render gate but layer stays enumerable in hidden`() {
        // 关闭语义：数据不删——被关层仍出现在 hidden 派生集合里，供重开时原样恢复。
        val base = state(LayerState.DEFAULT.visible + CampaignLayer.ARMY)
        val next = MapLayerReducer.reduce(base, LayerAction.Disable(CampaignLayer.ARMY))
        assertFalse("关闭后军队层不再参与渲染", next.visible.contains(CampaignLayer.ARMY))
        assertTrue("被关层仍在 hidden 枚举内（数据留存）", next.hidden.contains(CampaignLayer.ARMY))
    }

    @Test
    fun `last remaining base layer cannot be disabled`() {
        // 保底规则：base 组只剩一层时关闭动作被拒绝，状态原样返回，不留空组空白沙盘。
        val onlyBase = state(setOf(CampaignLayer.SATELLITE))
        val next = MapLayerReducer.reduce(onlyBase, LayerAction.Disable(CampaignLayer.SATELLITE))
        assertEquals("保底拒绝后可见集合不变", 1, next.visible.size)
        assertTrue("保底层仍在可见集合", next.visible.contains(CampaignLayer.SATELLITE))
    }

    @Test
    fun `enabling mutex sibling closes previous base layer`() {
        // 互斥组：开启卫星底图，自动收束同组的等高线晕渲基底。
        val start = state(setOf(CampaignLayer.CONTOUR, CampaignLayer.REALM))
        val next = MapLayerReducer.reduce(start, LayerAction.Enable(CampaignLayer.SATELLITE))
        assertTrue("卫星底图可见", next.visible.contains(CampaignLayer.SATELLITE))
        assertFalse("同组旧基底被收束", next.visible.contains(CampaignLayer.CONTOUR))
        assertEquals("base 组同时只许一层", 1, next.visible.count { it.mutexGroup == "base" })
    }

    @Test
    fun `toggle off then on restores layer`() {
        val start = state(LayerState.DEFAULT.visible + CampaignLayer.ARMY)
        var next = MapLayerReducer.reduce(start, LayerAction.Toggle(CampaignLayer.ARMY))
        assertFalse("切换后军队层关闭", next.visible.contains(CampaignLayer.ARMY))
        next = MapLayerReducer.reduce(next, LayerAction.Toggle(CampaignLayer.ARMY))
        assertTrue("再次切换后恢复可见", next.visible.contains(CampaignLayer.ARMY))
    }

    @Test
    fun `reset returns default visible set`() {
        val mutated = MapLayerReducer.reduce(LayerState.DEFAULT, LayerAction.Disable(CampaignLayer.RIVER))
        val next = MapLayerReducer.reduce(mutated, LayerAction.Reset)
        assertEquals("复位后与默认集合全等", LayerState.DEFAULT.visible, next.visible)
    }
}
