package io.legado.app.help.bubble

import io.legado.app.help.bubble.contract.Action
import io.legado.app.help.chrono.ContextAnchor
import io.legado.app.ui.book.read.ink.InkActionDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * 切片-27 缺口 27-8 · 国学宇宙观多字词识别与气泡链验收（纯 JVM，不构造 Context / Intent）。
 * 口径：节气 / 月令 / 干支 / 星宿 / 五行多字词命中；单字不命中；最长匹配整词不拆；普通词不误报；
 * 主路径出「观」动作气泡；道相路由复用既有 CosmoView 分支，不新增 Action 子类。
 */
class CosmoProviderTest {

    @Before
    fun setUp() = ContextAnchor.reset()

    @After
    fun tearDown() = ContextAnchor.reset()

    @Test
    fun `节气立春冬至命中 走节气类 出 cosmo 观动作`() {
        val lichun = CosmoProvider.query("立春", ContextAnchor)
        assertNotNull(lichun)
        assertEquals(BubbleKind.WORD, lichun!!.kind)
        assertEquals(CosmoCategory.JIEQI, categoryOf(lichun))
        val action = actionOf(lichun)
        assertEquals("cosmo-jieqi", action.type)
        assertEquals("cosmo:节气:立春", action.artifactId)
        assertEquals(CosmoCategory.JIEQI, categoryOf(CosmoProvider.query("冬至", ContextAnchor)!!))
    }

    @Test
    fun `月令孟春命中 干支甲子整词命中 星宿角宿命中`() {
        assertEquals(CosmoCategory.YUELING, categoryOf(CosmoProvider.query("孟春", ContextAnchor)!!))
        val jiazi = CosmoProvider.query("甲子", ContextAnchor)
        assertNotNull(jiazi)
        assertEquals(BubbleKind.GANZHI, jiazi!!.kind)
        assertEquals(CosmoCategory.GANZHI, categoryOf(jiazi))
        // 甲与丑奇偶错配，非六十甲子闭合词，不命中。
        assertNull(CosmoTermRecognizer.recognize("甲丑"))
        assertEquals(CosmoCategory.XIUXIU, categoryOf(CosmoProvider.query("角宿", ContextAnchor)!!))
    }

    @Test
    fun `五行总称德行盛德短语命中 单字一律不命中`() {
        listOf("五行", "曲直", "炎上", "稼穑", "从革", "润下", "盛德在木", "盛德在水").forEach { term ->
            val hit = CosmoTermRecognizer.recognize(term)
            assertNotNull("五行多字词应命中: $term", hit)
            assertEquals(CosmoCategory.WUXING, hit!!.category)
        }
        listOf("春", "木", "金", "水", "火", "土").forEach { single ->
            assertNull("单字不应命中: $single", CosmoTermRecognizer.recognize(single))
        }
    }

    @Test
    fun `最长匹配 立春与甲子整词不拆 普通词不误报`() {
        val lichun = CosmoTermRecognizer.matchAt("立春日暖", 0)
        assertNotNull(lichun)
        assertEquals("立春", lichun!!.token)
        val jiazi = CosmoTermRecognizer.matchAt("甲子岁末", 0)
        assertNotNull(jiazi)
        assertEquals("甲子", jiazi!!.token)
        listOf("读书", "孔子", "太阳", "河水", "火灾", "春天").forEach { word ->
            assertNull("普通词不应命中: $word", CosmoTermRecognizer.recognize(word))
        }
    }

    @Test
    fun `解析主路径接入 cosmo 槽 命中出观动作气泡`() {
        val bubble = DefaultBubbleResolver.resolve("立春之日，东风解冻", 0)
        assertNotNull(bubble)
        assertEquals(BubbleKind.WORD, bubble!!.kind)
        assertEquals("立春", bubble.token)
        assertTrue("出处行必须标注节气来源", bubble.source.contains("节气"))
        assertEquals("cosmo-jieqi", actionOf(bubble).type)
    }

    @Test
    fun `道相路由复用既有 CosmoView 分支 词条透传相位锚点`() {
        val route = InkActionDispatcher.route(
            Action.OpenArtifact("cosmo:节气:立春", "cosmo-jieqi"), ContextAnchor,
        )
        assertTrue(route is InkActionDispatcher.InkRoute.CosmoView)
        val cosmo = route as InkActionDispatcher.InkRoute.CosmoView
        assertEquals("cosmo", cosmo.phase)
        assertEquals("立春", cosmo.direction)
        assertEquals("孟春", cosmo.yueLingMonth)
        // 非 cosmo 类型 OpenArtifact 回落名物图鉴路由，不走道相分支。
        val artifactRoute = InkActionDispatcher.route(
            Action.OpenArtifact("ART-001", "sword"), ContextAnchor,
        )
        assertTrue(artifactRoute is InkActionDispatcher.InkRoute.Artifact)
    }

    private fun actionOf(bubble: BubbleContent): Action.OpenArtifact =
        bubble.actions.single() as Action.OpenArtifact

    private fun categoryOf(bubble: BubbleContent): CosmoCategory =
        CosmoCategory.entries.first { it.cosmoType == actionOf(bubble).type }
}
