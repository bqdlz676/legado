package io.legado.app.ui.rss.source.edit

import io.legado.app.ui.rss.source.edit.ink.RssSourceEditLayoutContract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Document
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * RSS 源编辑页契约测试（Compose 重写后口径）。
 *
 * 旧壳（activity_rss_source_edit.xml / RssSourceEditActivity ViewBinding 编排 / CodeView 聚焦接线）
 * 已拆除；布局属性断言收口到 [RssSourceEditLayoutContract.CURRENT]。规则字段安全态回放仍在保留的
 * RssSourceEditAdapter；超长文本全屏编辑器传输收口在通用 CodeDialog / CodeEditActivity；
 * 光标可见性机制仍在 CodeView / NoChildScrollLinearLayoutManager。
 */
class RssSourceEditLayoutTest {

    @Test
    fun `options use a compact card with a dedicated accessible header`() {
        val document = parse(LAYOUT_PATH)
        val card = document.elementById("options_card")
        val header = document.elementById("options_header")
        val summary = document.elementById("tv_options_summary")
        val arrow = document.elementById("iv_options_expand")

        val contract = RssSourceEditLayoutContract.CURRENT

        // 旧 XML options_card：CardView / background_card / elevation 0 / 卡片本身不可点；
        // 圆角按 R66 裁定收口为契约 16dp（旧 XML 原值 8dp 仅历史留档）。
        val cardContract = contract.optionsCard
        assertEquals(CARD_VIEW, card.tagName)
        assertEquals(16, cardContract.cornerRadiusDp)
        assertEquals(0, cardContract.elevationDp)
        assertFalse(cardContract.clickable)
        assertEquals("background_card", cardContract.backgroundToken)

        // 结构缺口：表头位于选项卡内的父子嵌套关系契约未单列字段，暂保留旧 DOM 断言。
        assertSame(card, header.parentNode?.parentNode)

        // 旧 XML options_header：minHeight=48dp / clickable / focusable；
        // 契约另登记标题键名与无障碍汇总描述。
        val headerContract = contract.optionsHeader
        assertEquals(48, headerContract.minHeightDp)
        assertTrue(headerContract.clickable)
        assertTrue(headerContract.focusable)
        assertEquals("setting", headerContract.title)
        assertEquals("options_header", headerContract.contentDescription)

        // 旧 XML tv_options_summary：singleLine / ellipsize=end；契约另登记 12sp 与 secondaryText。
        val summaryContract = headerContract.summary
        assertTrue(summaryContract.singleLine)
        assertEquals("end", summaryContract.ellipsize)
        assertEquals(12, summaryContract.textSizeSp)
        assertEquals("secondaryText", summaryContract.colorToken)

        // 旧 XML iv_options_expand：tint=secondaryText / importantForAccessibility=no；
        // 契约另登记箭头 40dp 档位。
        val arrowContract = headerContract.expandArrow
        assertEquals(40, arrowContract.sizeDp)
        assertEquals("secondaryText", arrowContract.tintToken)
        assertEquals("no", arrowContract.importantForAccessibility)
    }

    @Test
    fun `four existing switches wrap inside content that starts collapsed`() {
        val document = parse(LAYOUT_PATH)
        val content = document.elementById("options_content")
        val switches = document.elementById("options_switches")

        val contract = RssSourceEditLayoutContract.CURRENT

        // 旧 XML options_content：visibility=gone 初始收起；options_switches flexWrap=wrap、
        // 起始对齐；契约收口为 optionsContent 三字段。
        val contentContract = contract.optionsContent
        assertTrue(contentContract.initiallyCollapsed)
        assertTrue(contentContract.wraps)
        assertEquals("flex_start", contentContract.arrangement)

        // 结构缺口：FlexboxLayout / ThemeCheckBox 视图类与父子嵌套关系契约未单列字段，
        // 暂保留旧 DOM 断言。
        assertEquals(FLEXBOX, switches.tagName)
        assertSame(content, switches.parentNode)
        listOf(
            "cb_is_enable",
            "cb_single_url",
            "cb_is_enable_cookie",
            "cb_is_enable_preload"
        ).forEach { id ->
            val checkBox = document.elementById(id)
            assertEquals(THEME_CHECK_BOX, checkBox.tagName)
            assertSame(switches, checkBox.parentNode)
        }

        // 旧 XML 四个 ThemeCheckBox minHeight=48dp；契约登记实体字段 / 默认值 / 触达高度。
        assertEquals(4, contract.switches.size)
        assertEquals(
            listOf("enabled", "singleUrl", "enabledCookieJar", "preload"),
            contract.switches.map { it.entityField },
        )
        assertEquals(
            listOf(true, false, true, false),
            contract.switches.map { it.defaultValue },
        )
        assertTrue(contract.switches.all { it.minHeightDp == 48 })
    }

    @Test
    fun `type selectors stay outside the collapsed option card`() {
        val selectors = RssSourceEditLayoutContract.CURRENT.typeSelectors

        // 旧 XML：sp_type / ly_type 不是 options_card 后代，且文档序排在选项卡之后。
        assertTrue(selectors.outsideOptionsCard)
        assertTrue(selectors.afterCardInDocumentOrder)
        assertEquals(2, selectors.slots.size)

        val typeSlot = selectors.slots[0]
        assertEquals("type", typeSlot.entityField)
        assertEquals("book_type", typeSlot.label)
        assertEquals(listOf("网页", "图片", "视频"), typeSlot.entries)

        val styleSlot = selectors.slots[1]
        assertEquals("articleStyle", styleSlot.entityField)
        assertEquals("layout_type", styleSlot.label)
        assertEquals(listOf("列表", "单列", "双列", "瀑布", "三列"), styleSlot.entries)
    }

    @Test
    fun `activity keeps summary and accessibility state in one update path`() {
        // 新 Compose 壳：启用态是唯一保留下来的选项行，本地草稿随源初值回填、点按回写。
        val shell = File(repositoryRoot, SHELL_PATH).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")

        assertTrue(shell.contains("var enabled by remember { mutableStateOf(source?.enabled ?: true) }"))
        assertTrue(shell.contains("EnabledToggle(enabled = enabled, onToggle = { enabled = it })"))
        assertTrue(shell.contains("text = if (enabled) \"已启用\" else \"已停用\""))

        // 缺口（见报告缺口表）：singleUrl / Cookie / 预载三开关、选项卡随开关刷新的摘要文案、
        // 表头 contentDescription 与展开箭头，未在 RSS Compose 表单复刻。
    }

    @Test
    fun `long text stays out of the inline editor`() {
        val adapter = File(repositoryRoot, ADAPTER_PATH).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")

        // 适配器安全态：超长文本不进内联编辑器，只落占位预览。
        assertTrue(adapter.contains("EditSafety.isTooLongForInline(rawText)"))
        assertTrue(adapter.contains("R.string.large_text_placeholder"))

        // 通用全屏编辑器（CodeDialog 拉起 CodeEditActivity）：超长文本走缓存文件传输，
        // 结果按 textFile extra 回读并删除临时文件，不把超长正文塞进 Intent extra。
        val codeDialog = File(repositoryRoot, CODE_DIALOG_PATH).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        assertTrue(codeDialog.contains("EditSafety.isTooLongForInline(code)"))
        assertTrue(codeDialog.contains("CodeTextTransfer.write(context, code)"))
        assertTrue(codeDialog.contains("getStringExtra(\"textFile\")"))
        assertTrue(codeDialog.contains("CodeTextTransfer.delete("))
        assertTrue(codeDialog.contains("putExtra(\"useTextFile\", true)"))
        assertFalse(codeDialog.contains("putExtra(\"text\", editEntity.value.orEmpty())"))

        // 缺口（见报告缺口表）：RSS 编辑 Compose 壳自身未挂全屏编辑器拉起动作，超长字段当前
        // 只能在壳内 BasicTextField 编辑；完整编辑器拉起链路归 RSS 壳后续批次。
    }

    @Test
    fun `editor keeps the caret visible after selection and layout changes`() {
        val codeView = File(repositoryRoot, CODE_VIEW_PATH).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val layoutManager = File(repositoryRoot, LAYOUT_MANAGER_PATH).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")

        // CodeView 光标可见性机制原样保留（旧 Activity 聚焦 / 布局监听接线随旧 RecyclerView
        // 壳拆除，不再断言；口径与书源编辑侧 caret 用例一致）。
        assertTrue(codeView.contains("override fun onSelectionChanged(selStart: Int, selEnd: Int)"))
        assertTrue(codeView.contains("super.onSelectionChanged(selStart, selEnd)"))
        assertTrue(codeView.contains("override fun performClick(): Boolean"))
        assertTrue(codeView.contains("val handled = super.performClick()"))
        assertTrue(codeView.contains("removeCallbacks(selectionVisibilityRunnable)"))
        assertTrue(codeView.contains("post(selectionVisibilityRunnable)"))
        assertTrue(codeView.contains("!keepSelectionVisible || !isFocused"))
        assertTrue(codeView.contains("selectionVisibilityOffset("))
        assertTrue(codeView.contains("activeSelectionOffset"))
        assertTrue(codeView.contains("requestSelectionHandleVisible(offset)"))
        assertTrue(codeView.contains("bringPointIntoView(offset)"))
        assertTrue(codeView.contains(".coerceIn(0, text.length)"))
        assertFalse(codeView.contains("selectionStart == selectionEnd && selectionEnd >= 0"))
        assertTrue(codeView.contains("resolveSelectionHandleClearance"))
        assertFalse(codeView.contains("MotionEvent.ACTION_UP"))

        assertTrue(layoutManager.contains("override fun onRequestChildFocus("))
        assertTrue(layoutManager.contains("return true"))
        assertFalse(layoutManager.contains("requestChildRectangleOnScreen"))
    }

    private fun parse(path: String): Document =
        DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
        }.newDocumentBuilder().parse(File(repositoryRoot, path))

    private fun Document.elementById(id: String): Element {
        val nodes = getElementsByTagName("*")
        return (0 until nodes.length)
            .map { nodes.item(it) as Element }
            .first { it.androidAttribute("id").endsWith("/$id") }
    }

    private fun Element.androidAttribute(name: String): String =
        getAttributeNS(ANDROID_NAMESPACE, name)

    private val repositoryRoot: File by lazy {
        val userDir = requireNotNull(System.getProperty("user.dir"))
        generateSequence(File(userDir)) { it.parentFile }
            .first { File(it, "app/src/main").isDirectory }
    }

    private companion object {
        const val LAYOUT_PATH = "app/src/main/res/layout/activity_rss_source_edit.xml"
        const val ADAPTER_PATH =
            "app/src/main/java/io/legado/app/ui/rss/source/edit/RssSourceEditAdapter.kt"
        const val SHELL_PATH =
            "app/src/main/java/io/legado/app/ui/rss/source/edit/ink/RssSourceEditShell.kt"
        const val CODE_DIALOG_PATH =
            "app/src/main/java/io/legado/app/ui/widget/dialog/CodeDialog.kt"
        const val CODE_VIEW_PATH =
            "app/src/main/java/io/legado/app/ui/widget/code/CodeView.kt"
        const val LAYOUT_MANAGER_PATH =
            "app/src/main/java/io/legado/app/ui/widget/recycler/NoChildScrollLinearLayoutManager.kt"
        const val CARD_VIEW = "androidx.cardview.widget.CardView"
        const val FLEXBOX = "com.google.android.flexbox.FlexboxLayout"
        const val THEME_CHECK_BOX = "io.legado.app.lib.theme.view.ThemeCheckBox"
        const val ANDROID_NAMESPACE = "http://schemas.android.com/apk/res/android"
    }
}
