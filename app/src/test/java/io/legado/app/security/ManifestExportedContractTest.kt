package io.legado.app.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Manifest 导出契约（Q-241）：
 * - 仅内部拉起的 MainActivity / ReadBookActivity 必须 exported=false；
 * - 桌面启动器、分享、深链、文件打开、系统绑定、媒体按键等外部入口必须保持 exported=true；
 * - ReaderProvider 已整体清除（Q-282）：manifest 不得再声明该 provider，
 *   防止后续重构把跨 App 互通的 ContentProvider 重新注册回来。
 * 防止后续重构把两处内部组件重新导出。
 */
class ManifestExportedContractTest {

    private val manifest = File("src/main/AndroidManifest.xml")

    private fun exportedByComponent(): Map<String, String> {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = false
        val doc = factory.newDocumentBuilder().parse(manifest)
        val map = HashMap<String, String>()
        listOf("activity", "service", "receiver", "provider").forEach { tag ->
            val nodes = doc.getElementsByTagName(tag)
            for (i in 0 until nodes.length) {
                val el = nodes.item(i) as org.w3c.dom.Element
                val name = el.getAttribute("android:name")
                val exported = el.getAttribute("android:exported")
                if (name.isNotEmpty() && exported.isNotEmpty()) {
                    map[name] = exported
                }
            }
        }
        return map
    }

    @Test
    fun `internal-only activities are not exported`() {
        val map = exportedByComponent()
        assertEquals("MainActivity 仅内部显式 Intent 拉起，必须 exported=false", "false", map[".ui.main.MainActivity"])
        // 旧 ReadBookActivity 已随旧壳拆除；阅读宿主迁到 Compose 新壳 InkReadActivity，
        // 内部阅读通道仍无外部拉起，契约不变量（内部组件不得导出）锁到新宿主。
        assertEquals("InkReadActivity 阅读宿主仅内部显式 Intent 拉起，必须 exported=false", "false", map[".ui.book.read.ink.InkReadActivity"])
    }

    @Test
    fun `external entry points stay exported`() {
        val map = exportedByComponent()
        val stillExported = listOf(
            ".ui.welcome.WelcomeActivity",
            ".ui.welcome.Launcher1",
            ".ui.welcome.Launcher2",
            ".ui.welcome.Launcher3",
            ".ui.welcome.Launcher4",
            ".ui.welcome.Launcher5",
            ".ui.welcome.Launcher6",
            ".receiver.SharedReceiverActivity",
            ".ui.association.OnLineImportActivity",
            ".ui.association.FileAssociationActivity",
            ".service.WebTileService",
            ".service.AutoTaskJobService",
            ".receiver.MediaButtonReceiver"
        )
        stillExported.forEach { component ->
            assertEquals("外部入口 $component 必须保持 exported=true", "true", map[component])
        }
    }

    @Test
    fun `reader provider removed and must not be re-declared`() {
        // 正向安全断言：Q-282 裁决不做跨 App 互通，ReaderProvider 整体清除；
        // manifest 中不得再出现该 provider（无论 exported 取何值）。
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = false
        val doc = factory.newDocumentBuilder().parse(manifest)
        val providerNames = doc.getElementsByTagName("provider")
            .let { nodes -> List(nodes.length) { (nodes.item(it) as org.w3c.dom.Element).getAttribute("android:name") } }
        assertNull(
            "ReaderProvider 已封死清除，manifest 不得再声明 .api.ReaderProvider",
            providerNames.firstOrNull { it == ".api.ReaderProvider" }
        )
    }
}
