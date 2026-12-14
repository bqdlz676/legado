package io.legado.app.ui.book.source.edit

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 书源编辑页契约测试（Compose 重写后口径）。
 *
 * 旧壳（activity_book_source_edit.xml / BookSourceEditAdapter / Binding / TabLayout 编排）已拆除，
 * 本类静态断言指向新实现：SourceEditScreen（选项面板 / 标签页）、SourceEditViewModel（类型与选项装配）、
 * RssSourceEditAdapter（残留安全态回放）、CodeView（光标可见性机制）、FieldNavigationExtensions（RSS 字段导航）。
 * 断言强度对齐旧测试：类型双向映射、六个选项回填、安全态回放、光标可见性机制、主题栈隔离均保留为硬断言。
 */
class BookSourceEditLayoutTest {

    @Test
    fun `options use a compact card with one accessible header`() {
        val screen = File(repositoryRoot, SCREEN_PATH).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")

        // 选项面板仍是单张圆角卡片，不引第三方 Material 卡片壳。
        // 颜色 / 圆角随皮肤板（commit 2e2947db7 迁色板后）：卡片圆角 16.dp、浮起面取 palette.paperRaised。
        assertTrue(screen.contains("clip(RoundedCornerShape(16.dp))"))
        assertTrue(screen.contains(".background(Color(palette.paperRaised))"))
        // 整行表头可点（展开 / 收起），摘要列占满剩余宽度，箭头随展开态切换。
        assertTrue(screen.contains("clickable(onClick = onToggleExpand)"))
        assertTrue(screen.contains("Column(Modifier.weight(1f))"))
        assertTrue(screen.contains("if (expanded) \"−\" else \"+\""))
        // 摘要汇总六个选项开关的文案。
        listOf(
            "R.string.is_enable",
            "R.string.discovery",
            "R.string.auto_save_cookie",
            "R.string.review",
            "R.string.is_event_listener",
            "R.string.custom_button"
        ).forEach { label -> assertTrue("summary must include $label", screen.contains(label)) }
    }

    @Test
    fun `type and six existing switches start inside collapsed content`() {
        val screen = File(repositoryRoot, SCREEN_PATH).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")

        // 面板初始收起（旧 XML options_content visibility=gone 的 Compose 对应物）。
        assertTrue(screen.contains("var optionsExpanded by remember { mutableStateOf(false) }"))
        // 类型 Chips 由 book_type 标签数组驱动，与旧 Spinner entries=@array/book_type 同源。
        assertTrue(screen.contains("typeLabels.forEachIndexed"))
        // 六个开关按旧顺序固化：启用 / 发现 / Cookie / 段评 / 事件监听 / 自定义按钮。
        val toggles = listOf(
            "copy(enabled = it)",
            "copy(enabledExplore = it)",
            "copy(enabledCookieJar = it)",
            "copy(enabledReview = it)",
            "copy(eventListener = it)",
            "copy(customButton = it)"
        )
        var previous = -1
        toggles.forEach { snippet ->
            val current = screen.indexOf(snippet, previous + 1)
            assertTrue("option toggle missing or out of order: $snippet", current > previous)
            previous = current
        }
    }

    @Test
    fun `activity refreshes summary and keeps every source option mapping`() {
        val viewModel = File(repositoryRoot, VIEW_MODEL_PATH).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val screen = File(repositoryRoot, SCREEN_PATH).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")

        // 装配方向：类型下标 → BookSourceType（旧 getSource 映射的新落点）。
        listOf(
            "4 -> BookSourceType.video",
            "3 -> BookSourceType.file",
            "2 -> BookSourceType.image",
            "1 -> BookSourceType.audio",
            "else -> BookSourceType.default"
        ).forEach { mapping ->
            assertTrue("missing type mapping: $mapping", viewModel.contains(mapping))
        }
        // 回读方向：BookSourceType → 类型下标（旧 upSource 映射的新落点）。
        listOf(
            "BookSourceType.video -> 4",
            "BookSourceType.file -> 3",
            "BookSourceType.image -> 2",
            "BookSourceType.audio -> 1",
            "else -> 0"
        ).forEach { mapping ->
            assertTrue("missing type restore mapping: $mapping", viewModel.contains(mapping))
        }
        // 六个选项逐项回填到 BookSource / ReviewRule（旧 CHECK_BOX_BINDINGS + SAVE_MAPPINGS 对应物）。
        listOf(
            "source.enabled = options.enabled",
            "source.enabledExplore = options.enabledExplore",
            "source.enabledCookieJar = options.enabledCookieJar",
            "reviewRule.enabled = options.enabledReview",
            "source.eventListener = options.eventListener",
            "source.customButton = options.customButton"
        ).forEach { binding ->
            assertTrue("$binding must be restored on assemble", viewModel.contains(binding))
        }
        // 摘要随选项刷新（旧 updateOptionPanel 摘要口径保留在 Compose 摘要构建处）。
        listOf(
            "options.enabled",
            "options.enabledExplore",
            "options.enabledCookieJar",
            "options.enabledReview",
            "options.eventListener",
            "options.customButton"
        ).forEach { option -> assertTrue("summary must observe $option", screen.contains(option)) }
    }

    @Test
    fun `edit adapters replay current safety state after holder reuse`() {
        // RSS 编辑适配器仍是 RecyclerView 壳，安全态回放机制原样保留（断言强度同旧测试）。
        val rssAdapter = File(repositoryRoot, RSS_ADAPTER_PATH).readText()
        val stateUpdate = Regex(
            "(?m)^\\s*isUnsafeText\\s*=\\s*!presentation\\.isInlineEditable\\s*$"
        ).find(rssAdapter)?.range?.first ?: -1
        // 回放点取绑定方法内、状态更新之后的那次 applyInteractionState()；
        // 附加到窗口监听里的同名调用在文件中出现更早，不参与“更新后回放”的先后判定。
        val replayRegex = Regex("(?m)^\\s*applyInteractionState\\(\\)\\s*$")
        val stateReplay = if (stateUpdate >= 0) {
            replayRegex.find(rssAdapter, stateUpdate)?.range?.first ?: -1
        } else -1

        assertTrue(
            "RSS adapter must keep safety state on the holder",
            Regex("private\\s+var\\s+isUnsafeText\\s*=\\s*false").containsMatchIn(rssAdapter)
        )
        assertTrue(
            "RSS adapter must replay safety state when attached",
            Regex(
                "onViewAttachedToWindow\\([^)]*\\)\\s*\\{\\s*" +
                    "applyInteractionState\\(\\)"
            ).containsMatchIn(rssAdapter)
        )
        assertTrue("RSS adapter must update holder safety state while binding", stateUpdate >= 0)
        assertTrue("RSS adapter must replay safety state after updating it", stateReplay > stateUpdate)
        assertTrue(Regex("isFocusable\\s*=\\s*!isUnsafeText").containsMatchIn(rssAdapter))
        assertTrue(Regex("isFocusableInTouchMode\\s*=\\s*!isUnsafeText")
            .containsMatchIn(rssAdapter))

        // 书源侧已改为 Compose 列表，无 ViewHolder 复用；超长文本内联不可编辑的兜底收口到
        // EditSafety 阈值，超过阈值才走全屏编辑器文件传输（旧适配器安全态关注点的新落点）。
        val activity = File(repositoryRoot, ACTIVITY_PATH).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        assertTrue(activity.contains("EditSafety.MAX_INLINE_TEXT_LENGTH"))
        assertTrue(activity.contains("CodeTextTransfer.write(this, it)"))
        assertTrue(activity.contains("CodeTextTransfer.delete(this, textPath)"))
    }

    @Test
    fun `large source fields use file transport for full editor`() {
        // 书源编辑 Activity：超长字段走缓存文件传输契约（旧口径原样保留）。
        val activity = File(repositoryRoot, ACTIVITY_PATH).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        assertTrue(activity.contains("putExtra(\"useTextFile\", true)"))
        assertTrue(activity.contains("CodeTextTransfer.write(this, it)"))
        assertTrue(activity.contains("getStringExtra(\"textFile\")"))
        assertTrue(activity.contains("CodeTextTransfer.delete(this, path)"))
        assertFalse(activity.contains("putExtra(\"text\", editEntity.value.orEmpty())"))

        // RSS 编辑宿主已 Compose 化（旧 ViewBinding 拆除）；文件传输契约由通用 CodeDialog → CodeEditActivity
        // 承接：超长文本写缓存文件、按 textFile 回读、结束删除临时文件，不内联正文。
        val codeDialog = File(repositoryRoot, CODE_DIALOG_PATH).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        assertTrue(codeDialog.contains("putExtra(\"useTextFile\", true)"))
        assertTrue(codeDialog.contains("CodeTextTransfer.write(context, code)"))
        assertTrue(codeDialog.contains("getStringExtra(\"textFile\")"))
        assertTrue(codeDialog.contains("CodeTextTransfer.delete("))
        assertFalse(codeDialog.contains("putExtra(\"text\", editEntity.value.orEmpty())"))
    }

    @Test
    fun `source editor keeps the caret visible after selection and layout changes`() {
        val codeView = File(repositoryRoot, CODE_VIEW_PATH).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val layoutManager = File(repositoryRoot, LAYOUT_MANAGER_PATH).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")

        // CodeView 光标可见性机制原样保留（旧 initView 聚焦接线随旧 RecyclerView 壳拆除，不再断言）。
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

    @Test
    fun `ported panel stays independent from legadoT theme stack`() {
        val source = listOf(SCREEN_PATH, VIEW_MODEL_PATH, ACTIVITY_PATH)
            .joinToString("\n") {
                File(repositoryRoot, it).readText().lines()
                    .filterNot { line -> line.trimStart().startsWith("*") || line.trimStart().startsWith("//") }
                    .joinToString("\n")
            }

        listOf(
            "Widget.Material3",
            "M3ColorScheme",
            "AppColorScheme",
            "FieldNavBar",
            "skin_"
        ).forEach { dependency ->
            assertFalse("unexpected dependency: $dependency", source.contains(dependency))
        }
    }

    @Test
    fun `source and auto task editors share main field tab navigation`() {
        // 书源编辑：Compose 标签页由 EditTab 枚举驱动。
        val screen = File(repositoryRoot, SCREEN_PATH).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        assertTrue(screen.contains("TabRow(activeTab = activeTab"))
        assertTrue(screen.contains("EditTab.entries.forEach"))

        // RSS 编辑已 Compose 化（旧 ViewBinding 字段导航条拆除）：宿主不再持有 fieldNav 绑定；
        // 字段导航辅助函数（RecyclerView 与 NestedScrollView 两条同步路径）保留。
        val helper = File(repositoryRoot, FIELD_NAVIGATION_PATH).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        assertTrue(helper.contains("recyclerView.scrollState == RecyclerView.SCROLL_STATE_IDLE"))
        assertTrue(helper.contains("spanSizeLookup.getSpanIndex"))
        assertTrue(helper.contains("scrollView.scrollTo(0, field.top)"))
        assertTrue(helper.contains("fields.indexOfLast { it.top <= scrollY }"))
        assertTrue(helper.contains("!scrollView.canScrollVertically(1)"))
        assertFalse(helper.contains("AppColorScheme"))
    }

    @Test
    fun `save shows in-progress state and a retryable failure toast`() {
        val state = File(repositoryRoot, STATE_PATH).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val viewModel = File(repositoryRoot, VIEW_MODEL_PATH).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val screen = File(repositoryRoot, SCREEN_PATH).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")

        // 保存进行中标志留在纯状态模型；起存置真、成功 / 失败回落置假。
        assertTrue(state.contains("val saving: Boolean = false"))
        assertTrue(viewModel.contains("_uiState.update { it.copy(saving = true) }"))
        assertTrue(viewModel.contains("state.copy(saving = false)"))
        // 失败不静默：屏内失败 toast 带「重试」动作，动作回调回到保存入口。
        assertTrue(viewModel.contains("actionLabel = context.getString(R.string.retry)"))
        assertTrue(screen.contains("onAction = { actions.onSave() }"))
        // 顶栏保存按钮随保存态转加载并禁用重复提交。
        assertTrue(screen.contains("saving = state.saving"))
        assertTrue(screen.contains("loading = saving"))
        assertTrue(screen.contains("enabled = !saving"))
    }

    @Test
    fun `bottom action bar exposes debug paste and qr import with touch targets`() {
        val screen = File(repositoryRoot, SCREEN_PATH).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")

        // 底部常驻动作区三条主路径：调试 / 粘贴导入 / 扫码导入（旧 menu_debug_source、
        // menu_paste_source、menu_qr_code_camera 的新落点）。
        assertTrue(screen.contains("BottomActionBar("))
        assertTrue(screen.contains("stringResource(R.string.debug_source)"))
        assertTrue(screen.contains("stringResource(R.string.paste_source)"))
        assertTrue(screen.contains("stringResource(R.string.import_by_qr_code)"))
        // 可点目标统一走触控下限常量，不写死 48dp。
        assertTrue(screen.contains("ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp"))
        assertFalse(screen.contains("Modifier.size(48.dp)"))
    }

    private val repositoryRoot: File by lazy {
        val userDir = requireNotNull(System.getProperty("user.dir"))
        generateSequence(File(userDir)) { it.parentFile }
            .first { File(it, "app/src/main").isDirectory }
    }

    private companion object {
        const val SCREEN_PATH =
            "app/src/main/java/io/legado/app/ui/book/source/edit/SourceEditScreen.kt"
        const val VIEW_MODEL_PATH =
            "app/src/main/java/io/legado/app/ui/book/source/edit/SourceEditViewModel.kt"
        const val STATE_PATH =
            "app/src/main/java/io/legado/app/ui/book/source/edit/SourceEditState.kt"
        const val ACTIVITY_PATH =
            "app/src/main/java/io/legado/app/ui/book/source/edit/BookSourceEditActivity.kt"
        const val RSS_ADAPTER_PATH =
            "app/src/main/java/io/legado/app/ui/rss/source/edit/RssSourceEditAdapter.kt"
        const val CODE_DIALOG_PATH =
            "app/src/main/java/io/legado/app/ui/widget/dialog/CodeDialog.kt"
        const val CODE_VIEW_PATH =
            "app/src/main/java/io/legado/app/ui/widget/code/CodeView.kt"
        const val LAYOUT_MANAGER_PATH =
            "app/src/main/java/io/legado/app/ui/widget/recycler/NoChildScrollLinearLayoutManager.kt"
        const val FIELD_NAVIGATION_PATH =
            "app/src/main/java/io/legado/app/ui/widget/FieldNavigationExtensions.kt"
    }
}
