package io.legado.app.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

/**
 * Manifest 导出契约（Q-241 / 总规格 §6.6）：
 * - 冻结清单内的外部入口（启动器、分享、深链、文件打开、系统绑定、媒体按键、桌面小组件）必须 exported=true；
 * - 清单外的任何 activity/service/receiver/provider 不得 exported=true（反向断言）；
 * - 带 intent-filter 的组件必须显式声明 exported，不允许靠系统默认值；
 * - ReaderProvider 已整体清除（Q-282）：manifest 不得再声明该 provider；
 * - 备份收口：allowBackup=false；不再声明 requestLegacyExternalStorage（旧外部存储口径作废）。
 *
 * 新增外部入口前，必须先把组件名补进 [FROZEN_EXPORTED]，否则反向断言直接红。
 */
class ManifestExportedContractTest {

    private val manifest = File("src/main/AndroidManifest.xml")

    /** 冻结的外部导出清单；新增导出组件必须先登记到此表。 */
    private val FROZEN_EXPORTED: List<String> = listOf(
        // 启动器单入口
        ".ui.welcome.WelcomeActivity",
        // 分享 / 深链 / 文件打开
        ".receiver.SharedReceiverActivity",
        ".ui.association.OnLineImportActivity",
        ".ui.association.FileAssociationActivity",
        // 系统绑定：网页瓦片、定时任务、媒体按键
        ".service.WebTileService",
        ".service.AutoTaskJobService",
        ".receiver.MediaButtonReceiver",
        // 桌面小组件（AppWidget 系统绑定）
        ".help.widget.WidgetPoem2x1Provider",
        ".help.widget.WidgetProgress4x1Provider",
        ".help.widget.WidgetProgress4x3Provider",
    )

    private fun parse(): org.w3c.dom.Document {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = false
        return factory.newDocumentBuilder().parse(manifest)
    }

    private fun exportedByComponent(): Map<String, String> {
        val doc = parse()
        val map = HashMap<String, String>()
        listOf("activity", "service", "receiver", "provider").forEach { tag ->
            val nodes = doc.getElementsByTagName(tag)
            for (i in 0 until nodes.length) {
                val el = nodes.item(i) as Element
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
    fun `frozen external entry points stay exported`() {
        val map = exportedByComponent()
        FROZEN_EXPORTED.forEach { component ->
            assertEquals("外部入口 $component 必须保持 exported=true", "true", map[component])
        }
    }

    @Test
    fun `reverse assertion no component outside frozen list is exported`() {
        // 红点：清单外组件被人改成 exported=true（含新增 alias / 组件漏登记到冻结表）。
        val map = exportedByComponent()
        val leaked = map.filter { (name, exported) ->
            exported == "true" && name !in FROZEN_EXPORTED
        }
        assertTrue("清单外导出组件必须先登记冻结表：$leaked", leaked.isEmpty())
    }

    @Test
    fun `components with intent-filter declare exported explicitly`() {
        // 红点：带 intent-filter 的组件漏写 exported，依赖 targetSdk 默认值，行为随系统版本漂移。
        val doc = parse()
        val missing = ArrayList<String>()
        listOf("activity", "service", "receiver", "provider").forEach { tag ->
            val nodes = doc.getElementsByTagName(tag)
            for (i in 0 until nodes.length) {
                val el = nodes.item(i) as Element
                val hasFilter = (0 until el.childNodes.length).any {
                    el.childNodes.item(it).nodeName == "intent-filter"
                }
                if (hasFilter && !el.hasAttribute("android:exported")) {
                    missing.add(el.getAttribute("android:name"))
                }
            }
        }
        assertTrue("带 intent-filter 的组件必须显式 exported：$missing", missing.isEmpty())
    }

    @Test
    fun `backup disabled and legacy external storage removed`() {
        val doc = parse()
        val app = doc.getElementsByTagName("application").item(0) as Element
        assertEquals("allowBackup 必须收紧为 false（总规格 §6.6）", "false", app.getAttribute("android:allowBackup"))
        assertFalse(
            "不得再声明 requestLegacyExternalStorage（旧外部存储口径作废，scoped storage）",
            app.hasAttribute("android:requestLegacyExternalStorage"),
        )
    }

    @Test
    fun `reader provider removed and must not be re-declared`() {
        // 正向安全断言：Q-282 裁决不做跨 App 互通，ReaderProvider 整体清除；
        // manifest 中不得再出现该 provider（无论 exported 取何值）。
        val doc = parse()
        val providerNames = doc.getElementsByTagName("provider")
            .let { nodes -> List(nodes.length) { (nodes.item(it) as Element).getAttribute("android:name") } }
        assertNull(
            "ReaderProvider 已封死清除，manifest 不得再声明 .api.ReaderProvider",
            providerNames.firstOrNull { it == ".api.ReaderProvider" },
        )
    }
}
