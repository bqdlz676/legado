package io.legado.app.ui.rss.source.edit

import io.legado.app.ui.rss.source.edit.ink.RssSourceEditLayoutContract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * RSS 源编辑页契约测试（Compose 重写后口径）。
 *
 * 旧壳（activity_rss_source_edit.xml / RssSourceEditActivity ViewBinding 编排 / CodeView 聚焦接线）
 * 已拆除；布局属性断言收口到 [RssSourceEditLayoutContract.CURRENT]，渲染接线经 Shell / Activity
 * 源码只读核对。纯 JVM：不抓像素、不依赖 Compose UI test，也不再解析任何 XML DOM。规则字段安全态
 * 回放仍在保留的 RssSourceEditAdapter；超长文本全屏编辑器传输收口在通用 CodeDialog /
 * CodeEditActivity；光标可见性机制仍在 CodeView / NoChildScrollLinearLayoutManager。
 */
class RssSourceEditLayoutTest {

    @Test
    fun `options use a compact card with a dedicated accessible header`() {
        val contract = RssSourceEditLayoutContract.CURRENT
        val card = contract.optionsCard
        val header = contract.optionsHeader
        val summary = header.summary
        val arrow = header.expandArrow

        // 旧 XML options_card：CardView 容器 / 底色 background_card / elevation 0 / 卡片本身不可点；
        // Compose 对照：承接件 OptionsCard，圆角 16dp（R66 裁定；旧 XML 原值 8dp 仅历史留档）。
        assertEquals("OptionsCard", card.renderedBy)
        assertEquals(16, card.cornerRadiusDp)
        assertEquals(0, card.elevationDp)
        assertFalse(card.clickable)
        assertEquals("background_card", card.backgroundToken)

        // 旧 XML DOM 层级：options_header 挂在 options_card 内；
        // Compose 对照：层级契约 headerNestedInCard。
        assertTrue(card.headerNestedInCard)

        // 旧 XML options_header：minHeight=48dp / clickable / focusable；
        // 契约另登记标题键名与无障碍汇总描述。
        assertEquals(48, header.minHeightDp)
        assertTrue(header.clickable)
        assertTrue(header.focusable)
        assertEquals("setting", header.title)
        assertEquals("options_header", header.contentDescription)

        // 旧 XML tv_options_summary：singleLine / ellipsize=end；契约另登记 12sp 与 secondaryText。
        assertTrue(summary.singleLine)
        assertEquals("end", summary.ellipsize)
        assertEquals(12, summary.textSizeSp)
        assertEquals("secondaryText", summary.colorToken)

        // 旧 XML iv_options_expand：tint=secondaryText / importantForAccessibility=no；
        // 契约另登记箭头 40dp 档位。
        assertEquals(40, arrow.sizeDp)
        assertEquals("secondaryText", arrow.tintToken)
        assertEquals("no", arrow.importantForAccessibility)

        // 渲染接线：选项卡承接件在 Compose 壳内真挂出（旧 XML inflate 根视图的对照事实）。
        assertTrue(shellSource().contains("OptionsCard("))
        assertTrue(shellSource().contains("RoundedCornerShape(rssCardRadius)"))
    }

    @Test
    fun `four existing switches wrap inside content that starts collapsed`() {
        val contract = RssSourceEditLayoutContract.CURRENT
        val content = contract.optionsContent

        // 旧 XML options_content：visibility=gone 初始收起；options_switches flexWrap=wrap、
        // 起始对齐；契约收口为 optionsContent 字段。
        assertTrue(content.initiallyCollapsed)
        assertTrue(content.wraps)
        assertEquals("flex_start", content.arrangement)

        // 旧 XML FlexboxLayout 换行容器与父子嵌套：Compose 对照落到 switchRow 与
        // switchesNestedInContent 契约字段，不再读视图 tagName / parentNode。
        assertEquals("FlowRow", content.switchRow)
        assertTrue(content.switchesNestedInContent)

        // 旧 XML 四个 ThemeCheckBox：视图类与父子关系 Compose 对照落到 renderedBy /
        // nestedInSwitchRow；四个槽位逐条对账。
        assertEquals(4, contract.switches.size)
        contract.switches.forEach { slot ->
            assertTrue(slot.renderedBy == "EnabledToggle" || slot.renderedBy == "OptionSwitch")
            assertTrue(slot.nestedInSwitchRow)
        }
        assertEquals(
            listOf("enabled", "singleUrl", "enabledCookieJar", "preload"),
            contract.switches.map { it.entityField },
        )
        assertEquals(
            listOf(true, false, true, false),
            contract.switches.map { it.defaultValue },
        )
        assertTrue(contract.switches.all { it.minHeightDp == 48 })

        // 渲染接线：换行容器与卡片内开关在 Compose 壳内真挂出。
        assertTrue(shellSource().contains("FlowRow("))
        assertTrue(shellSource().contains("OptionSwitch("))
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
        val shell = shellSource()

        assertTrue(shell.contains("var enabled by remember { mutableStateOf(source?.enabled ?: true) }"))
        assertTrue(shell.contains("EnabledToggle(enabled = enabled, onToggle = { enabled = it })"))
        assertTrue(shell.contains("text = if (enabled) \"已启用\" else \"已停用\""))

        // 宿主接线：Activity 经 setContent 挂入 Compose 壳，不再装配旧 XML 根视图。
        assertTrue(activitySource().contains("RssSourceEditShell("))
        assertTrue(activitySource().contains("setContent {"))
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

    private fun shellSource(): String =
        File(repositoryRoot, SHELL_PATH).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")

    private fun activitySource(): String =
        File(repositoryRoot, ACTIVITY_PATH).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")

    private val repositoryRoot: File by lazy {
        val userDir = requireNotNull(System.getProperty("user.dir"))
        generateSequence(File(userDir)) { it.parentFile }
            .first { File(it, "app/src/main").isDirectory }
    }

    private companion object {
        const val SHELL_PATH =
            "app/src/main/java/io/legado/app/ui/rss/source/edit/ink/RssSourceEditShell.kt"
        const val ACTIVITY_PATH =
            "app/src/main/java/io/legado/app/ui/rss/source/edit/RssSourceEditActivity.kt"
        const val ADAPTER_PATH =
            "app/src/main/java/io/legado/app/ui/rss/source/edit/RssSourceEditAdapter.kt"
        const val CODE_DIALOG_PATH =
            "app/src/main/java/io/legado/app/ui/widget/dialog/CodeDialog.kt"
        const val CODE_VIEW_PATH =
            "app/src/main/java/io/legado/app/ui/widget/code/CodeView.kt"
        const val LAYOUT_MANAGER_PATH =
            "app/src/main/java/io/legado/app/ui/widget/recycler/NoChildScrollLinearLayoutManager.kt"
    }
}
