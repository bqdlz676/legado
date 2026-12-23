package io.legado.app.ci.screenshot

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.ui.components.dialog.ActionCellUi
import io.legado.app.ui.components.dialog.AudioSkipCreditsDialog
import io.legado.app.ui.components.dialog.AudioSkipCreditsState
import io.legado.app.ui.components.dialog.AutoReadDialog
import io.legado.app.ui.components.dialog.AutoReadState
import io.legado.app.ui.components.dialog.BookMemoDialog
import io.legado.app.ui.components.dialog.BookMemoState
import io.legado.app.ui.components.dialog.BookSourceState
import io.legado.app.ui.components.dialog.BookmarkDialog
import io.legado.app.ui.components.dialog.BookmarkState
import io.legado.app.ui.components.dialog.ChapterSourceRowUi
import io.legado.app.ui.components.dialog.ChapterSourceState
import io.legado.app.ui.components.dialog.ChangeBookSourceDialog
import io.legado.app.ui.components.dialog.ChangeCoverDialog
import io.legado.app.ui.components.dialog.ChangeCoverState
import io.legado.app.ui.components.dialog.ChangeThemeState
import io.legado.app.ui.components.dialog.ChangeChapterSourceDialog
import io.legado.app.ui.components.dialog.ClickActionConfigDialog
import io.legado.app.ui.components.dialog.ClickActionState
import io.legado.app.ui.components.dialog.CodeMenuActionUi
import io.legado.app.ui.components.dialog.CodeViewDialog
import io.legado.app.ui.components.dialog.CodeViewState
import io.legado.app.ui.components.dialog.ContentEditDialog
import io.legado.app.ui.components.dialog.ContentEditMenuActionUi
import io.legado.app.ui.components.dialog.ContentEditState
import io.legado.app.ui.components.dialog.CoverRowUi
import io.legado.app.ui.components.dialog.CurlAnalyzeUrlDialog
import io.legado.app.ui.components.dialog.CurlAnalyzeUrlState
import io.legado.app.ui.components.dialog.CustomGroupDialog
import io.legado.app.ui.components.dialog.CustomGroupState
import io.legado.app.ui.components.dialog.DownloadChoiceDialog
import io.legado.app.ui.components.dialog.DownloadChoiceState
import io.legado.app.ui.components.dialog.EditChangeThemeDialog
import io.legado.app.ui.components.dialog.EditSettingsDialog
import io.legado.app.ui.components.dialog.EditSettingsState
import io.legado.app.ui.components.dialog.EditTextDialog
import io.legado.app.ui.components.dialog.EditTextState
import io.legado.app.ui.components.dialog.EditorFlagsUi
import io.legado.app.ui.components.dialog.GroupEditDialog
import io.legado.app.ui.components.dialog.GroupEditState
import io.legado.app.ui.components.dialog.GroupRowUi
import io.legado.app.ui.components.dialog.GroupSelectDialog
import io.legado.app.ui.components.dialog.GroupSelectState
import io.legado.app.ui.components.dialog.SourceRowUi
import io.legado.app.ui.components.dialog.TocRowUi
import org.junit.Rule
import org.junit.Test

/**
 * 弹窗皮重写 · Part A 快照帧（18 件，对应旧 dialog_*.xml 批次 D1）。
 *
 * 出帧口径：只灌纯展示模型与空回调，不起 ViewModel / Room / 网络 / 路由 / Context；
 * 依赖宿主状态的入口一律空 lambda。每个组件形参只收状态数据类 + 回调 lambda。
 * 帧文件名由 Paparazzi 按 包名_类名_方法名 生成。
 */
class DialogRewriteSnapshotPartA {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    // 1. 听书 · 跳过片头片尾（dialog_audio_skip_credits）
    @Test
    fun audioSkipCredits() {
        paparazzi.snapshot {
            AudioSkipCreditsDialog(
                state = AudioSkipCreditsState(
                    useGlobal = false,
                    openSeconds = 15,
                    closeSeconds = 20,
                ),
                onScopeChange = {},
                onOpenSecondsChange = {},
                onCloseSecondsChange = {},
                onDismiss = {},
            )
        }
    }

    // 2. 自动阅读控制条（dialog_auto_read）
    @Test
    fun autoRead() {
        paparazzi.snapshot {
            AutoReadDialog(
                state = AutoReadState(speed = 10),
                onSpeedChange = {},
                onOpenCatalog = {},
                onOpenMainMenu = {},
                onOpenSettings = {},
                onStopAutoRead = {},
                onDismiss = {},
            )
        }
    }

    // 3. 书籍换源（dialog_book_change_source）
    @Test
    fun changeBookSource() {
        paparazzi.snapshot {
            ChangeBookSourceDialog(
                state = BookSourceState(
                    title = "洛神赋",
                    subtitle = "曹植",
                    loading = false,
                    rows = listOf(
                        SourceRowUi(0, "风起中文", "曹植", "第十三章 洛神", "1200 字", "320ms", 1, true),
                        SourceRowUi(1, "墨海书阁", "曹植", "第十二章 凌波", "980 字", "510ms", 0, false),
                        SourceRowUi(2, "云笈文库", "曹子建", "第十三章 惊鸿", "1100 字", "860ms", -1, false),
                    ),
                    statusLabel = "当前源：风起中文",
                ),
                onRowClick = {},
                onFilterChange = {},
                onScrollTop = {},
                onScrollBottom = {},
                onScrollToDur = {},
                onBack = {},
                onDismiss = {},
            )
        }
    }

    // 4. 分组编辑（dialog_book_group_edit）
    @Test
    fun groupEdit() {
        paparazzi.snapshot {
            GroupEditDialog(
                state = GroupEditState(
                    title = "编辑分组",
                    name = "历史",
                    coverUrl = null,
                    sortIndex = 0,
                    sortOptions = listOf("默认", "书架顺序", "更新时间", "最近阅读", "字数", "评分", "手动"),
                    enableRefresh = true,
                    onlyUpdateRead = false,
                    isEditing = true,
                    canDelete = true,
                ),
                onNameChange = {},
                onCoverPick = {},
                onCoverClear = {},
                onSortChange = {},
                onRefreshChange = {},
                onOnlyReadChange = {},
                onDelete = {},
                onCancel = {},
                onOk = {},
            )
        }
    }

    // 5. 分组选择（dialog_book_group_picker）
    @Test
    fun groupSelect() {
        paparazzi.snapshot {
            GroupSelectDialog(
                state = GroupSelectState(
                title = "分组选择",
                requestCode = 0,
                groups = listOf(
                    GroupRowUi(1, "历史", true),
                    GroupRowUi(2, "武侠", false),
                    GroupRowUi(3, "科幻", false),
                ),
                ),
                onToggle = { _, _ -> },
                onEdit = {},
                onAddGroup = {},
                onReorder = { _, _ -> },
                onCancel = {},
                onConfirm = {},
            )
        }
    }

    // 6. 书籍备忘录（dialog_book_memo）
    @Test
    fun bookMemo() {
        paparazzi.snapshot {
            BookMemoDialog(
                state = BookMemoState(
                    title = "备忘录",
                    updatedLabel = "更新于 2026-12-13 20:14",
                    content = "洛神之姿，翩若惊鸿，婉若游龙。",
                    draft = "",
                    editing = false,
                    loaded = true,
                    saving = false,
                    hasContent = true,
                ),
                onClose = {},
                onEdit = {},
                onSave = {},
                onCancelEdit = {},
                onClear = {},
                onDraftChange = {},
            )
        }
    }

    // 7. 书签编辑（dialog_bookmark）
    @Test
    fun bookmark() {
        paparazzi.snapshot {
            BookmarkDialog(
                state = BookmarkState(
                    chapterName = "第三章 凌波微步",
                    bookText = "翩若惊鸿，婉若游龙。",
                    noteContent = "第一卷摘录",
                    isEditing = true,
                ),
                onBookTextChange = {},
                onContentChange = {},
                onDelete = {},
                onCancel = {},
                onSave = {},
            )
        }
    }

    // 8. 换封面（dialog_change_cover）
    @Test
    fun changeCover() {
        paparazzi.snapshot {
            ChangeCoverDialog(
                state = ChangeCoverState(
                    title = "更换封面",
                    loading = false,
                    covers = List(6) { CoverRowUi("cover://$it", "封面 ${it + 1}") },
                ),
                onPickCover = {},
                onStartStop = {},
                onDismiss = {},
            )
        }
    }

    // 9. 章节换源（dialog_chapter_change_source）
    @Test
    fun changeChapterSource() {
        paparazzi.snapshot {
            ChangeChapterSourceDialog(
                state = ChapterSourceState(
                    title = "第十三章 惊鸿",
                    subtitle = "批量进度 1/12",
                    loading = false,
                    sourceRows = listOf(
                        ChapterSourceRowUi(0, "风起中文", "曹植", "第十三章 惊鸿", true),
                        ChapterSourceRowUi(1, "墨海书阁", "曹植", "第十三章 凌波", false),
                        ChapterSourceRowUi(2, "云笈文库", "曹子建", "第十二章 洛神", false),
                    ),
                    statusLabel = "当前源：风起中文",
                    tocVisible = false,
                    tocRows = listOf(
                        TocRowUi(0, "第一章 洛神", true),
                        TocRowUi(1, "第二章 凌波", false),
                        TocRowUi(2, "第三章 惊鸿", false),
                    ),
                    tocLoading = false,
                    batchMode = true,
                    batchActionsVisible = true,
                ),
                onBack = {},
                onFilterChange = {},
                onRowClick = {},
                onScrollTop = {},
                onScrollBottom = {},
                onScrollToDur = {},
                onHideToc = {},
                onTocRowClick = {},
                onBatchSkip = {},
                onBatchCacheNext = {},
                onBatchFinish = {},
            )
        }
    }

    // 10. 代码查看 / 编辑（dialog_code_view）
    @Test
    fun codeView() {
        paparazzi.snapshot {
            CodeViewDialog(
                state = CodeViewState(
                    title = "Code view",
                    code = "// 章节规则示例\n@chapterList\npattern = chapter",
                    readOnly = true,
                    previewVisible = true,
                    previewChecked = false,
                    positionProgress = 3000,
                    menuActions = listOf(
                        CodeMenuActionUi("search", "Search", true),
                        CodeMenuActionUi("fullscreen", "Fullscreen", true),
                    ),
                ),
                onPositionChange = {},
                onPreviewToggle = {},
                onCodeChange = {},
                onAction = {},
                onDismiss = {},
            )
        }
    }

    // 11. 正文编辑（dialog_content_edit）
    @Test
    fun contentEdit() {
        paparazzi.snapshot {
            ContentEditDialog(
                state = ContentEditState(
                    title = "Edit",
                    content = "翩若惊鸿，婉若游龙。荣曜秋菊，华茂春松。",
                    searchOpen = true,
                    query = "",
                    regex = false,
                    matchCase = false,
                    countLabel = "0/0",
                    prevEnabled = false,
                    nextEnabled = false,
                    positionProgress = 5000,
                    loading = false,
                    menuActions = listOf(
                        ContentEditMenuActionUi("plain", "Plain", true),
                        ContentEditMenuActionUi("copy", "Copy", true),
                    ),
                ),
                onContentChange = {},
                onQueryChange = {},
                onRegexChange = {},
                onMatchCaseChange = {},
                onPrev = {},
                onNext = {},
                onCloseSearch = {},
                onPositionChange = {},
                onAction = {},
                onDismiss = {},
            )
        }
    }

    // 12. cURL / AnalyzeUrl 互转（dialog_curl_analyze_url）
    @Test
    fun curlAnalyzeUrl() {
        paparazzi.snapshot {
            CurlAnalyzeUrlDialog(
                state = CurlAnalyzeUrlState(
                    title = "cURL / AnalyzeUrl converter",
                    directionIsCurlToAnalyze = true,
                    input = "curl 'https://example.com/book/1'",
                    output = "",
                    canInsert = true,
                    copyEnabled = false,
                    insertEnabled = false,
                    inputHint = "Paste cURL here",
                    outputHint = "AnalyzeUrl result",
                ),
                onDirectionChange = {},
                onInputChange = {},
                onConvert = {},
                onCopy = {},
                onInsert = {},
            )
        }
    }

    // 13. 自定义分组（dialog_custom_group）
    @Test
    fun customGroup() {
        paparazzi.snapshot {
            CustomGroupDialog(
                state = CustomGroupState(
                    title = "添加分组",
                    summary = "开启添加分组 / 关闭替换分组",
                    switchOn = true,
                    labelOn = "添加",
                    labelOff = "替换",
                    name = "历史",
                    suggestions = listOf("历史", "武侠", "科幻"),
                ),
                onSwitchChange = {},
                onNameChange = {},
                onConfirm = {},
                onDismiss = {},
            )
        }
    }

    // 14. 离线缓存章节区间（dialog_download_choice）
    @Test
    fun downloadChoice() {
        paparazzi.snapshot {
            DownloadChoiceDialog(
                state = DownloadChoiceState(
                    startText = "1",
                    endText = "10",
                ),
                onStartChange = {},
                onEndChange = {},
                onConfirm = { _, _ -> },
                onCancel = {},
            )
        }
    }

    // 15. 编辑器主题切换（dialog_edit_change_theme）
    @Test
    fun editChangeTheme() {
        paparazzi.snapshot {
            EditChangeThemeDialog(
                state = ChangeThemeState(
                    title = "选择主题",
                    auto = false,
                    selectedIndex = 0,
                    leftLabels = listOf("莫奈柔光", "现代深色", "日光深色", "渊默如海"),
                    rightLabels = listOf("莫奈亮光", "现代浅色", "日光浅色", "素影清晖"),
                ),
                onAutoChange = {},
                onThemeSelect = {},
            )
        }
    }

    // 16. 编辑器设置（dialog_edit_settings）
    @Test
    fun editSettings() {
        paparazzi.snapshot {
            EditSettingsDialog(
                state = EditSettingsState(
                    title = "配置",
                    fontSizeLabel = "16",
                    autoCompleteChecked = true,
                    flags = EditorFlagsUi(
                        leading = true,
                        inner = false,
                        trailing = true,
                        emptyLine = false,
                        lineSeparator = false,
                        inSelection = false,
                    ),
                ),
                onFontSizeClick = {},
                onAutoCompleteChange = {},
                onFlagChange = { _, _ -> },
            )
        }
    }

    // 17. 通用文本输入（dialog_edit_text）
    @Test
    fun editText() {
        paparazzi.snapshot {
            EditTextDialog(
                state = EditTextState(
                    title = "",
                    hint = "输入规则",
                    initialText = "示例规则",
                    suggestions = listOf("规则甲", "规则乙", "规则丙"),
                ),
                onTextChange = {},
                onConfirm = {},
                onDismiss = {},
            )
        }
    }

    // 18. 点击区域动作配置（dialog_click_action_config）
    @Test
    fun clickActionConfig() {
        val cells = listOf("返回", "目录", "菜单", "菜单", "目录", "书签", "目录", "书签", "设置")
        paparazzi.snapshot {
            ClickActionConfigDialog(
                state = ClickActionState(
                    title = "点击区域设置",
                    cells = cells.mapIndexed { index, label ->
                        ActionCellUi(regionKey = "cell_$index", label = label)
                    },
                ),
                onCellClick = {},
                onClose = {},
            )
        }
    }
}
