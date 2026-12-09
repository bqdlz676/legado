package io.legado.app.ui.book.read

import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class ReadControlVisualStateTest {

    // 已退役两例（旧 ReadMenu.kt 随 08fd6668b 删除，新壳底栏 InkBottomBar 无对应物）：
    //  1. chapterNavigationKeepsDisabledTextVisibleOnTheReaderBackground
    //     → 旧菜单章前/章后禁用态 40% 透明度与可用态章节文字色；新壳无章前/章后导航项（缺口 B-章节导航控件）。
    //  2. runningReadAloudOpensControlsInsteadOfTogglingPlayback
    //     → 旧朗读钮「朗读中→开朗读面板，否则→从此处读」分支；新壳朗读钮为单一 pause/play 切换，
    //       未区分朗读中点击行为（缺口 B-朗读面板入口分支）。

    @Test
    fun httpTtsDeleteActionIsVerticallyCentered() {
        val layout = parseXml("src/main/res/layout/item_http_tts.xml")
        val delete = layout.getElementsByTagName("*").asSequence()
            .filterIsInstance<Element>()
            .first { it.androidAttribute("id") == "@+id/iv_menu_delete" }

        assertEquals("parent", delete.appAttribute("layout_constraintTop_toTopOf"))
        assertEquals("parent", delete.appAttribute("layout_constraintBottom_toBottomOf"))
        assertEquals("", delete.appAttribute("layout_constraintVertical_bias"))
    }

    private fun parseXml(pathInApp: String): Element =
        DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
        }.newDocumentBuilder().parse(projectFile(pathInApp)).documentElement

    private fun projectFile(pathInApp: String): File = sequenceOf(
        File(pathInApp),
        File("app/$pathInApp")
    ).first(File::isFile)

    private fun Element.androidAttribute(name: String): String =
        getAttributeNS(ANDROID_NAMESPACE, name)

    private fun Element.appAttribute(name: String): String =
        getAttributeNS(APP_NAMESPACE, name)

    private fun org.w3c.dom.NodeList.asSequence(): Sequence<org.w3c.dom.Node> = sequence {
        for (index in 0 until length) yield(item(index))
    }

    companion object {
        private const val ANDROID_NAMESPACE = "http://schemas.android.com/apk/res/android"
        private const val APP_NAMESPACE = "http://schemas.android.com/apk/res-auto"
    }
}
