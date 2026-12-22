package io.legado.app.ui.main.my

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * 书源管理直达入口接线契约（纯 JVM，无 Compose / Android 运行时依赖）。
 *
 * 断言链路：
 *  - Manifest 注册 `BookSourceActivity`（singleTop，内部拉起）；
 *  - 「我的」书库组行 import 该宿主，枚举档 / ProfileEntry / dispatch 分支齐备；
 *  - 分派经既有 `launchProfileIntent` 兜底构造 Intent，不自拼 extra、不内嵌 `SourceManageScreen`；
 *  - Activity 全限定名与注册名一致，不留孤儿 / 错挂组件。
 *
 * 文案字面量逐字抄自生产屏，不在测试内另造第二套口径。
 */
class BookSourceEntryContractTest {

    private companion object {
        const val ACTIVITY_FQN = "io.legado.app.ui.book.source.manage.BookSourceActivity"
        const val MANIFEST = "src/main/AndroidManifest.xml"
        const val MY_SCREEN = "src/main/java/io/legado/app/ui/main/my/MyProfileScreen.kt"
        const val ACTIVITY_SOURCE = "src/main/java/io/legado/app/ui/book/source/manage/BookSourceActivity.kt"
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
            // Manifest 相对名（.ui.book.source.manage.BookSourceActivity）按应用包名归一为全限定名。
            val fqn = if (raw.startsWith(".")) APP_PACKAGE + raw else raw
            map[fqn] = el
        }
        return map
    }

    @Test
    fun `书源宿主已在 Manifest 注册且 singleTop`() {
        val activities = activities()
        assertTrue("Manifest 必须注册 $ACTIVITY_FQN", activities.containsKey(ACTIVITY_FQN))
        val el = activities.getValue(ACTIVITY_FQN)
        assertEquals("书源宿主 launchMode 保持 singleTop", "singleTop", el.getAttribute("android:launchMode"))
    }

    @Test
    fun `我的页书库组挂书源管理行`() {
        val source = projectFile(MY_SCREEN).readText()
        assertTrue("我的页必须 import 书源宿主", source.contains("import io.legado.app.ui.book.source.manage.BookSourceActivity"))
        assertTrue("枚举必须有 BOOK_SOURCE 档", source.contains("BOOK_SOURCE,"))
        // W2 把硬编码文案迁入 strings 资源（多语言同源），源码断言改为钉资源键，中文值另行核对。
        assertTrue("书库组条目标题走 my_entry_source_title", source.contains("my_entry_source_title"))
        assertTrue("条目副文案走 my_entry_source_summary", source.contains("my_entry_source_summary"))
        // W2 列表项改为位置参数构造，断言目标枚举仍指向 BOOK_SOURCE。
        assertTrue("条目目标枚举 BOOK_SOURCE", source.contains("ProfileTarget.BOOK_SOURCE)"))
    }

    @Test
    fun `分派分支经既有兜底拉起书源宿主`() {
        val source = projectFile(MY_SCREEN).readText()
        assertTrue("dispatch 必须有 BOOK_SOURCE 分支", source.contains("ProfileTarget.BOOK_SOURCE ->"))
        assertTrue("Intent 指向 BookSourceActivity", source.contains("Intent(this, BookSourceActivity::class.java)"))
        assertTrue(
            "复用既有 launchProfileIntent 兜底",
            source.contains("launchProfileIntent(Intent(this, BookSourceActivity::class.java), \"书源管理\")")
        )
    }

    @Test
    fun `我的页不内嵌书源屏幕组件`() {
        val source = projectFile(MY_SCREEN).readText()
        assertFalse("我的页不得内嵌 SourceManageScreen", source.contains("SourceManageScreen"))
    }

    @Test
    fun `注册名与 Activity 全限定名一致`() {
        val activities = activities()
        assertTrue(activities.containsKey(ACTIVITY_FQN))
        val source = projectFile(ACTIVITY_SOURCE).readText()
        assertTrue(source.contains("package io.legado.app.ui.book.source.manage"))
        assertTrue(source.contains("class BookSourceActivity"))
    }
}
