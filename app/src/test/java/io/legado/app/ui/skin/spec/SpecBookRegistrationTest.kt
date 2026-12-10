package io.legado.app.ui.skin.spec

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * 装帧规格展览入口接线契约（纯 JVM，无 Compose / Android 运行时依赖）。
 *
 * 断言链路：
 *  - Manifest 注册 `SpecBookHostActivity` 且仅内部拉起（exported=false）；
 *  - 「我的」菜单行引用同一 Activity 类（`open(SpecBookHostActivity::class.java)`）；
 *  - Activity 的唯一启动 Intent 构造口指向本类，不自拼 extra、不指向别的宿主；
 *  - Manifest 注册名与 Activity 全限定名一致，不留孤儿 / 错挂组件。
 */
class SpecBookRegistrationTest {

    private companion object {
        const val ACTIVITY_FQN = "io.legado.app.ui.skin.spec.SpecBookHostActivity"
        const val MANIFEST = "src/main/AndroidManifest.xml"
        const val MY_FRAGMENT = "src/main/java/io/legado/app/ui/main/my/MyInkFragment.kt"
        const val ACTIVITY_SOURCE = "src/main/java/io/legado/app/ui/skin/spec/SpecBookHostActivity.kt"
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
            map[el.getAttribute("android:name")] = el
        }
        return map
    }

    @Test
    fun `host activity is registered in manifest and not exported`() {
        val activities = activities()
        assertTrue("Manifest 必须注册 $ACTIVITY_FQN", activities.containsKey(ACTIVITY_FQN))
        val el = activities.getValue(ACTIVITY_FQN)
        assertEquals("装帧规格宿主仅内部拉起，必须 exported=false", "false", el.getAttribute("android:exported"))
    }

    @Test
    fun `my menu row opens the registered host activity`() {
        val source = projectFile(MY_FRAGMENT).readText()
        assertTrue("菜单行必须 import 装帧规格宿主", source.contains("import io.legado.app.ui.skin.spec.SpecBookHostActivity"))
        assertTrue("菜单行必须 open(SpecBookHostActivity::class.java)", source.contains("open(SpecBookHostActivity::class.java)"))
    }

    @Test
    fun `activity launch intent targets the host activity itself`() {
        val source = projectFile(ACTIVITY_SOURCE).readText()
        assertTrue("launchIntent 必须以 SpecBookHostActivity::class.java 构造 Intent", source.contains("Intent(context, SpecBookHostActivity::class.java)"))
        assertTrue("宿主类名必须与注册全限定名一致", source.contains("class SpecBookHostActivity"))
    }

    @Test
    fun `registered activity name matches activity fqn`() {
        val activities = activities()
        assertTrue(activities.containsKey(ACTIVITY_FQN))
        val source = projectFile(ACTIVITY_SOURCE).readText()
        assertTrue(source.contains("package io.legado.app.ui.skin.spec"))
        assertTrue(source.contains("class SpecBookHostActivity"))
    }
}
