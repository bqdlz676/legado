package io.legado.app.ui.map.globe.astro.layer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 星官层纯 JVM 单测（D39 正向链 N1；§十一.1）。
 *
 * 覆盖：装载整组后补建 starId → code 双向反查索引；点成员星可解析所属星官；
 * 选中 / 取消选中写回 selectedCode；未收录星返回 null。纯 JVM：只用 org.junit，不碰 Android / Canvas。
 */
class AsterismLayerTest {

    private fun fixtureLayer(): AsterismLayer = AsterismLayer().apply {
        loadGroups(
            listOf(
                AsterismGroup(
                    code = "jing",
                    name = "井宿",
                    parentGroup = "南方朱雀七宿",
                    members = listOf(
                        AsterismMember(65269L, "井宿一", true),
                        AsterismMember(66040L, "井宿二", false),
                    ),
                ),
                AsterismGroup(
                    code = "gui",
                    name = "鬼宿",
                    parentGroup = "南方朱雀七宿",
                    members = listOf(
                        AsterismMember(69205L, "鬼宿一", true),
                    ),
                ),
            ),
        )
    }

    @Test
    fun `成员星反查所属星官code 装载期索引命中`() {
        val layer = fixtureLayer()
        // 改坏推演：loadGroups 未补建反向映射时 codeOfStar 恒 null，下两行断言变红。
        assertEquals("jing", layer.codeOfStar(65269L))
        assertEquals("jing", layer.codeOfStar(66040L))
        assertEquals("gui", layer.codeOfStar(69205L))
        assertNull(layer.codeOfStar(-1L))
    }

    @Test
    fun `按code取组 成员链与归属组保留`() {
        val layer = fixtureLayer()
        val group = layer.groupByCode("jing")
        assertEquals("井宿", group?.name)
        assertEquals("南方朱雀七宿", group?.parentGroup)
        assertEquals(2, group?.members?.size)
    }

    @Test
    fun `选中星官写回selectedCode 取消选中回落null`() {
        val layer = fixtureLayer()
        layer.select("jing")
        assertEquals("jing", layer.selectedGroup()?.code)
        layer.select(null)
        assertNull(layer.selectedGroup())
    }
}
