package io.legado.app.ui.config.sections

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import io.legado.app.R
import io.legado.app.constant.AppConst
import io.legado.app.constant.AppLog
import io.legado.app.constant.PreferKey
import io.legado.app.help.UpdateChecker
import io.legado.app.help.UpdateManifest
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.about.CrashLogsDialog
import io.legado.app.ui.about.FeedbackDialog
import io.legado.app.ui.about.UpdateCheckDialog
import io.legado.app.ui.config.checksource.CheckSourceSheet
import io.legado.app.ui.config.directlink.DirectLinkUploadSheet
import io.legado.app.ui.config.preview.A11yCheckPreviewSheet
import io.legado.app.ui.config.preview.AudioResumeBookmarkPreviewSheet
import io.legado.app.ui.config.preview.AudiofadePreviewSheet
import io.legado.app.ui.config.preview.DictionaryPopupPreviewSheet
import io.legado.app.ui.config.preview.DictpickPreviewSheet
import io.legado.app.ui.config.preview.FacetPreviewSheet
import io.legado.app.ui.config.preview.RecallPreviewSheet
import io.legado.app.ui.config.preview.ShelfArrangePreviewSheet
import io.legado.app.ui.config.preview.ShelfGridSpecPreviewSheet
import io.legado.app.ui.config.preview.SourceHealthScorePreviewSheet
import io.legado.app.ui.config.preview.PermPlanPreviewSheet
import io.legado.app.ui.config.preview.TtsqueuePreviewSheet
import io.legado.app.ui.config.preview.TtsvoicePreviewSheet
import io.legado.app.ui.config.settings.ListRow
import io.legado.app.ui.config.settings.NumberPickerSheet
import io.legado.app.ui.config.settings.NumberTarget
import io.legado.app.ui.config.settings.SettingGroup
import io.legado.app.ui.config.settings.SettingList
import io.legado.app.ui.config.settings.SectionActions
import io.legado.app.ui.config.settings.SheetExitHost
import io.legado.app.ui.config.settings.SwitchRow
import io.legado.app.ui.config.settings.TextEditSheet
import io.legado.app.ui.config.settings.rememberSheetExitController
import io.legado.app.ui.config.settings.ValueRow
import io.legado.app.utils.putPrefString
import io.legado.app.utils.removePref
import kotlinx.coroutines.launch

/**
 * 其它设置分区（对应旧 pref_config_other.xml + OtherConfigFragment）。
 *
 * 行项与旧 Preference 一一对应；开关 / 列表 / 数字 / 文本编辑全部走 Compose 自绘弹层，
 * 数据落盘仍写同一批偏好键。服务启停、日志级别等副作用在 onChange 里按旧口径回吐。
 */
@Composable
fun OtherSection(actions: SectionActions) {
    val context = LocalContext.current
    val vm = actions.vm

    var numberTarget by remember { mutableStateOf<NumberTarget?>(null) }
    // B29：数字盘 / 文本编辑各持一份两段式离场控制器，离场段拒收重复打开。
    val numberExit = rememberSheetExitController()
    val textExit = rememberSheetExitController()
    // core 词典 / 朗读域只读预览面板槽位（查看型入口，不接既有查词与朗读链路）。
    val previewExit = rememberSheetExitController()
    var previewTarget by remember { mutableStateOf<PreviewTarget?>(null) }
    // core 音频与朗读域只读查看面板槽位（查看型入口，不接既有朗读 / 播放链路）。
    val audioPreviewExit = rememberSheetExitController()
    var audioPreviewTarget by remember { mutableStateOf<AudioPreviewTarget?>(null) }
    // core 无障碍域只读查看面板槽位：适配检查 / 申请计划（查看型入口，不接既有无障碍 / 权限链路）。
    val a11yPreviewExit = rememberSheetExitController()
    var a11yPreviewTarget by remember { mutableStateOf<A11yPreviewTarget?>(null) }
    val permPlanPreviewExit = rememberSheetExitController()
    var permPlanPreviewTarget by remember { mutableStateOf<PermPlanPreviewTarget?>(null) }
    // X122：书源校验 / 直链上传规则两个新面槽位；各持一份两段式离场控制器，与既有分区弹层同口径。
    var checkSourceOpen by remember { mutableStateOf(false) }
    val checkSourceExit = rememberSheetExitController()
    var directLinkOpen by remember { mutableStateOf(false) }
    val directLinkExit = rememberSheetExitController()

    // 文本编辑弹层目标（回调回写型；与 BackupSection 按偏好键回写的 PrefTextTarget 包内唯一名，避免同名 Redeclaration）
    var textTarget by remember { mutableStateOf<TextEditTarget?>(null) }

    // 手动检查更新：检查中禁用重复点击；命中新版本时挂起清单结果，交给 Compose 弹窗展示。
    val scope = rememberCoroutineScope()
    var checkingUpdate by remember { mutableStateOf(false) }
    var updateManifest by remember { mutableStateOf<UpdateManifest?>(null) }

    val startUpdateCheck = {
        val url = AppConfig.updateCheckUrl.trim()
        when {
            checkingUpdate -> Unit
            url.isBlank() -> actions.toast(context.getString(R.string.update_source_not_configured))
            else -> {
                checkingUpdate = true
                scope.launch {
                    runCatching { UpdateChecker.fetch(url) }
                        .onSuccess { manifest ->
                            if (UpdateChecker.isNewer(manifest, AppConst.appInfo.versionCode)) {
                                updateManifest = manifest
                            } else {
                                actions.toast(context.getString(R.string.update_already_latest))
                            }
                        }
                        .onFailure { e ->
                            AppLog.put("手动检查更新失败", e)
                            actions.toast(context.getString(R.string.update_check_failed))
                        }
                    checkingUpdate = false
                }
            }
        }
    }

    val languageEntries = context.resources.getStringArray(R.array.language).toList()
    val languageValues = context.resources.getStringArray(R.array.language_value).toList()
    val syncEntries = context.resources.getStringArray(R.array.book_metadata_sync_options).toList()
    val syncValues = context.resources.getStringArray(R.array.book_metadata_sync_values).toList()
    val homeEntries = context.resources.getStringArray(R.array.default_home_page).toList()
    val homeValues = context.resources.getStringArray(R.array.default_home_page_value).toList()

    val groups = listOf(
        SettingGroup(
            null,
            listOf(
                ListRow(
                    key = PreferKey.language,
                    title = stringRes(R.string.language),
                    entries = languageEntries,
                    values = languageValues,
                    def = "auto",
                ) { /* 语言切换旧口径为重启，交由宿主事件处理 */ },
                ListRow(
                    key = PreferKey.bookMetadataSync,
                    title = stringRes(R.string.book_metadata_sync),
                    summary = stringRes(R.string.book_metadata_sync_summary),
                    entries = syncEntries,
                    values = syncValues,
                    def = "never",
                ) { },
            ),
        ),
        SettingGroup(
            stringRes(R.string.main_activity),
            listOf(
                SwitchRow(PreferKey.autoRefresh, stringRes(R.string.pt_auto_refresh), stringRes(R.string.ps_auto_refresh), false),
                SwitchRow(PreferKey.onlyUpdateRead, stringRes(R.string.only_update_read), stringRes(R.string.ps_only_update_read), false),
                SwitchRow(PreferKey.defaultToRead, stringRes(R.string.pt_default_read), stringRes(R.string.ps_default_read), false),
                SwitchRow(PreferKey.showDiscovery, stringRes(R.string.show_discovery), def = true),
                SwitchRow(PreferKey.showDiscoveryFastScroller, stringRes(R.string.show_discovery_fast_scroller), def = false),
                SwitchRow(PreferKey.showRss, stringRes(R.string.show_rss), def = true),
                ListRow(
                    key = PreferKey.defaultHomePage,
                    title = stringRes(R.string.default_home_page),
                    entries = homeEntries,
                    values = homeValues,
                    def = "bookshelf",
                ) { },
            ),
        ),
        SettingGroup(
            stringRes(R.string.other_setting),
            listOf(
                ValueRow(stringRes(R.string.user_agent), value = AppConfig.userAgent) {
                    if (textExit.canOpen) {
                        textTarget = TextEditTarget(R.string.user_agent, AppConfig.userAgent) { v ->
                            if (v.isBlank()) context.removePref(PreferKey.userAgent) else context.putPrefString(PreferKey.userAgent, v)
                        }
                        textExit.open()
                    }
                },
                ValueRow(stringRes(R.string.custom_hosts), stringRes(R.string.custom_hosts_summary)) {
                    if (textExit.canOpen) {
                        textTarget = TextEditTarget(R.string.custom_hosts, AppConfig.customHosts) { v ->
                            context.putPrefString(PreferKey.customHosts, v)
                        }
                        textExit.open()
                    }
                },
                SwitchRow(PreferKey.webServiceWakeLock, stringRes(R.string.web_service_wake_lock), stringRes(R.string.web_service_wake_lock_summary), false),
                ValueRow(stringRes(R.string.book_tree_uri_t), stringRes(R.string.book_tree_uri_s)) {
                    actions.pickFolder { uri -> if (uri != null) AppConfig.defaultBookTreeUri = uri }
                },
                ValueRow(stringRes(R.string.source_edit_text_max_line), value = AppConfig.sourceEditMaxLine.toString()) {
                    if (numberExit.canOpen) {
                        numberTarget = NumberTarget(R.string.source_edit_text_max_line, 10, Int.MAX_VALUE, AppConfig.sourceEditMaxLine) {
                            AppConfig.sourceEditMaxLine = it
                        }
                        numberExit.open()
                    }
                },
                ValueRow(stringRes(R.string.check_source_config), value = io.legado.app.model.CheckSource.summary) {
                    // 入口改落新设置面内页弹层；旧壳 CheckSourceConfig 类保留供书源域 showDialog 旧调用链，不在本分区再拉起。
                    if (checkSourceExit.canOpen) {
                        checkSourceOpen = true
                        checkSourceExit.open()
                    }
                },
                ValueRow(stringRes(R.string.direct_link_upload_rule), stringRes(R.string.direct_link_upload_rule_summary)) {
                    // 入口改落新设置面内页弹层；旧壳 DirectLinkUploadConfig 类保留供旧调用链，不在本分区再拉起。
                    if (directLinkExit.canOpen) {
                        directLinkOpen = true
                        directLinkExit.open()
                    }
                },
                SwitchRow(PreferKey.cronet, "Cronet", stringRes(R.string.pref_cronet_summary), false),
                SwitchRow(
                    PreferKey.trustAllCerts,
                    stringRes(R.string.trust_all_certs),
                    stringRes(R.string.trust_all_certs_summary),
                    false,
                ),
                SwitchRow(PreferKey.antiAlias, stringRes(R.string.anti_alias), stringRes(R.string.pref_anti_alias_summary), false),
                ValueRow(stringRes(R.string.bitmap_cache_size), value = AppConfig.bitmapCacheSize.toString()) {
                    if (numberExit.canOpen) {
                        numberTarget = NumberTarget(R.string.bitmap_cache_size, 1, 1024, AppConfig.bitmapCacheSize) {
                            AppConfig.bitmapCacheSize = it
                        }
                        numberExit.open()
                    }
                },
                ValueRow(stringRes(R.string.image_retain_number), value = AppConfig.imageRetainNum.toString()) {
                    if (numberExit.canOpen) {
                        numberTarget = NumberTarget(R.string.image_retain_number, 0, 999, AppConfig.imageRetainNum) {
                            AppConfig.imageRetainNum = it
                        }
                        numberExit.open()
                    }
                },
                ValueRow(stringRes(R.string.pre_download), value = AppConfig.preDownloadNum.toString()) {
                    if (numberExit.canOpen) {
                        numberTarget = NumberTarget(R.string.pre_download, 0, 9999, AppConfig.preDownloadNum) {
                            AppConfig.preDownloadNum = it
                        }
                        numberExit.open()
                    }
                },
                SwitchRow(PreferKey.replaceEnableDefault, stringRes(R.string.replace_enable_default_t), stringRes(R.string.replace_enable_default_s), true),
                SwitchRow("mediaButtonOnExit", stringRes(R.string.media_button_on_exit_title), stringRes(R.string.media_button_on_exit_summary), true),
                SwitchRow(PreferKey.readAloudByMediaButton, stringRes(R.string.read_aloud_by_media_button_title), stringRes(R.string.read_aloud_by_media_button_summary), false),
                SwitchRow(PreferKey.ignoreAudioFocus, stringRes(R.string.ignore_audio_focus_title), stringRes(R.string.ignore_audio_focus_summary), false),
                SwitchRow(PreferKey.autoClearExpired, stringRes(R.string.auto_clear_expired), stringRes(R.string.auto_clear_expired_summary), true),
                SwitchRow(PreferKey.showAddToShelfAlert, stringRes(R.string.show_add_to_shelf_alert_title), stringRes(R.string.show_add_to_shelf_alert_summary), true),
                SwitchRow("autoUpdateVariant", stringRes(R.string.auto_update), stringRes(R.string.auto_update_summary), true),
                // 手动检查更新：清单地址可配置（留空即未配置更新源）；检查中禁用重复点击并在右侧显示进行态。
                ValueRow(
                    stringRes(R.string.check_update),
                    if (checkingUpdate) stringRes(R.string.update_checking) else stringRes(R.string.check_update_summary),
                    enabled = !checkingUpdate,
                ) {
                    startUpdateCheck()
                },
                ValueRow(stringRes(R.string.update_check_url_title), stringRes(R.string.update_check_url_summary)) {
                    if (textExit.canOpen) {
                        textTarget = TextEditTarget(R.string.update_check_url_title, AppConfig.updateCheckUrl) { v ->
                            AppConfig.updateCheckUrl = v.trim()
                        }
                        textExit.open()
                    }
                },
                SwitchRow(PreferKey.liveUpdateNotifications, stringRes(R.string.live_update_notifications), stringRes(R.string.live_update_notifications_summary), false),
                SwitchRow(PreferKey.showMangaUi, stringRes(R.string.show_manga_ui), def = true),
                ValueRow(stringRes(R.string.video_setting), stringRes(R.string.video_setting_summary)) {
                    actions.showVideoSettings()
                },
                ValueRow(stringRes(R.string.web_port_title), value = AppConfig.webPort.toString()) {
                    if (numberExit.canOpen) {
                        numberTarget = NumberTarget(R.string.web_port_title, 1024, 60000, AppConfig.webPort) { AppConfig.webPort = it }
                        numberExit.open()
                    }
                },
                ValueRow(stringRes(R.string.mcp_port_title), value = AppConfig.mcpPort.toString()) {
                    if (numberExit.canOpen) {
                        numberTarget = NumberTarget(R.string.mcp_port_title, 1024, 65530, AppConfig.mcpPort) { AppConfig.mcpPort = it }
                        numberExit.open()
                    }
                },
                SwitchRow(PreferKey.jsSourceApiTokenRequired, stringRes(R.string.js_source_api_token_required_title), stringRes(R.string.js_source_api_token_required_summary), true),
                ValueRow(stringRes(R.string.js_source_api_token_title), stringRes(R.string.js_source_api_token_summary)) {
                    if (textExit.canOpen) {
                        textTarget = TextEditTarget(R.string.js_source_api_token_title, AppConfig.jsSourceApiToken) { v ->
                            AppConfig.jsSourceApiToken = v
                        }
                        textExit.open()
                    }
                },
                ValueRow(stringRes(R.string.clear_cache), stringRes(R.string.clear_cache_summary), danger = true) { vm.clearCache() },
                ValueRow(stringRes(R.string.clear_webview_data), stringRes(R.string.clear_webview_data_summary), danger = true) { vm.clearWebViewData() },
                ValueRow(stringRes(R.string.shrink_database), stringRes(R.string.shrink_database_summary), danger = true) { vm.shrinkDatabase() },
                ValueRow(stringRes(R.string.threads_num_title), value = AppConfig.threadCount.toString()) {
                    if (numberExit.canOpen) {
                        numberTarget = NumberTarget(R.string.threads_num_title, 1, 999, AppConfig.threadCount) { AppConfig.threadCount = it }
                        numberExit.open()
                    }
                },
                SwitchRow(PreferKey.processText, stringRes(R.string.add_to_text_context_menu_t), stringRes(R.string.add_to_text_context_menu_s), true),
                SwitchRow(PreferKey.recordLog, stringRes(R.string.record_log), stringRes(R.string.record_debug_log), false),
                SwitchRow(PreferKey.recordHttpLog, stringRes(R.string.record_http_log), stringRes(R.string.record_http_log_summary), false),
                SwitchRow(PreferKey.recordHeapDump, stringRes(R.string.record_heap_dump_t), stringRes(R.string.record_heap_dump_s), false),
                // 迁移自旧关于页：崩溃日志查看（排障基础设施，Q-280）。
                ValueRow(stringRes(R.string.crash_log)) {
                    actions.showDialog(CrashLogsDialog::class.java)
                },
                // 问题反馈：问题描述 + 诊断日志包分享 / 摘要拷贝（无后端，仅本地打包后走系统分享）。
                ValueRow(stringRes(R.string.feedback_title), summary = stringRes(R.string.feedback_summary)) {
                    actions.showDialog(FeedbackDialog::class.java)
                },
                // core 词典辞书域：取词清洗预览（只读对照面板，不改既有查词链路）。
                ValueRow(stringRes(R.string.dictpick_preview_title), stringRes(R.string.dictpick_preview_summary)) {
                    if (previewExit.canOpen) {
                        previewTarget = PreviewTarget.Dictpick
                        previewExit.open()
                    }
                },
                // core 词典辞书域：查词弹窗状态对照（可视化 core 状态机，不接既有 DictDialog 链路）。
                ValueRow(stringRes(R.string.dict_popup_preview_title), stringRes(R.string.dict_popup_preview_summary)) {
                    if (previewExit.canOpen) {
                        previewTarget = PreviewTarget.Popup
                        previewExit.open()
                    }
                },
                // core 音频与朗读域：音色候选匹配（只读预览，不改既有朗读链路）。
                ValueRow(stringRes(R.string.ttsvoice_preview_title), stringRes(R.string.ttsvoice_preview_summary)) {
                    if (previewExit.canOpen) {
                        previewTarget = PreviewTarget.Ttsvoice
                        previewExit.open()
                    }
                },
                // core 搜索与推荐域：多源召回排序对照（只读预览，不改既有搜索结果流）。
                ValueRow(stringRes(R.string.recall_preview_title), stringRes(R.string.recall_preview_summary)) {
                    if (previewExit.canOpen) {
                        previewTarget = PreviewTarget.Recall
                        previewExit.open()
                    }
                },
                // core 搜索与推荐域：三档分面统计对照（只读预览，不改既有结果分组口径）。
                ValueRow(stringRes(R.string.facet_preview_title), stringRes(R.string.facet_preview_summary)) {
                    if (previewExit.canOpen) {
                        previewTarget = PreviewTarget.Facet
                        previewExit.open()
                    }
                },
                // core 书架域：排序 / 分组规则对照查看（只读面板，不改既有书架链路）。
                ValueRow(stringRes(R.string.arrange_preview_title), stringRes(R.string.arrange_preview_summary)) {
                    if (previewExit.canOpen) {
                        previewTarget = PreviewTarget.Arrange
                        previewExit.open()
                    }
                },
                // core 书源域：健康度评分规则对照查看（只读面板，不改既有书源检查链路）。
                ValueRow(stringRes(R.string.sourcehealth_preview_title), stringRes(R.string.sourcehealth_preview_summary)) {
                    if (previewExit.canOpen) {
                        previewTarget = PreviewTarget.SourceHealth
                        previewExit.open()
                    }
                },
                // core 书架域：书卡网格布局规格推导查看（只读面板，不改既有书架卡片链路）。
                ValueRow(stringRes(R.string.gridspec_preview_title), stringRes(R.string.gridspec_preview_summary)) {
                    if (previewExit.canOpen) {
                        previewTarget = PreviewTarget.GridSpec
                        previewExit.open()
                    }
                },
                // core 音频与朗读域：朗读队列状态查看（只读面板，不改既有朗读链路）。
                ValueRow("朗读队列查看器", "core 队列排序、出队、打断挂起与跨章出队状态对照") {
                    if (audioPreviewExit.canOpen) {
                        audioPreviewTarget = AudioPreviewTarget.Ttsqueue
                        audioPreviewExit.open()
                    }
                },
                // core 音频与朗读域：淡入淡出包络取样预览（只读面板，不改既有播放器淡入淡出设置）。
                ValueRow("淡入淡出包络预览", "core 四段包络时间点与取样增益曲线对照") {
                    if (audioPreviewExit.canOpen) {
                        audioPreviewTarget = AudioPreviewTarget.Audiofade
                        audioPreviewExit.open()
                    }
                },
                // core 音频与朗读域：断点续播 / 书签规则对照（只读面板，不改既有播放进度持久化）。
                ValueRow("断点续播 / 书签对照", "core 越界钳制、读完顺延与书签去重合并规则对照") {
                    if (audioPreviewExit.canOpen) {
                        audioPreviewTarget = AudioPreviewTarget.ResumeBookmark
                        audioPreviewExit.open()
                    }
                },
                // core 无障碍域：字号 / 行距 / 对比度 / 控件触达适配判定与建议对照（只读面板，不改既有无障碍设置）。
                ValueRow(stringRes(R.string.a11y_check_sheet_title), stringRes(R.string.a11y_check_preview_summary)) {
                    if (a11yPreviewExit.canOpen) {
                        a11yPreviewTarget = A11yPreviewTarget.Check
                        a11yPreviewExit.open()
                    }
                },
                // core 无障碍域：按场景推导的权限申请顺序 / 时机 / 理由对照（只读面板，不实际申请权限）。
                ValueRow(stringRes(R.string.permplan_sheet_title), stringRes(R.string.permplan_preview_summary)) {
                    if (permPlanPreviewExit.canOpen) {
                        permPlanPreviewTarget = PermPlanPreviewTarget.Plan
                        permPlanPreviewExit.open()
                    }
                },
                // 迁移自旧关于页：三份合规文档（隐私协议 / 开源许可 / 免责声明，Q-280）。
                ValueRow(stringRes(R.string.privacy_policy), summary = stringRes(R.string.privacy_policy_summary)) {
                    actions.showMdAsset(R.string.privacy_policy, "privacyPolicy.md")
                },
                ValueRow(stringRes(R.string.license), summary = stringRes(R.string.license_summary)) {
                    actions.showMdAsset(R.string.license, "LICENSE.md")
                },
                ValueRow(stringRes(R.string.disclaimer), summary = stringRes(R.string.disclaimer_summary)) {
                    actions.showMdAsset(R.string.disclaimer, "disclaimer.md")
                },
            ),
        ),
    )

    SettingList(groups)

    numberTarget?.let { target ->
        SheetExitHost(numberExit, onFinished = { numberTarget = null }) {
            NumberPickerSheet(
                visible = numberExit.visible,
                title = stringRes(target.titleRes),
                min = target.min,
                max = target.max,
                current = target.current,
                onConfirm = target.apply,
                onDismiss = { numberExit.beginExit() },
            )
        }
    }
    textTarget?.let { target ->
        SheetExitHost(textExit, onFinished = { textTarget = null }) {
            TextEditSheet(
                visible = textExit.visible,
                title = stringRes(target.titleRes),
                initial = target.initial,
                hint = "",
                onConfirm = target.apply,
                onDismiss = { textExit.beginExit() },
            )
        }
    }
    previewTarget?.let { target ->
        SheetExitHost(previewExit, onFinished = { previewTarget = null }) {
            when (target) {
                PreviewTarget.Dictpick -> DictpickPreviewSheet(
                    visible = previewExit.visible,
                    onDismiss = { previewExit.beginExit() },
                )
                PreviewTarget.Popup -> DictionaryPopupPreviewSheet(
                    visible = previewExit.visible,
                    onDismiss = { previewExit.beginExit() },
                )
                PreviewTarget.Ttsvoice -> TtsvoicePreviewSheet(
                    visible = previewExit.visible,
                    onDismiss = { previewExit.beginExit() },
                )
                PreviewTarget.Recall -> RecallPreviewSheet(
                    visible = previewExit.visible,
                    onDismiss = { previewExit.beginExit() },
                )
                PreviewTarget.Facet -> FacetPreviewSheet(
                    visible = previewExit.visible,
                    onDismiss = { previewExit.beginExit() },
                )
                PreviewTarget.Arrange -> ShelfArrangePreviewSheet(
                    visible = previewExit.visible,
                    onDismiss = { previewExit.beginExit() },
                )
                PreviewTarget.SourceHealth -> SourceHealthScorePreviewSheet(
                    visible = previewExit.visible,
                    onDismiss = { previewExit.beginExit() },
                )
                PreviewTarget.GridSpec -> ShelfGridSpecPreviewSheet(
                    visible = previewExit.visible,
                    onDismiss = { previewExit.beginExit() },
                )
            }
        }
    }
    audioPreviewTarget?.let { target ->
        SheetExitHost(audioPreviewExit, onFinished = { audioPreviewTarget = null }) {
            when (target) {
                AudioPreviewTarget.Ttsqueue -> TtsqueuePreviewSheet(
                    visible = audioPreviewExit.visible,
                    onDismiss = { audioPreviewExit.beginExit() },
                )
                AudioPreviewTarget.Audiofade -> AudiofadePreviewSheet(
                    visible = audioPreviewExit.visible,
                    onDismiss = { audioPreviewExit.beginExit() },
                )
                AudioPreviewTarget.ResumeBookmark -> AudioResumeBookmarkPreviewSheet(
                    visible = audioPreviewExit.visible,
                    onDismiss = { audioPreviewExit.beginExit() },
                )
            }
        }
    }
    a11yPreviewTarget?.let { target ->
        SheetExitHost(a11yPreviewExit, onFinished = { a11yPreviewTarget = null }) {
            when (target) {
                A11yPreviewTarget.Check -> A11yCheckPreviewSheet(
                    visible = a11yPreviewExit.visible,
                    onDismiss = { a11yPreviewExit.beginExit() },
                )
            }
        }
    }
    permPlanPreviewTarget?.let { target ->
        SheetExitHost(permPlanPreviewExit, onFinished = { permPlanPreviewTarget = null }) {
            when (target) {
                PermPlanPreviewTarget.Plan -> PermPlanPreviewSheet(
                    visible = permPlanPreviewExit.visible,
                    onDismiss = { permPlanPreviewExit.beginExit() },
                )
            }
        }
    }

    if (checkSourceOpen) {
        SheetExitHost(checkSourceExit, onFinished = { checkSourceOpen = false }) {
            CheckSourceSheet(
                visible = checkSourceExit.visible,
                onDismiss = { checkSourceExit.beginExit() },
            )
        }
    }
    if (directLinkOpen) {
        SheetExitHost(directLinkExit, onFinished = { directLinkOpen = false }) {
            DirectLinkUploadSheet(
                visible = directLinkExit.visible,
                onDismiss = { directLinkExit.beginExit() },
            )
        }
    }

    updateManifest?.let { manifest ->
        UpdateCheckDialog(
            manifest = manifest,
            onDismiss = { updateManifest = null },
        )
    }
}

@Composable
private fun stringRes(id: Int): String = androidx.compose.ui.res.stringResource(id)

/**
 * 文本编辑弹层待决目标（仅本分区使用；回调回写型）。
 *
 * 命名避开同包 BackupSection 内按偏好键回写的 `PrefTextTarget`：
 * Kotlin 同包两个顶层声明即便都标 private，同名仍按 Redeclaration 冲突（可见性管访问、不管身份）。
 */
private data class TextEditTarget(val titleRes: Int, val initial: String?, val apply: (String) -> Unit)

/**
 * core 只读预览面板槽位标识；三个面板共用一份离场控制器，互不串阶段。
 */
private enum class PreviewTarget {
    Dictpick,
    Popup,
    Ttsvoice,
    Recall,
    Facet,
    Arrange,
    SourceHealth,
    GridSpec,
}

/**
 * core 音频与朗读域只读查看面板槽位标识；三个面板共用一份离场控制器，互不串阶段。
 */
private enum class AudioPreviewTarget {
    Ttsqueue,
    Audiofade,
    ResumeBookmark,
}

/**
 * core 无障碍域适配检查面板槽位标识；单面板专用离场控制器。
 */
private enum class A11yPreviewTarget {
    Check,
}

/**
 * core 无障碍域权限申请计划面板槽位标识；单面板专用离场控制器。
 */
private enum class PermPlanPreviewTarget {
    Plan,
}
