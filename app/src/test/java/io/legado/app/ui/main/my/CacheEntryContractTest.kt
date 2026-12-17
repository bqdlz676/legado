package io.legado.app.ui.main.my

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * 缓存管理直达入口接线契约（纯 JVM，无 Compose / Android 运行时依赖）。
 *
 * 断言链路：
 *  - Manifest 注册 `CacheActivity`（singleTop，内部拉起）；
 *  - 「我的」书库组行 import 该宿主，枚举档 / ProfileEntry / dispatch 分支齐备；
 *  - 分派经既有 `launchProfileIntent` 兜底构造 Intent，不自拼 extra、不内嵌 `CacheScreen`；
 *  - Activity 全限定名与注册名一致，不留孤儿 / 错挂组件。
 *
 * 文案字面量逐字抄自生产屏，不在测试内另造第二套口径。
 */
class CacheEntryContractTest {

    private companion object {
        const val ACTIVITY_FQN = "io.legado.app.ui.book.cache.CacheActivity"
        const val MANIFEST = "src/main/AndroidManifest.xml"
        const val MY_SCREEN = "src/main/java/io/legado/app/ui/main/my/MyProfileScreen.kt"
        const val ACTIVITY_SOURCE = "src/main/java/io/legado/app/ui/book/cache/CacheActivity.kt"
        const val APP_PACKAGE = "io.legado.app"
    }

    private fun projectFile(pathInApp: String): File =
        sequenceOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull(File::isFile)
            ?: error("Missing project file: $pathInApp")

    private fun activities(): Map<String, Element> {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = false
        val doc = factory.newDocumentBuilder().parse(projectFile(MANIFEST))
        val map = HashMap<String, Element>()
        val nodes = doc.getElementsByTagName("activity")
        for (i in 0 until nodes.length) {
            val el = nodes.item(i) as Element
            val raw = el.getAttribute("android:name")
            // Manifest 相对名（.ui.book.cache.CacheActivity）按应用包名归一为全限定名。
            val fqn = if (raw.startsWith(".")) APP_PACKAGE + raw else raw
            map[fqn] = el
        }
        return map
    }

    @Test
    fun `缓存宿主已在 Manifest 注册且 singleTop`() {
        val activities = activities()
        assertTrue("Manifest 必须注册 $ACTIVITY_FQN", activities.containsKey(ACTIVITY_FQN))
        val el = activities.getValue(ACTIVITY_FQN)
        assertEquals("缓存宿主 launchMode 保持 singleTop", "singleTop", el.getAttribute("android:launchMode"))
    }

    @Test
    fun `我的页缓存组挂缓存管理行`() {
        val source = projectFile(MY_SCREEN).readText()
        assertTrue("我的页必须 import 缓存宿主", source.contains("import io.legado.app.ui.book.cache.CacheActivity"))
        assertTrue("枚举必须有 CACHE_BOOK 档", source.contains("CACHE_BOOK,"))
        assertTrue("书库组条目标题「缓存管理」", source.contains("title = \"缓存管理\""))
        assertTrue("条目副文案锚定", source.contains("summary = \"离线章节 · 缓存任务 · 导出\""))
        assertTrue("条目目标枚举 CACHE_BOOK", source.contains("target = ProfileTarget.CACHE_BOOK"))
    }

    @Test
    fun `分派分支经既有兜底拉起缓存宿主`() {
        val source = projectFile(MY_SCREEN).readText()
        assertTrue("dispatch 必须有 CACHE_BOOK 分支", source.contains("ProfileTarget.CACHE_BOOK ->"))
        assertTrue("Intent 指向 CacheActivity", source.contains("Intent(this, CacheActivity::class.java)"))
        assertTrue(
            "复用既有 launchProfileIntent 兜底",
            source.contains("launchProfileIntent(Intent(this, CacheActivity::class.java), \"缓存管理\")")
        )
    }

    @Test
    fun `我的页不内嵌缓存屏组件`() {
        val source = projectFile(MY_SCREEN).readText()
        assertFalse("我的页不得内嵌 CacheScreen", source.contains("CacheScreen"))
    }

    @Test
    fun `注册名与 Activity 全限定名一致`() {
        val activities = activities()
        assertTrue(activities.containsKey(ACTIVITY_FQN))
        val source = projectFile(ACTIVITY_SOURCE).readText()
        assertTrue(source.contains("package io.legado.app.ui.book.cache"))
        assertTrue(source.contains("class CacheActivity"))
    }
}
