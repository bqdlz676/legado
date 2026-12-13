package io.legado.app.ci.screenshot

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.dialog.RssFavoriteState
import io.legado.app.ui.components.dialog.RssFavoriteDialog
import io.legado.app.ui.components.dialog.RuleSubEditState
import io.legado.app.ui.components.dialog.RuleSubEditDialog
import io.legado.app.ui.components.dialog.SelectSectionExportState
import io.legado.app.ui.components.dialog.SelectSectionExportDialog
import io.legado.app.ui.components.dialog.ExportMode
import io.legado.app.ui.components.dialog.ServerConfigState
import io.legado.app.ui.components.dialog.ServerConfigDialog
import io.legado.app.ui.components.dialog.SleepTimerState
import io.legado.app.ui.components.dialog.SleepTimerDialog
import io.legado.app.ui.components.dialog.SourcePickerRowUi
import io.legado.app.ui.components.dialog.SourcePickerState
import io.legado.app.ui.components.dialog.SourcePickerDialog
import io.legado.app.ui.components.dialog.TextContainerMode
import io.legado.app.ui.components.dialog.TextContainerSectionUi
import io.legado.app.ui.components.dialog.TextContainerState
import io.legado.app.ui.components.dialog.TextContainerDialog
import io.legado.app.ui.components.dialog.TocRuleRowUi
import io.legado.app.ui.components.dialog.TocRulePickerState
import io.legado.app.ui.components.dialog.TocRulePickerDialog
import io.legado.app.ui.components.dialog.TocRuleEditState
import io.legado.app.ui.components.dialog.TocRuleEditDialog
import io.legado.app.ui.components.dialog.UrlOptionState
import io.legado.app.ui.components.dialog.UrlOptionDialog
import io.legado.app.ui.components.dialog.VariableState
import io.legado.app.ui.components.dialog.VariableDialog
import io.legado.app.ui.components.dialog.VideoSettingsState
import io.legado.app.ui.components.dialog.VideoSettingsDialog
import io.legado.app.ui.components.dialog.WaitOverlay
import io.legado.app.ui.components.dialog.WebViewContainer
import io.legado.app.ui.components.dialog.DialogListShell
import org.junit.Rule
import org.junit.Test

/**
 * Dialog 重写快照帧 · Part C（旧 XML 弹窗第三批）。
 *
 * 出帧口径与 [DialogsSnapshotPartA] 一致：只灌纯展示模型与空回调，不起 ViewModel / Room /
 * 网络 / 路由，不读 SP / appCtx / 平台位图；形参名 / 类型逐项对齐主源签名，不猜默认值。
 * 色值 / 曲线 / 时长只取 [ComponentTokens] 与其真值源，帧内不内联 hex。
 *
 * 覆盖：15 个仍有活引用的旧 XML 逐帧；`dialog_simulated_reading` / `dialog_tip_config`
 * 已在 be945c3ce 作为零引用孤儿删除，无活宿主，本批不补帧（论证见接线-D3 回执）。
 */
class DialogRewriteSnapshotPartC {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    /** 等待遮罩：茶玻磨砂底 + 暖金环形进度 + 提示文案（旧 dialog_wait / WaitDialog）。 */
    @Test
    fun waitOverlayLoading() {
        paparazzi.snapshot {
            WaitOverlay(message = "加载中…")
        }
    }

    /** 定时睡眠：时间档 / 章节档 chips + 自定义入口 + 状态行（旧 dialog_sleep_timer）。 */
    @Test
    fun sleepTimerDialog() {
        paparazzi.snapshot {
            SleepTimerDialog(
                state = SleepTimerState(
                    minute = 30,
                    chapter = 0,
                    useEpisodes = false,
                    statusLabel = "30 分钟后停止",
                ),
                onPickMinute = {},
                onPickChapter = {},
                onOpenCustom = {},
                onCustomValueChange = {},
                onCustomConfirm = {},
                onOff = {},
                onDismiss = {},
            )
        }
    }

    /** 书源选择：搜索框 + 三行书源（显示名 + 分组）+ 底部动作（旧 dialog_source_picker）。 */
    @Test
    fun sourcePickerDialog() {
        paparazzi.snapshot {
            SourcePickerDialog(
                state = SourcePickerState(
                    query = "",
                    rows = listOf(
                        SourcePickerRowUi("1", "译文名著精选", "外文社"),
                        SourcePickerRowUi("2", "古典小说拾遗", "古籍"),
                        SourcePickerRowUi("3", "现代散文选", "文学"),
                    ),
                    loading = false,
                    error = null,
                ),
                onQueryChange = {},
                onPick = {},
                onOpenDelayPicker = {},
                onDismiss = {},
            )
        }
    }

    /** 规则订阅编辑：类型 chips + 名称 / Url + 自动更新族勾选 + 间隔（旧 dialog_rule_sub_edit）。 */
    @Test
    fun ruleSubEditDialog() {
        paparazzi.snapshot {
            RuleSubEditDialog(
                state = RuleSubEditState(
                    typeIndex = 0,
                    typeOptions = listOf("BookSource", "RssSource", "ReplaceRule"),
                    name = "默认订阅",
                    url = "https://example.com/rules.json",
                    autoUpdate = true,
                    silentUpdate = false,
                    updateInterval = "24",
                ),
                onTypeChange = {},
                onNameChange = {},
                onUrlChange = {},
                onAutoUpdateChange = {},
                onSilentUpdateChange = {},
                onIntervalChange = {},
                onSave = {},
                onDismiss = {},
            )
        }
    }

    /** 导出章节范围：全部 / 自定义单选 + 文件名 + 分册大小 + 章节范围（旧 dialog_select_section_export）。 */
    @Test
    fun selectSectionExportDialog() {
        paparazzi.snapshot {
            SelectSectionExportDialog(
                state = SelectSectionExportState(
                    mode = ExportMode.CUSTOM,
                    filename = "name-author-epubIndex",
                    episodeSize = "1",
                    scope = "1-5,8,10-18",
                    filenameHint = "变量：name, author, epubIndex",
                ),
                onModeChange = {},
                onFilenameChange = {},
                onSizeChange = {},
                onScopeChange = {},
                onRunFilenameScript = {},
                onConfirm = {},
                onDismiss = {},
            )
        }
    }

    /** 目录规则选择：新增 / 导入 + 搜索 + 规则行（单选圈 + 名 + 示例 + 开关 + 编辑 / 删除）（旧 dialog_toc_regex）。 */
    @Test
    fun tocRulePickerDialog() {
        paparazzi.snapshot {
            TocRulePickerDialog(
                state = TocRulePickerState(
                    query = "",
                    rows = listOf(
                        TocRuleRowUi(1, "第一章 标题", "第[一二三四五六七八九十]+章", enabled = true, selected = true),
                        TocRuleRowUi(2, "卷名", "卷[上下一二三四]", enabled = true, selected = false),
                        TocRuleRowUi(3, "回目", "第\\d+回", enabled = false, selected = false),
                    ),
                    loading = false,
                    error = null,
                ),
                onQueryChange = {},
                onSelect = {},
                onToggleEnabled = { _, _ -> },
                onEdit = {},
                onDelete = {},
                onAdd = {},
                onImport = {},
                onConfirm = {},
                onDismiss = {},
            )
        }
    }

    /** 目录规则编辑：名称 / 正则 / 替换 JS / 示例四字段 + 粘贴 / 复制 / 保存（旧 dialog_toc_regex_edit）。 */
    @Test
    fun tocRuleEditDialog() {
        paparazzi.snapshot {
            TocRuleEditDialog(
                state = TocRuleEditState(
                    name = "第一章 标题",
                    regex = "^第[一二三四五六七八九十]+章.*",
                    replacement = "$1",
                    example = "第一章 兰亭集序",
                ),
                onNameChange = {},
                onRegexChange = {},
                onReplacementChange = {},
                onExampleChange = {},
                onSave = {},
                onCopy = {},
                onPaste = {},
                onDismiss = {},
            )
        }
    }

    /** RSS 收藏配置：标题 / 分组 + 删除 / 取消 / 确定（旧 dialog_rss_favorite_config）。 */
    @Test
    fun rssFavoriteDialog() {
        paparazzi.snapshot {
            RssFavoriteDialog(
                state = RssFavoriteState(
                    title = "桃花源记",
                    group = "古文",
                ),
                onTitleChange = {},
                onGroupChange = {},
                onSave = {},
                onDelete = {},
                onDismiss = {},
            )
        }
    }

    /** Url 选项：useWebView 勾选 + method / charset / headers 等十字段（旧 dialog_url_option_edit）。 */
    @Test
    fun urlOptionDialog() {
        paparazzi.snapshot {
            UrlOptionDialog(
                state = UrlOptionState(
                    useWebView = false,
                    method = "GET",
                    charset = "UTF-8",
                    headers = "",
                    body = "",
                    retry = "3",
                    type = "html",
                    webJs = "",
                    js = "",
                    bodyJs = "",
                    dnsIp = "",
                ),
                onUpdate = {},
                onOk = {},
                onDismiss = {},
            )
        }
    }

    /** 变量设置：变量值字段 + 注释文案 + 保存（旧 dialog_variable）。 */
    @Test
    fun variableDialog() {
        paparazzi.snapshot {
            VariableDialog(
                state = VariableState(
                    title = "变量",
                    key = "chapterUrl",
                    variable = "{chapterUrl}",
                    comment = "章节链接变量，规则内回填",
                ),
                onVariableChange = {},
                onSave = {},
                onDismiss = {},
            )
        }
    }

    /** 视频播放设置：四个勾选 + 长按速度行（旧 dialog_video_settings）。 */
    @Test
    fun videoSettingsDialog() {
        paparazzi.snapshot {
            VideoSettingsDialog(
                state = VideoSettingsState(
                    autoPlay = true,
                    defaultFloatWindow = false,
                    startFull = true,
                    fullBottomProgress = true,
                    pressSpeedLabel = "3.0x",
                    decodeStrategyLabel = "自动",
                    codecName = "—",
                    codecKindLabel = "未知",
                    fallbackLabel = "未回落",
                    droppedFrames = 0,
                    rebufferCount = 0,
                ),
                onAutoPlayChange = {},
                onFloatWindowChange = {},
                onStartFullChange = {},
                onProgressChange = {},
                onOpenSpeedPicker = {},
                onCycleDecodeStrategy = {},
                onDismiss = {},
            )
        }
    }

    /** WebDAV 服务器配置：名称 + 类型 + 地址 / 用户名 / 密码（明文切换）（旧 dialog_webdav_server）。 */
    @Test
    fun serverConfigDialog() {
        paparazzi.snapshot {
            ServerConfigDialog(
                state = ServerConfigState(
                    name = "私有云盘",
                    typeIndex = 0,
                    typeOptions = listOf("WEBDAV"),
                    url = "https://dav.example.com/",
                    username = "reader",
                    password = "••••••••",
                    passwordVisible = false,
                ),
                onNameChange = {},
                onTypeChange = {},
                onUrlChange = {},
                onUsernameChange = {},
                onPasswordChange = {},
                onTogglePasswordVisible = {},
                onSave = {},
                onDismiss = {},
            )
        }
    }

    /** 通用文本容器：标题 + 搜索栏 + 分节 chips + 滚动正文（旧 dialog_text_view）。 */
    @Test
    fun textContainerDialog() {
        paparazzi.snapshot {
            TextContainerDialog(
                state = TextContainerState(
                    title = "帮助",
                    content = "晋太原中，武陵人捕鱼为业。缘溪行，忘路之远近。忽逢桃花林，夹岸数百步，中无杂树，芳草鲜美，落英缤纷。",
                    mode = TextContainerMode.MD,
                    searchVisible = true,
                    query = "桃花",
                    matchCount = 2,
                    matchIndex = 0,
                    sections = listOf(
                        TextContainerSectionUi(0, "全文", 0),
                        TextContainerSectionUi(1, "缘起", 1),
                        TextContainerSectionUi(2, "见闻", 1),
                    ),
                    selectedSection = 0,
                ),
                onQueryChange = {},
                onPrevMatch = {},
                onNextMatch = {},
                onSectionSelect = {},
                onEditFull = {},
                onDismiss = {},
            )
        }
    }

    /** WebView 容器壳：标题栏 + 关闭 + 平台槽；WebView 本体由宿主 AndroidView 注入（旧 dialog_web_view）。 */
    @Test
    fun webViewContainerShell() {
        paparazzi.snapshot {
            WebViewContainer(
                title = "网页",
                onClose = {},
                webSlot = {
                    BasicText(
                        "WebView 挂载位（AndroidView 由宿主注入）",
                        style = androidx.compose.ui.text.TextStyle(color = ComponentTokens.textTertiary),
                    )
                },
            )
        }
    }

    /**
     * 通用列表壳：搜索 + 三行条目 + 底部按钮行（旧 dialog_recycler_view 容器替代）。
     * 旧 FastScrollRecyclerView / 加载圈 / 空态布局由 LazyColumn + InkEmptyState 接管。
     */
    @Test
    fun dialogListShell() {
        paparazzi.snapshot {
            DialogListShell(
                title = "选择条目",
                searchQuery = "",
                onSearchQueryChange = {},
                loading = false,
                isEmpty = false,
                emptyMessage = "暂无条目",
                error = null,
                onRetry = null,
                onDismiss = {},
                footer = {
                    androidx.compose.foundation.layout.Row(
                        modifier = androidx.compose.ui.Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        BasicText(
                            "取消",
                            style = androidx.compose.ui.text.TextStyle(color = ComponentTokens.textSecondary),
                        )
                        BasicText(
                            "确定",
                            style = androidx.compose.ui.text.TextStyle(color = ComponentTokens.textPrimary),
                        )
                    }
                },
                rows = {
                    itemsIndexed(
                        listOf("条目一 · 兰亭集序", "条目二 · 桃花源记", "条目三 · 归去来兮辞"),
                    ) { _, label ->
                        BasicText(
                            label,
                            style = androidx.compose.ui.text.TextStyle(color = ComponentTokens.textPrimary),
                            modifier = androidx.compose.ui.Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        )
                    }
                },
            )
        }
    }
}
