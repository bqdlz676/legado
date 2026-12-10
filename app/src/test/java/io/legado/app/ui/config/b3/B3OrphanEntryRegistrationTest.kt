package io.legado.app.ui.config.b3

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * 基线孤儿入口挂接注册点断言（纯 JVM，无 Compose / Android 容器依赖）。
 *
 * 断言链路：
 *  - [B3OrphanEntry] 登记表：id / 目标全限定名 / extra 约定稳定非空、无重复，Activity 与
 *    SHEET 分类穷尽；行 → Intent 目标类名映射与宿主伴生 launchIntent 约定一致；
 *  - Manifest：已注册宿主 Activity 均在册且 `exported=false`；ConfigActivity 在册；
 *  - 三语言 strings：每条新行的标题 / 摘要键在 values / values-zh / values-zh-rHK 齐备；
 *  - 源码接线：设置页分组工厂引用各宿主，inspector 三弹层目标与挂载齐备，不留假接线。
 *
 * 目标类名以全限定名字面量钉死，测试侧不加载 Android Activity 类，保持纯 JVM 可跑。
 */
class B3OrphanEntryRegistrationTest {

    private companion object {
        const val MANIFEST = "src/main/AndroidManifest.xml"
        const val GROUPS_SOURCE = "src/main/java/io/legado/app/ui/config/b3/B3SettingGroups.kt"
        const val TARGETS_SOURCE = "src/main/java/io/legado/app/ui/config/b3/B3SheetTargets.kt"
        const val SCREEN_SOURCE = "src/main/java/io/legado/app/ui/config/b3/B3SettingScreen.kt"

        const val ASTRO_HOST = "io.legado.app.ui.map.inspect.AstroInspectHostActivity"
        const val CHRONICLE_HOST = "io.legado.app.ui.map.chronicle.ChronicleHostActivity"
        const val PROJROUTE_HOST = "io.legado.app.ui.map.projroute.ProjRouteHostActivity"
        const val SPEC_HOST = "io.legado.app.ui.skin.spec.SpecBookHostActivity"
        const val REPLAY_HOST = "io.legado.app.ui.map.replay.ReplayActivity"
        const val CONFIG_HOST = "io.legado.app.ui.config.ConfigActivity"

        const val SHEET_CONTRAST = "io.legado.app.ui.config.inspector.ContrastCheckSheet"
        const val SHEET_DIMMASK = "io.legado.app.ui.config.inspector.DimmaskPreviewSheet"
        const val SHEET_FONTSIZE = "io.legado.app.ui.config.inspector.FontsizeLadderSheet"

        val STRING_RES_DIRS = listOf("values", "values-zh", "values-zh-rHK")
    }

    private fun projectFile(pathInApp: String): File =
        sequenceOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull(File::isFile)
            ?: error("Missing project file: $pathInApp")

    private fun manifestActivities(): Map<String, Element> {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = false
        val doc = factory.newDocumentBuilder().parse(projectFile(MANIFEST))
        // 清单未写 package 属性时取 AGP namespace（app/build.gradle: namespace = 'io.legado.app'）。
        val packageName = doc.documentElement.getAttribute("package").ifBlank { "io.legado.app" }
        val map = HashMap<String, Element>()
        val nodes = doc.getElementsByTagName("activity")
        for (i in 0 until nodes.length) {
            val el = nodes.item(i) as Element
            val raw = el.getAttribute("android:name")
            val fqn = when {
                raw.startsWith(".") -> packageName + raw
                raw.startsWith("io.legado.app.") -> raw
                raw.contains(".") -> raw
                else -> "$packageName.$raw"
            }
            map[fqn] = el
        }
        return map
    }

    private fun stringsText(dir: String): String =
        projectFile("src/main/res/$dir/strings.xml").readText()

    // ── 登记表完整性 ──────────────────────────────────────────────────────

    @Test
    fun `entry table contains all thirteen orphan rows`() {
        assertEquals(13, B3OrphanEntry.entries.size)
    }

    @Test
    fun `entry ids are non blank and distinct`() {
        val ids = B3OrphanEntry.entries.map { it.id }
        ids.forEach { assertTrue("条目 id 不可为空", it.isNotBlank()) }
        assertEquals(ids.distinct(), ids)
    }

    @Test
    fun `entry byId round trips and rejects unknown key`() {
        B3OrphanEntry.entries.forEach { entry ->
            assertEquals(entry, B3OrphanEntry.byId(entry.id))
        }
        assertNull(B3OrphanEntry.byId(null))
        assertNull(B3OrphanEntry.byId("not_registered"))
    }

    @Test
    fun `entry title summary resources and keywords are present`() {
        B3OrphanEntry.entries.forEach { entry ->
            assertTrue("标题资源不可为 0", entry.titleRes != 0)
            assertTrue("摘要资源不可为 0", entry.summaryRes != 0)
            assertTrue("搜索别名不可为空", entry.keywords.isNotEmpty())
        }
    }

    @Test
    fun `entry target fqn is fully qualified and distinct`() {
        val fqns = B3OrphanEntry.entries.map { it.targetFqn }
        val fqnRegex = Regex("^[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)+$")
        fqns.forEach { fqn ->
            assertTrue("目标全限定名形态非法: $fqn", fqnRegex.matches(fqn))
        }
        // 六个 Activity 目标互不相同；三个弹层目标互不相同。
        val activityFqns = B3OrphanEntry.entries.filter { it.kind == B3OrphanKind.ACTIVITY }.map { it.targetFqn }
        assertEquals(activityFqns.distinct(), activityFqns)
    }

    // ── 行 → Intent 目标类名映射 ──────────────────────────────────────────

    @Test
    fun `astro three rows target inspect host with mark loss rank extras`() {
        val astro = B3OrphanEntry.entries.filter { it.targetFqn == ASTRO_HOST }
        assertEquals(3, astro.size)
        assertEquals(setOf("mark", "loss", "rank"), astro.map { it.extraValue }.toSet())
        astro.forEach { entry ->
            assertEquals(ASTRO_HOST, entry.targetFqn)
            assertEquals("inspect_target", entry.extraKey)
            assertEquals(B3OrphanKind.ACTIVITY, entry.kind)
        }
        assertEquals("mark", B3OrphanEntry.ASTRO_MARK.extraValue)
        assertEquals("loss", B3OrphanEntry.ASTRO_LOSS.extraValue)
        assertEquals("rank", B3OrphanEntry.ASTRO_RANK.extraValue)
    }

    @Test
    fun `chronicle two rows target chronicle host with chronicle omen extras`() {
        val chronicle = B3OrphanEntry.entries.filter { it.targetFqn == CHRONICLE_HOST }
        assertEquals(2, chronicle.size)
        assertEquals(setOf("chronicle", "omen"), chronicle.map { it.extraValue }.toSet())
        chronicle.forEach { entry ->
            assertEquals(CHRONICLE_HOST, entry.targetFqn)
            assertEquals("chronicle_target", entry.extraKey)
            assertEquals(B3OrphanKind.ACTIVITY, entry.kind)
        }
        assertEquals("chronicle", B3OrphanEntry.CHRONICLE_EVENT.extraValue)
        assertEquals("omen", B3OrphanEntry.CHRONICLE_OMEN.extraValue)
    }

    @Test
    fun `projroute two rows target projroute host with proj route extras`() {
        val proj = B3OrphanEntry.entries.filter { it.targetFqn == PROJROUTE_HOST }
        assertEquals(2, proj.size)
        assertEquals(setOf("proj", "route"), proj.map { it.extraValue }.toSet())
        proj.forEach { entry ->
            assertEquals(PROJROUTE_HOST, entry.targetFqn)
            assertEquals("projroute_target", entry.extraKey)
            assertEquals(B3OrphanKind.ACTIVITY, entry.kind)
        }
        assertEquals("proj", B3OrphanEntry.PROJ_PROJECT.extraValue)
        assertEquals("route", B3OrphanEntry.PROJ_ROUTE.extraValue)
    }

    @Test
    fun `spec book row targets spec host without extra`() {
        assertEquals(SPEC_HOST, B3OrphanEntry.SPEC_BOOK.targetFqn)
        assertEquals(B3OrphanKind.ACTIVITY, B3OrphanEntry.SPEC_BOOK.kind)
        assertNull(B3OrphanEntry.SPEC_BOOK.extraKey)
        assertNull(B3OrphanEntry.SPEC_BOOK.extraValue)
    }

    @Test
    fun `replay row targets replay activity without extra`() {
        assertEquals(REPLAY_HOST, B3OrphanEntry.REPLAY.targetFqn)
        assertEquals(B3OrphanKind.ACTIVITY, B3OrphanEntry.REPLAY.kind)
        assertNull(B3OrphanEntry.REPLAY.extraKey)
        assertNull(B3OrphanEntry.REPLAY.extraValue)
    }

    @Test
    fun `config row targets config activity with configTag otherConfig`() {
        assertEquals(CONFIG_HOST, B3OrphanEntry.CONFIG.targetFqn)
        assertEquals(B3OrphanKind.ACTIVITY, B3OrphanEntry.CONFIG.kind)
        assertEquals("configTag", B3OrphanEntry.CONFIG.extraKey)
        assertEquals("otherConfig", B3OrphanEntry.CONFIG.extraValue)
    }

    @Test
    fun `inspector three rows target sheet composables without extra`() {
        assertEquals(SHEET_CONTRAST, B3OrphanEntry.INSPECT_CONTRAST.targetFqn)
        assertEquals(SHEET_DIMMASK, B3OrphanEntry.INSPECT_DIMMASK.targetFqn)
        assertEquals(SHEET_FONTSIZE, B3OrphanEntry.INSPECT_FONTSIZE.targetFqn)
        listOf(
            B3OrphanEntry.INSPECT_CONTRAST,
            B3OrphanEntry.INSPECT_DIMMASK,
            B3OrphanEntry.INSPECT_FONTSIZE,
        ).forEach { entry ->
            assertEquals(B3OrphanKind.SHEET, entry.kind)
            assertNull(entry.extraKey)
            assertNull(entry.extraValue)
        }
    }

    // ── Manifest 注册 ─────────────────────────────────────────────────────

    @Test
    fun `registered activity hosts are exported false`() {
        val activities = manifestActivities()
        listOf(ASTRO_HOST, CHRONICLE_HOST, PROJROUTE_HOST, SPEC_HOST, REPLAY_HOST).forEach { fqn ->
            assertTrue("Manifest 必须注册 $fqn", activities.containsKey(fqn))
            val el = activities.getValue(fqn)
            assertEquals("宿主仅内部拉起，必须 exported=false", "false", el.getAttribute("android:exported"))
        }
    }

    @Test
    fun `config activity is registered in manifest`() {
        val activities = manifestActivities()
        assertTrue("Manifest 必须注册 $CONFIG_HOST", activities.containsKey(CONFIG_HOST))
    }

    // ── 三语言 strings 增量 ──────────────────────────────────────────────

    @Test
    fun `new row title and summary keys exist in all three languages`() {
        STRING_RES_DIRS.forEach { dir ->
            val text = stringsText(dir)
            B3OrphanEntry.entries.forEach { entry ->
                val titleKey = "orphan_${entry.id}_title"
                val summaryKey = "orphan_${entry.id}_summary"
                assertTrue("$dir 缺少标题键 $titleKey", text.contains("<string name=\"$titleKey\""))
                assertTrue("$dir 缺少摘要键 $summaryKey", text.contains("<string name=\"$summaryKey\""))
            }
        }
    }

    // ── 源码接线 ──────────────────────────────────────────────────────────

    @Test
    fun `groups launcher references every registered host activity`() {
        val groups = projectFile(GROUPS_SOURCE).readText()
        assertTrue(groups.contains("AstroInspectHostActivity.launchIntent"))
        assertTrue(groups.contains("ChronicleHostActivity.launchIntent"))
        assertTrue(groups.contains("ProjRouteHostActivity.launchIntent"))
        assertTrue(groups.contains("SpecBookHostActivity.launchIntent"))
        assertTrue(groups.contains("ReplayActivity::class.java"))
        assertTrue(groups.contains("ConfigActivity::class.java"))
        assertTrue(groups.contains("B3SheetTarget.ContrastCheck"))
        assertTrue(groups.contains("B3SheetTarget.DimmaskPreview"))
        assertTrue(groups.contains("B3SheetTarget.FontsizeLadder"))
    }

    @Test
    fun `sheet targets define three inspector objects and screen mounts them`() {
        val targets = projectFile(TARGETS_SOURCE).readText()
        assertTrue(targets.contains("data object ContrastCheck"))
        assertTrue(targets.contains("data object DimmaskPreview"))
        assertTrue(targets.contains("data object FontsizeLadder"))

        val screen = projectFile(SCREEN_SOURCE).readText()
        assertTrue(screen.contains("ContrastCheckSheet("))
        assertTrue(screen.contains("DimmaskPreviewSheet("))
        assertTrue(screen.contains("FontsizeLadderSheet("))
    }
}
