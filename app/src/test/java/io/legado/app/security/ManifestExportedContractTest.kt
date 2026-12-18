package io.legado.app.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Manifest 导出契约（Q-241 / SEC-EXPORTED-01）：
 * - 仅内部拉起的 MainActivity / ReadBookActivity 必须 exported=false；
 * - 桌面启动器、分享、深链、文件打开、系统绑定、媒体按键等外部入口冻结清单保持 exported=true；
 * - 冻结清单之外任何组件不得 exported=true；带 intent-filter 的组件必须显式声明 exported；
 * - ReaderProvider 已整体清除（Q-282）：manifest 不得再声明该 provider，
 *   防止后续重构把跨 App 互通的 ContentProvider 重新注册回来。
 */
class ManifestExportedContractTest {

    private val manifest = File("src/main/AndroidManifest.xml")

    /**
     * SEC-EXPORTED-01 冻结外部入口清单（以 main Manifest 真实声明为准）。
     * 规格口径记为 13 处；基线 origin/main 实测为 7 处，差异已在派单回报中说明，不得硬造补齐。
     */
    private val frozenExported = listOf(
        // 改判据（2026-12-10）：旧 6 个 Launcher1..6 activity-alias 已随旧壳整体删除，
        // 「落文」单入口走 WelcomeActivity；本列表只保留真实存在的外部入口，新增 alias 须与 manifest 同步，否则等于自造不存在的组件。
        ".ui.welcome.WelcomeActivity",
        ".receiver.SharedReceiverActivity",
        ".ui.association.OnLineImportActivity",
        ".ui.association.FileAssociationActivity",
        ".service.WebTileService",
        ".service.AutoTaskJobService",
        ".receiver.MediaButtonReceiver"
    )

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
        assertEquals("ReadBookActivity legacy 通道无外部拉起，必须 exported=false", "false", map[".ui.book.read.ReadBookActivity"])
    }

    @Test
    fun `external entry points stay exported`() {
        val map = exportedByComponent()
        frozenExported.forEach { component ->
            assertEquals("外部入口 $component 必须保持 exported=true", "true", map[component])
        }
    }

    @Test
    fun `exported true set equals frozen external entry list`() {
        val map = exportedByComponent()
        val actualTrue = map.filterValues { it == "true" }.keys
        assertEquals(
            "清单外组件不得 exported=true；冻结清单须与 Manifest 逐一对齐",
            frozenExported.toSet(),
            actualTrue.toSet()
        )
    }

    @Test
    fun `components with intent-filter declare exported explicitly`() {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = false
        val doc = factory.newDocumentBuilder().parse(manifest)
        val offenders = mutableListOf<String>()
        listOf("activity", "service", "receiver", "provider").forEach { tag ->
            val nodes = doc.getElementsByTagName(tag)
            for (i in 0 until nodes.length) {
                val el = nodes.item(i) as org.w3c.dom.Element
                if (el.getElementsByTagName("intent-filter").length > 0) {
                    val name = el.getAttribute("android:name")
                    if (el.getAttribute("android:exported").isEmpty()) {
                        offenders.add(name)
                    }
                }
            }
        }
        assertTrue("带 intent-filter 的组件必须显式 android:exported：$offenders", offenders.isEmpty())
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
