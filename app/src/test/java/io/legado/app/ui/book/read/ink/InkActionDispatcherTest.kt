package io.legado.app.ui.book.read.ink

import io.legado.app.help.bubble.contract.Action
import io.legado.app.help.chrono.ContextAnchor
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

/**
 * 落文 · 气泡动作分发路由单测（切片-02 §1 Action 冻结五子类；模块契约 §2 气泡契约）。
 *
 * 纯函数层测 [InkActionDispatcher.route] 与 [InkActionDispatcher.canDispatch]：
 * 五子类动作 → Map / Person / Relation / Timeline / Artifact 路由映射、字段透传、地名回退口径、
 * 年代取共享锚点年。Intent 装配属 Android 层，JVM 不构造 Context；Relation / Artifact 分支
 * extra 键按仓内既有源码走查口径核对（读装配源码断言 extra 键，与 Activity 读取键同符号）。
 */
class InkActionDispatcherTest {

    @Before
    fun setUp() {
        ContextAnchor.reset()
        ContextAnchor.setYear(-722)
    }

    @After
    fun tearDown() {
        ContextAnchor.reset()
    }

    @Test
    fun `OpenMap 有地名取地名，缺省回退 placeId，年代取锚点年`() {
        val named = InkActionDispatcher.route(
            Action.OpenMap(placeId = "P3", placeName = "洛阳"), ContextAnchor,
        ) as InkRoute.Map
        assertEquals("洛阳", named.placeName)
        assertEquals(-722, named.year)

        val fallback = InkActionDispatcher.route(
            Action.OpenMap(placeId = "P1", placeName = null), ContextAnchor,
        ) as InkRoute.Map
        assertEquals("P1", fallback.placeName)

        val blankName = InkActionDispatcher.route(
            Action.OpenMap(placeId = "P2", placeName = "  "), ContextAnchor,
        ) as InkRoute.Map
        assertEquals("P2", blankName.placeName)
    }

    @Test
    fun `OpenPerson 姓名与 personId 透传，id 可空，锚点年代一并携带`() {
        val withId = InkActionDispatcher.route(
            Action.OpenPerson("孔子", "CBDB-1"), ContextAnchor,
        ) as InkRoute.Person
        assertEquals("孔子", withId.name)
        assertEquals("CBDB-1", withId.personId)
        assertEquals(-722, withId.anchorYear)
        // 锚点标签由共享锚点构造、路由层原样透传：期望值取锚点当前 eraLabel()，不写死朝代 / 干支字面。
        assertNotNull(withId.anchorLabel)
        assertEquals(ContextAnchor.eraLabel(), withId.anchorLabel)

        val noId = InkActionDispatcher.route(Action.OpenPerson("颜回"), ContextAnchor) as InkRoute.Person
        assertEquals("颜回", noId.name)
        assertNull(noId.personId)
        assertEquals(-722, noId.anchorYear)
    }

    @Test
    fun `OpenRelation 映射关系图路由并透传姓名与锚点年代`() {
        val route = InkActionDispatcher.route(Action.OpenRelation("孔子"), ContextAnchor) as InkRoute.Relation
        assertEquals("孔子", route.name)
        assertEquals(-722, route.anchorYear)
        assertNotNull(route.anchorLabel)
        assertEquals(ContextAnchor.eraLabel(), route.anchorLabel)
    }

    @Test
    fun `Relation 路由带名时 Intent 透传 name extra，且与 Activity 读取键一致`() {
        // 纯路由层：动作姓名 → 路由模型 name（输入回显，断言透传一致性，不依赖语料收录现状）。
        val route = InkActionDispatcher.route(Action.OpenRelation("孔子"), ContextAnchor) as InkRoute.Relation
        assertEquals("孔子", route.name)

        // Intent 装配需 Android Context，JVM 单测不构造；按仓内既有源码走查缝核对 extra 键：
        // Relation 分支必须把 route.name 写入 "name"，RelationActivity 必须按同一 key 读取。
        val dispatcher = readMain("ui/book/read/ink/InkActionDispatcher.kt")
        val activity = readMain("ui/main/RelationActivity.kt")

        val relationBranch = branchOf(dispatcher, "is InkRoute.Relation ->", "is InkRoute.Timeline ->")
        assertTrue(
            "Relation 分支必须 putExtra(\"name\", route.name)",
            relationBranch.contains("putExtra(\"name\", route.name)"),
        )
        assertTrue(
            "RelationActivity 必须按 key \"name\" 读取路由姓名",
            activity.contains("intent.getStringExtra(\"name\")"),
        )
    }

    @Test
    fun `锚点未定年时人物或关系路由年代为 null，不猜年份`() {
        ContextAnchor.reset()
        val person = InkActionDispatcher.route(Action.OpenPerson("孔子"), ContextAnchor) as InkRoute.Person
        assertNull(person.anchorYear)
        assertNull(person.anchorLabel)

        val relation = InkActionDispatcher.route(Action.OpenRelation("孔子"), ContextAnchor) as InkRoute.Relation
        assertNull(relation.anchorYear)
        assertNull(relation.anchorLabel)
    }

    @Test
    fun `OpenTimeline 公元年（含公元前负数）与标题透传`() {
        val route = InkActionDispatcher.route(
            Action.OpenTimeline(-722, "隐公元年"), ContextAnchor,
        ) as InkRoute.Timeline
        assertEquals(-722, route.year)
        assertEquals("隐公元年", route.label)

        ContextAnchor.reset()
        val noLabel = InkActionDispatcher.route(Action.OpenTimeline(618), ContextAnchor) as InkRoute.Timeline
        assertEquals(618, noLabel.year)
        assertNull(noLabel.label)
    }

    @Test
    fun `锚点未定年时地图年代为 null，不猜年份`() {
        ContextAnchor.reset()
        val route = InkActionDispatcher.route(Action.OpenMap("P1"), ContextAnchor) as InkRoute.Map
        assertNull(route.year)
    }

    /** 读生产源码：兼容模块根（app/src/main/java）与仓根两种测试工作目录。 */
    private fun readMain(relative: String): String {
        val root = sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .firstOrNull { File(it, "io/legado/app/$relative").exists() }
        requireNotNull(root) { "找不到源码根: $relative" }
        return File(root, "io/legado/app/$relative").readText()
    }

    /** 截取装配 `when` 内两个分支标记之间的源码段，避免相邻分支同名 extra 串扰断言。 */
    private fun branchOf(source: String, startMark: String, endMark: String): String {
        val start = source.indexOf(startMark)
        val end = source.indexOf(endMark, start + 1)
        assertTrue("路由分支 $startMark 必须存在", start >= 0)
        assertTrue("路由分支 $endMark 必须存在且位于其后", end > start)
        return source.substring(start, end)
    }

    @Test
    fun `OpenArtifact 映射名物图鉴路由 主键与类别透传 可分发`() {
        val route = InkActionDispatcher.route(
            Action.OpenArtifact("ART-001", "sword"), ContextAnchor,
        ) as InkRoute.Artifact
        assertEquals("ART-001", route.artifactId)
        assertEquals("sword", route.type)
        assertTrue(
            InkActionDispatcher.canDispatch(Action.OpenArtifact("ART-001", "sword"), ContextAnchor),
        )
    }

    @Test
    fun `Artifact 路由装配 artifactId extra 且与详情页读取键一致`() {
        // 纯路由层：动作主键 → 路由模型 artifactId（输入回显，不断言语料收录现状）。
        val route = InkActionDispatcher.route(
            Action.OpenArtifact("ART-001", "star"), ContextAnchor,
        ) as InkRoute.Artifact
        assertEquals("ART-001", route.artifactId)

        // Intent 装配需 Android Context，JVM 单测不构造；按仓内既有源码走查缝核对 extra 键：
        // Artifact 分支必须把 artifactId 写入详情页同一 extra 键，类目 id 走 registrationId 键。
        val dispatcher = readMain("ui/book/read/ink/InkActionDispatcher.kt")
        val activity = readMain("ui/main/library/ArtifactDetailActivity.kt")

        val artifactBranch = branchOf(dispatcher, "is InkRoute.Artifact ->", "is InkRoute.CosmoView ->")
        assertTrue(
            "Artifact 分支必须 putExtra(EXTRA_ARTIFACT_ID, route.artifactId)",
            artifactBranch.contains("putExtra(ArtifactDetailActivity.EXTRA_ARTIFACT_ID, route.artifactId)"),
        )
        assertTrue(
            "Artifact 分支必须按 EXTRA_REGISTRATION_ID 透传类目登记 id",
            artifactBranch.contains("EXTRA_REGISTRATION_ID"),
        )
        assertTrue(
            "ArtifactDetailActivity 必须按 EXTRA_ARTIFACT_ID 读取条目主键",
            activity.contains("intent.getStringExtra(EXTRA_ARTIFACT_ID)"),
        )
        assertTrue(
            "ArtifactDetailActivity 必须按 EXTRA_REGISTRATION_ID 读取类目登记 id",
            activity.contains("intent.getStringExtra(EXTRA_REGISTRATION_ID)"),
        )
    }

    @Test
    fun `五类动作均有接通消费方，canDispatch 为 true`() {
        val actions = listOf(
            Action.OpenMap("P1"),
            Action.OpenPerson("孔子"),
            Action.OpenTimeline(-722),
            Action.OpenRelation("孔子"),
            Action.OpenArtifact("ART-001", "sword"),
        )
        actions.forEach { action ->
            assertTrue(InkActionDispatcher.canDispatch(action, ContextAnchor))
            assertTrue(InkActionDispatcher.route(action, ContextAnchor) != null)
        }
    }
}
