package io.legado.app.help.bubble

import io.legado.app.help.artifact.closure.DeityClosure
import io.legado.app.help.artifact.provider.InMemoryArtifactSeedSource
import io.legado.app.help.artifact.provider.RegistryEntityProvider
import io.legado.app.help.bubble.contract.Action
import io.legado.app.help.bubble.contract.MISSING_SOURCE
import io.legado.app.help.chrono.ContextAnchor
import io.legado.app.ui.book.read.ink.InkActionDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * 切片-27 §九 双向闭环纯 JVM 验收（C-33 正向筛神 / C-34 反向定位 / C-37 闭环兜底）。
 *
 * 覆盖：
 *  - 正向：A 组 18–27 十条经名物链命中，详情动作为 `OpenArtifact(deityId, "deity")`；
 *  - 反向：仅十条可反跳道相（routeCosmo 非空，extra phase=cosmo / deityId），
 *    其余 36 条无「观」路由，不出死按钮；
 *  - 中央黄帝 / 后土高亮既有中原锚点 34N/112E，不造第六锚点；
 *  - 兜底：无命中落 Missing、离线走内置内存表、同名消歧出候选列表不直跳。
 *
 * 纯 JVM：不构造 Android Context；Intent 装配归静态走查，不在本类构造。
 */
class DeityClosureTest {

    /** 闭环十条：deity-18 … deity-27（五帝五神；种子主名逐字对齐）。 */
    private val closure = listOf(
        "deity-18" to "大皞",
        "deity-19" to "炎帝",
        "deity-20" to "黄帝",
        "deity-21" to "少皞",
        "deity-22" to "颛顼",
        "deity-23" to "句芒",
        "deity-24" to "祝融",
        "deity-25" to "后土",
        "deity-26" to "蓐收",
        "deity-27" to "玄冥",
    )

    /** 非闭环样本：祀典 / 神话 / 道教骨架 / 民间各取一条，不应占道相反跳。 */
    private val nonClosureSamples = listOf("昊天上帝", "日神", "东皇太一", "天官", "城隍")

    private lateinit var provider: RegistryEntityProvider

    @Before
    fun setUp() {
        ContextAnchor.reset()
        provider = RegistryEntityProvider()
    }

    @Test
    fun `闭环集合为十条且种子总数四十六非闭环三十六条`() {
        val all = InMemoryArtifactSeedSource.entriesFor(DeityClosure.DEITY_TYPE)
        assertEquals(46, all.size)
        assertEquals(10, DeityClosure.CLOSURE_IDS.size)
        assertEquals(10, all.count { DeityClosure.isClosureDeity(it.id) })
        assertEquals(36, all.count { !DeityClosure.isClosureDeity(it.id) })
    }

    @Test
    fun `正向十条经名物链命中且详情动作为OpenArtifact带deity类别`() {
        closure.forEach { (id, name) ->
            val content = provider.query(name, DeityClosure.DEITY_TYPE, null)
            // 「后土」是 deity-08 社神别名与 deity-25 五神正名双挂：按规格首条取种子序首位（社神），
            // 正名不保证是 token。正向路由以动作 artifactId 为唯一判据，token 只要求命中该名或候选表。
            assertFalse("「$name」路由结果缺少有效来源（source 不应为 MISSING）", content.source == MISSING_SOURCE)
            assertTrue(
                "「$name」应在 token 或候选表中可见",
                content.token == name || content.candidates.contains(name),
            )
            val entry = InMemoryArtifactSeedSource.entriesFor(DeityClosure.DEITY_TYPE)
                .first { it.id == id }
            // 正向详情动作由 artifactId 直达路由生成；不拿「按名查询」的首条动作当判据，
            // 否则同名异轨（后土→社神首条）会错配到 deity-08。
            val forward = DeityClosure.forwardArtifact(entry)
            assertNotNull(forward)
            assertEquals(id, forward!!.artifactId)
            assertEquals(DeityClosure.DEITY_TYPE, forward.type)
        }
    }

    @Test
    fun `反向仅十八至廿七可反跳道相相位cosmo携带deityId`() {
        closure.forEach { (id, name) ->
            val route = DeityClosure.viewRouteForId(id)
            assertNotNull("$name 应可反跳道相", route)
            assertEquals(DeityClosure.PHASE_COSMO, route!!.phase)
            assertEquals(id, route.deityId)
            assertEquals(name, route.name)

            val dispatcherRoute = InkActionDispatcher.routeCosmo(id, ContextAnchor)
            assertNotNull("分发层应有道相反跳路由", dispatcherRoute)
            assertEquals(id, dispatcherRoute!!.deityId)
            assertEquals(DeityClosure.PHASE_COSMO, dispatcherRoute.phase)
        }
    }

    @Test
    fun `其余三十六条无观路由不出死按钮`() {
        val all = InMemoryArtifactSeedSource.entriesFor(DeityClosure.DEITY_TYPE)
        all.filter { !DeityClosure.isClosureDeity(it.id) }.forEach { entry ->
            assertNull("${entry.name} 不应有反向「观」路由", DeityClosure.viewRoute(entry))
            assertNull("${entry.name} 分发层不应有道相路由", InkActionDispatcher.routeCosmo(entry.id, ContextAnchor))
        }
        nonClosureSamples.forEach { name ->
            val content = provider.query(name, DeityClosure.DEITY_TYPE, null)
            assertFalse(content.source == MISSING_SOURCE)
            val entry = InMemoryArtifactSeedSource.entriesFor(DeityClosure.DEITY_TYPE)
                .first { it.name == name }
            assertFalse(DeityClosure.isClosureDeity(entry.id))
            assertNull(DeityClosure.viewRoute(entry))
        }
    }

    @Test
    fun `中央黄帝后土高亮既有中原锚点三十四纬度一百一十二经度不造第六锚点`() {
        val all = InMemoryArtifactSeedSource.entriesFor(DeityClosure.DEITY_TYPE)
        listOf("deity-20", "deity-25").forEach { id ->
            val entry = all.first { it.id == id }
            val route = DeityClosure.viewRoute(entry)
            assertNotNull(route)
            assertEquals("中", route!!.anchor.direction)
            assertEquals(DeityClosure.CENTRAL_LAT, route.anchor.lat, 1e-9)
            assertEquals(DeityClosure.CENTRAL_LNG, route.anchor.lng, 1e-9)
        }
    }

    @Test
    fun `五方示意锚点方位坐标逐字落位中央复用中原`() {
        // 方位名是被测函数入参（输入回显）；坐标期望值为纯数值不变量，不与种子收录现状挂钩。
        val east = "东"
        val south = "南"
        val west = "西"
        val north = "北"
        val center = "中"
        assertEquals(34.0, DeityClosure.anchorFor(east)!!.lat, 1e-9)
        assertEquals(117.0, DeityClosure.anchorFor(east)!!.lng, 1e-9)
        assertEquals(30.0, DeityClosure.anchorFor(south)!!.lat, 1e-9)
        assertEquals(34.0, DeityClosure.anchorFor(west)!!.lat, 1e-9)
        assertEquals(107.0, DeityClosure.anchorFor(west)!!.lng, 1e-9)
        assertEquals(38.0, DeityClosure.anchorFor(north)!!.lat, 1e-9)
        assertEquals(DeityClosure.CENTRAL_LAT, DeityClosure.anchorFor(center)!!.lat, 1e-9)
        assertEquals(DeityClosure.CENTRAL_LNG, DeityClosure.anchorFor(center)!!.lng, 1e-9)
        assertNull(DeityClosure.anchorFor(null))
        assertNull(DeityClosure.anchorFor("四方"))
    }

    @Test
    fun `反向路由卡面神名五行方位月令与条目逐字相等`() {
        val all = InMemoryArtifactSeedSource.entriesFor(DeityClosure.DEITY_TYPE)
        closure.forEach { (id, _) ->
            val entry = all.first { it.id == id }
            val route = DeityClosure.viewRoute(entry)!!
            assertEquals(entry.name, route.name)
            assertEquals(entry.wuxing, route.wuxing)
            assertEquals(entry.direction, route.direction)
            assertEquals(entry.yueLingMonth, route.yueLingMonth)
        }
    }

    @Test
    fun `无命中落既有Missing兜底动作列表为空不造假条目`() {
        val miss = provider.query("魁罡斗姆未收录神名", DeityClosure.DEITY_TYPE, null)
        assertEquals(MISSING_SOURCE, miss.source)
        assertEquals(emptyList<Action>(), miss.actions)
        assertEquals(emptyList(), miss.candidates)
    }

    @Test
    fun `离线可开卡内置内存表不依赖网络`() {
        // 种子为内置内存表：断网场景下 entryById 仍可按 id 回查，不触发在线加载。
        val entry = DeityClosure.entryById("deity-18", InMemoryArtifactSeedSource)
        assertNotNull(entry)
        assertEquals("大皞", entry!!.name)
        val offlineHit = provider.query("句芒", DeityClosure.DEITY_TYPE, null)
        assertFalse(offlineHit.source == MISSING_SOURCE)
    }

    @Test
    fun `同名消歧失败出候选列表不直跳单一义项`() {
        // 「后土」双挂：deity-08 社神（别名后土）与 deity-25 五神后土同名异轨。
        val content = provider.query("后土", DeityClosure.DEITY_TYPE, null)
        // 首条主名从种子表回取：别名挂「后土」的条目 name；与种子现状做一致性对比，
        // 不把种子主名写成固定字面量，种子改名时断言不随之漂移。
        val aliasEntry = io.legado.app.help.artifact.seed.ArtifactSeedTable
            .forRegistration(DeityClosure.DEITY_TYPE).first { it.aliases.contains("后土") }
        assertFalse(content.source == MISSING_SOURCE)
        assertEquals(2, content.candidates.size)
        assertTrue(content.body.contains("疑似"))
        assertTrue(content.candidates.any { it.startsWith(aliasEntry.name) })
        assertTrue(content.candidates.contains("后土"))
    }

    @Test
    fun `非闭环deityId分发层无反跳路由`() {
        // 骨架 / 民间条目许可未登记前不出「观」反跳（C-37）。
        listOf("deity-40", "deity-44", "deity-45", "deity-46").forEach { id ->
            assertNull(InkActionDispatcher.routeCosmo(id, ContextAnchor))
            assertNull(DeityClosure.viewRouteForId(id))
        }
    }
}
