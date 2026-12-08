package io.legado.app.core.headinglevel

import io.legado.app.core.headinglevel.level.HeadingNode
import io.legado.app.core.headinglevel.level.LevelNormalizer
import io.legado.app.core.headinglevel.level.LevelProbe
import io.legado.app.core.headinglevel.level.LevelQuota
import org.junit.Assert.assertEquals
import org.junit.Test

// level 子包验收：五类前缀判定、未知 -1、不跳级、首节点提升 1、未知继承、配额兜底 4 与正上限压平
class LevelProbeTest {

    private fun node(index: Int, title: String, level: Int, offset: Int = 0) =
        HeadingNode(index = index, rawTitle = title, level = level, offset = offset)

    @Test
    fun `卷与部判定为一级`() {
        assertEquals(1, LevelProbe.probe("卷一 天地"))
        assertEquals(1, LevelProbe.probe("第一部 风云"))
    }

    @Test
    fun `章与回判定为二级`() {
        assertEquals(2, LevelProbe.probe("第十二章 归途"))
        assertEquals(2, LevelProbe.probe("第三回 相逢"))
    }

    @Test
    fun `节判定为三级`() {
        assertEquals(3, LevelProbe.probe("第3节：夜雨"))
    }

    @Test
    fun `序楔子尾声判定为前置后置`() {
        assertEquals(0, LevelProbe.probe("序"))
        assertEquals(0, LevelProbe.probe("楔子"))
        assertEquals(0, LevelProbe.probe("尾声"))
    }

    @Test
    fun `未知前缀与空串回退负一`() {
        assertEquals(-1, LevelProbe.probe("清风徐来"))
        assertEquals(-1, LevelProbe.probe(""))
    }

    @Test
    fun `归一不跳级`() {
        val nodes = listOf(node(0, "卷一", 1), node(1, "第三篇", 3))
        val out = LevelNormalizer.normalize(nodes)
        assertEquals(1, out[0].level)
        assertEquals(2, out[1].level) // 3 压到上一级 +1 = 2
    }

    @Test
    fun `首个正层级节点提升到一`() {
        val out = LevelNormalizer.normalize(listOf(node(0, "第三篇", 3)))
        assertEquals(1, out[0].level)
    }

    @Test
    fun `未知层级继承前值`() {
        val out = LevelNormalizer.normalize(listOf(node(0, "章一", 1), node(1, "残篇", -1)))
        assertEquals(1, out[1].level)
    }

    @Test
    fun `配额上限非法兜底四`() {
        val out = LevelQuota.cap(listOf(node(0, "深篇", 5)), 0)
        assertEquals(4, out[0].level)
    }

    @Test
    fun `配额正上限压平`() {
        val out = LevelQuota.cap(listOf(node(0, "三节", 3), node(1, "五节", 5)), 2)
        assertEquals(2, out[0].level)
        assertEquals(2, out[1].level)
    }
}
