package io.legado.app.ui.config.b3

import io.legado.app.R
import io.legado.app.audio.SfxMode
import io.legado.app.constant.PreferKey
import io.legado.app.ui2.skin.model.SkinId
import io.legado.app.ui2.skin.spec.SkinRegistry
import io.legado.app.ui.config.backuptool.BackupToolRoute
import io.legado.app.ui.config.diag.DiagnosticPanelRoute
import io.legado.app.ui.config.readercore.ReaderCorePanelRoute
import io.legado.app.ui.book.read.sharecard.ShareCardSettings

/**
 * B3 设置页 · 分组装配（纯函数，零 Context / SP / Room / Compose 副作用依赖）。
 *
 * 〔状态上提口径〕分组与行模型全部由 [B3SettingUiState] 派生；行内点击只发 [B3SettingAction]，
 * 落盘 / 外链 / 备份 / 数据库收缩 / Activity 拉起等侧效归宿主桥接层。弹层目标（文本 / 数字盘 /
 * 单选 / 确认 / 音量滑杆）仍由屏幕本地槽位持有，目标回调内只发动作，不直写偏好。
 *
 * 分组口径：外观 / 阅读 / 星图与战役 / 备份与云同步 / 其它（任务书 §七三阶）。行视觉收口到
 * [io.legado.app.ui.card.SettingRowCard]；偏好键全部复用既有 [PreferKey]，不新增同义分叉键。
 * 文案逐字对齐 `values-zh/strings.xml` 与既有行标题，离线帧直取字面量，不走 stringResource。
 */

/** 坚果云 WebDAV 注册页（R10）。 */
private const val JIANGUOYUN_URL = "https://www.jianguoyun.com/"

/** Google TTS 引擎 Play 详情页（R12）。 */
private const val GOOGLE_TTS_URL = "https://play.google.com/store/apps/details?id=com.google.android.tts"

/**
 * 阅读核心面板注册行清单（纯函数，无 Compose 副作用，供设置页装配与注册点单测共用）。
 *
 * 每个路由一行：标题 / 摘要 / 别名取 [ReaderCorePanelRoute] 枚举；点击经 [openPanel]
 * 上交设置页宿主挂起面板。新增 core 阅读域面板时在此追加路由，不在页面内联散点注册。
 */
fun b3ReaderCorePanelRows(
    openPanel: (ReaderCorePanelRoute) -> Unit,
): List<B3Row> = ReaderCorePanelRoute.entries.map { route ->
    B3PanelRow(
        route = route,
        title = route.title,
        summary = route.summary,
        keywords = route.keywords,
        onClick = { openPanel(route) },
    )
}

/**
 * 备份与导入工具面板注册行清单（纯函数，无 Compose 副作用，供设置页装配与注册点单测共用）。
 *
 * 每个路由一行：标题 / 摘要 / 别名取 [BackupToolRoute] 枚举；点击经 [openBackupTool]
 * 上交设置页宿主挂起 [io.legado.app.ui.config.backuptool.BackupToolPanelHost] 面板。
 * 新增备份域工具面板时在此追加路由，不在页面内联散点注册。
 */
fun b3BackupToolRows(
    openBackupTool: (BackupToolRoute) -> Unit,
): List<B3Row> = BackupToolRoute.entries.map { route ->
    B3BackupToolRow(
        route = route,
        title = route.title,
        summary = route.summary,
        keywords = route.keywords,
        onClick = { openBackupTool(route) },
    )
}

/**
 * 诊断面板注册行清单（纯函数，无 Compose 副作用，供设置页装配与注册点单测共用）。
 *
 * 每个路由一行：标题 / 摘要 / 别名取 [DiagnosticPanelRoute] 枚举；点击经 [openDiagPanel]
 * 上交设置页宿主挂起 [io.legado.app.ui.config.diag.DiagnosticPanelHost] 只读诊断面板。
 * 新增诊断域面板时在此追加路由，不在页面内联散点注册。
 */
fun b3DiagPanelRows(
    openDiagPanel: (DiagnosticPanelRoute) -> Unit,
): List<B3Row> = DiagnosticPanelRoute.entries.map { route ->
    B3DiagPanelRow(
        route = route,
        title = route.title,
        summary = route.summary,
        keywords = route.keywords,
        onClick = { openDiagPanel(route) },
    )
}

/**
 * 由 [state] 装配当前可见分组列表。
 *
 * @param state 纯状态宿主快照
 * @param dispatch 动作下发口；开关 / 单选 / 落盘 / 侧效动作统一走此通道
 * @param openTarget 打开弹层目标（屏幕本地槽位路由）；目标确认回调内再发对应动作
 * @param openPanel 阅读核心面板导航回调（屏幕本地面板槽位）
 * @param openBackupTool 备份工具面板导航回调（屏幕本地面板槽位）
 * @param openDiagPanel 诊断面板导航回调（屏幕本地面板槽位）
 */
internal fun b3SettingGroups(
    state: B3SettingUiState,
    dispatch: (B3SettingAction) -> Unit,
    openTarget: (B3SheetTarget) -> Unit,
    openPanel: (ReaderCorePanelRoute) -> Unit,
    openBackupTool: (BackupToolRoute) -> Unit,
    openDiagPanel: (DiagnosticPanelRoute) -> Unit,
): List<B3SettingGroup> {
    val themeLabel = b3ThemeEntries.getOrElse(b3ThemeValues.indexOf(state.themeMode)) { b3ThemeEntries.first() }
    val fontNormalized = b3NormalizeFontPreset(state.fontFolder)
    val fontChoice = b3FontLabelFor(fontNormalized)
    val sfxMode = SfxMode.fromCode(state.sfxModeCode)
    val sfxModeLabel = sfxMode.toastLabel

    val webDavUrlSummary = state.webDavUrl?.takeIf { it.isNotBlank() } ?: "输入你的服务器地址"
    val webDavAccountSummary = state.webDavAccount?.takeIf { it.isNotBlank() } ?: "输入你的 WebDav 账号"
    val webDavPasswordSummary = state.webDavPassword?.takeIf { it.isNotBlank() }
        ?.let { "•".repeat(it.length) }
        ?: "输入你的 WebDav 授权密码"

    // R14 墨水屏四项独立降级态：由各开关当前值聚合，纯归拢不落盘；任意组合允许，不绑主开关。
    val eInkState = B3EInkState(
        animDisabled = state.switchChecked(PreferKey.noAnimScrollPage, false),
        particlesDisabled = state.switchChecked(PreferKey.noParticle, false),
        threeDDisabled = state.switchChecked(PreferKey.no3D, false),
        grayPalette = state.switchChecked(PreferKey.enableMangaGray, false),
    )

    return listOf(
        B3SettingGroup(
            title = "外观",
            rows = listOf(
                B3ValueRow(
                    title = "主题模式",
                    summary = themeLabel,
                    keywords = listOf("theme", "主题", "外观"),
                    onClick = {
                        openTarget(
                            B3SheetTarget.ListPick(
                                title = "主题模式",
                                entries = b3ThemeEntries,
                                values = b3ThemeValues,
                                current = state.themeMode,
                                onPick = { value -> dispatch(B3SettingAction.PickThemeMode(value)) },
                            ),
                        )
                    },
                ),
                B3ValueRow(
                    title = "皮肤",
                    summary = SkinRegistry.byId(SkinId(state.skinId)).name,
                    keywords = listOf("skin", "皮肤", "外观", "主题"),
                    onClick = { dispatch(B3SettingAction.OpenSkinPicker) },
                ),
                B3ValueRow(
                    title = "字体大小",
                    summary = state.fontScale.toString(),
                    keywords = listOf("font", "字体", "字号"),
                    onClick = {
                        openTarget(
                            B3SheetTarget.Number(
                                title = "字体大小",
                                min = 8,
                                max = 16,
                                current = state.fontScale,
                                unit = null,
                                defaultLabel = "恢复默认",
                                onDefault = { dispatch(B3SettingAction.ResetFontScale) },
                                onConfirm = { value -> dispatch(B3SettingAction.ConfirmFontScale(value)) },
                            ),
                        )
                    },
                ),
            ),
        ),
        B3SettingGroup(
            title = "阅读",
            rows = listOfNotNull(
                B3ValueRow(
                    title = "阅读字体",
                    summary = fontChoice,
                    keywords = listOf("font", "字体", "左传"),
                    onClick = {
                        openTarget(
                            B3SheetTarget.ListPick(
                                title = "阅读字体",
                                entries = b3FontEntries,
                                values = b3FontValues,
                                current = fontNormalized,
                                onPick = { value -> dispatch(B3SettingAction.PickFontFolder(value)) },
                            ),
                        )
                    },
                ),
                // 规格切片-03 §5：点选后立刻预览一段《左传》竖排文字；未下载档预览回落内置宋体并提示。
                B3FontPreviewRow(
                    presetValue = fontNormalized,
                    label = fontChoice,
                    keywords = listOf("font", "字体", "左传", "preview", "预览"),
                ),
                // X89：分享卡题字（落款署名）。与分享卡半屏共用同一 SP 键；空白回落默认题字，
                // 不存第二份键名。
                B3ValueRow(
                    title = "分享卡题字",
                    summary = state.inscription,
                    keywords = listOf("题字", "署名", "落款", "分享卡", "摘录", "inscription"),
                    onClick = {
                        openTarget(
                            B3SheetTarget.Text(
                                key = ShareCardSettings.KEY_INSCRIPTION,
                                title = "分享卡题字",
                                initial = state.inscription,
                                hint = ShareCardSettings.DEFAULT_INSCRIPTION,
                                password = false,
                                onConfirm = { value -> dispatch(B3SettingAction.PickInscription(value)) },
                            ),
                        )
                    },
                ),
                // G5 空态：只在接线没跑时出现；接线正常时不占行位，不制造常驻噪音。
                if (!state.sfxWired) B3InfoRow(
                    title = "音效引擎未就绪",
                    summary = "音效未接线，下面三行的档位与音量暂不生效；阅读与朗读不受影响。",
                    keywords = listOf("sound", "音效", "诊断", "未接线"),
                ) else null,
                B3ValueRow(
                    title = "音效反馈",
                    summary = "${sfxModeLabel}${state.sfxHint?.let { " · $it" } ?: ""} · 点一下切一态并试听",
                    keywords = listOf("sound", "音效", "声音", "InkSoundPool"),
                    onClick = { dispatch(B3SettingAction.TapSfxFeedback) },
                ),
                B3ValueRow(
                    title = "音效档位",
                    summary = sfxModeLabel,
                    keywords = listOf("sound", "档位", "三态", "全响", "仅音效"),
                    onClick = {
                        openTarget(
                            B3SheetTarget.ListPick(
                                title = "音效档位",
                                entries = SfxMode.entries.map { it.toastLabel },
                                values = SfxMode.entries.map { it.code.toString() },
                                current = sfxMode.code.toString(),
                                onPick = { value ->
                                    dispatch(B3SettingAction.PickSfxMode(value.toIntOrNull() ?: sfxMode.code))
                                },
                            ),
                        )
                    },
                ),
                B3ValueRow(
                    title = "音效音量",
                    summary = "${state.sfxVolume}% · 滑杆",
                    keywords = listOf("volume", "音量", "滑杆", "声音"),
                    onClick = {
                        openTarget(
                            B3SheetTarget.SfxVolume(
                                current = state.sfxVolume,
                                onConfirm = { level -> dispatch(B3SettingAction.SetSfxVolume(level)) },
                            ),
                        )
                    },
                ),
                B3InfoRow(
                    title = "系统铃声态",
                    summary = "${state.sfxRingerLabel}（音效随系统降级，不回绕系统静音）",
                    keywords = listOf("ringer", "铃声", "静音", "振动", "降级"),
                ),
                // H3 诊断可见：报「没声音」时能当场分清是引擎没起来、还是三态/系统铃声把它静了。
                // 只读一行字符串，不建池、不预加载、不写偏好。
                B3InfoRow(
                    title = "音效状态",
                    summary = state.sfxDiagnostics,
                    keywords = listOf("sound", "音效", "诊断", "状态", "没声音", "diag"),
                ),
                B3InfoRow(
                    title = "降级状态",
                    summary = eInkState.summary,
                    keywords = listOf("eink", "墨水屏", "降级"),
                ),
                B3SwitchRow(
                    key = PreferKey.enableMangaEInk,
                    title = "墨水屏模式",
                    summary = "关动画 / 关粒子 / 关 3D / 黑白灰配色",
                    def = false,
                    keywords = listOf("eink", "墨水屏", "灰度"),
                ),
                B3SwitchRow(
                    key = PreferKey.noAnimScrollPage,
                    title = "关闭翻页动画",
                    summary = "墨水屏模式下关闭页面翻页动效",
                    def = false,
                    keywords = listOf("anim", "动画"),
                ),
                B3SwitchRow(
                    key = PreferKey.noParticle,
                    title = "关闭粒子特效",
                    summary = "墨水屏模式下关闭墨爆粒子与章节氛围点云",
                    def = false,
                    keywords = listOf("particle", "粒子", "墨爆"),
                ),
                B3SwitchRow(
                    key = PreferKey.no3D,
                    title = "关闭 3D 地形",
                    summary = "墨水屏模式下降级地球仪 / 沙盘 / 地图三维渲染",
                    def = false,
                    keywords = listOf("3d", "3D", "地形", "地球仪", "沙盘"),
                ),
                B3SwitchRow(
                    key = PreferKey.enableMangaGray,
                    title = "黑白灰配色",
                    summary = "剔除彩色，仅保留黑白灰阶",
                    def = false,
                    keywords = listOf("gray", "灰度", "黑白"),
                ),
            ) + b3ReaderCorePanelRows(openPanel),
        ),
        // ── 星图与战役：把已在树里、但一直没进 Manifest 的两个产品面接出来 ──
        B3SettingGroup(
            title = "星图与战役",
            rows = listOf(
                B3ValueRow(
                    title = "星图",
                    summary = "天文投影 · 星表 / 节气 / 月建",
                    keywords = listOf("sky", "星图", "星空", "天文", "节气"),
                    onClick = { dispatch(B3SettingAction.OpenSkyActivity) },
                ),
                B3ValueRow(
                    title = "战役回放",
                    summary = "长平之战 · 回合 / 士气 / 告警",
                    keywords = listOf("replay", "战役", "回放", "推演"),
                    onClick = { dispatch(B3SettingAction.OpenReplayActivity) },
                ),
            ),
        ),
        B3SettingGroup(
            title = "备份与云同步",
            rows = listOf(
                B3ValueRow(
                    title = "WebDav 服务器地址",
                    summary = webDavUrlSummary,
                    keywords = listOf("webdav", "url", "地址"),
                    onClick = {
                        openTarget(
                            B3SheetTarget.Text(
                                key = PreferKey.webDavUrl,
                                title = "WebDav 服务器地址",
                                initial = state.webDavUrl,
                                hint = "输入你的服务器地址",
                                password = false,
                                onConfirm = { value -> dispatch(B3SettingAction.SaveWebDavUrl(value)) },
                            ),
                        )
                    },
                ),
                B3ValueRow(
                    title = "WebDav 账号",
                    summary = webDavAccountSummary,
                    keywords = listOf("webdav", "account", "账号"),
                    onClick = {
                        openTarget(
                            B3SheetTarget.Text(
                                key = PreferKey.webDavAccount,
                                title = "WebDav 账号",
                                initial = state.webDavAccount,
                                hint = "输入你的 WebDav 账号",
                                password = false,
                                onConfirm = { value -> dispatch(B3SettingAction.SaveWebDavAccount(value)) },
                            ),
                        )
                    },
                ),
                B3ValueRow(
                    title = "WebDav 密码",
                    summary = webDavPasswordSummary,
                    keywords = listOf("webdav", "password", "密码"),
                    onClick = {
                        openTarget(
                            B3SheetTarget.Text(
                                key = PreferKey.webDavPassword,
                                title = "WebDav 密码",
                                initial = state.webDavPassword,
                                hint = "输入你的 WebDav 授权密码",
                                password = true,
                                onConfirm = { value -> dispatch(B3SettingAction.SaveWebDavPassword(value)) },
                            ),
                        )
                    },
                ),
                B3ValueRow(
                    title = "测试连接",
                    summary = state.webDavTestSummary ?: "检查地址和密码后测试",
                    keywords = listOf("webdav", "test", "连接"),
                    statusDot = state.webDavTestSuccess,
                    onClick = { dispatch(B3SettingAction.TestWebDav) },
                ),
                B3ValueRow(
                    title = "推荐：坚果云 WebDAV",
                    summary = "每月 1GB 流量，够用了",
                    keywords = listOf("jianguoyun", "坚果云", "webdav"),
                    onClick = { dispatch(B3SettingAction.OpenUrl(JIANGUOYUN_URL)) },
                ),
                B3ValueRow(
                    title = "备份",
                    summary = b3BackupSummary(b3BackupContents),
                    keywords = listOf("backup", "备份"),
                    onClick = { dispatch(B3SettingAction.BackupNow) },
                ),
                B3ValueRow(
                    title = "立即同步",
                    summary = "推送阅读进度 / 生字本 / 批注 / 书签高亮，并拉取远端更新",
                    keywords = listOf("cloud", "sync", "云同步", "立即同步", "同步"),
                    statusDot = state.cloudSyncSuccess,
                    onClick = { dispatch(B3SettingAction.SyncNow) },
                ),
                B3InfoRow(
                    title = "从备份文件恢复",
                    // 冲突口径与纯函数 b3PickLaterTimestamp 同参：晚覆盖早、同戳保持本地、不做 diff 合并；
                    // 底层 Restore 合并接入该判定归备份批次（见返工报告 §O-10）。
                    summary = "文件选择契约随宿主批次接入；冲突按最后修改时间戳晚覆盖早，不做 diff 合并。",
                    keywords = listOf("restore", "恢复"),
                ),
            ) + b3BackupToolRows(openBackupTool),
        ),
        B3SettingGroup(
            title = "其它",
            rows = listOf(
                B3ValueRow(
                    title = "推荐安装 Google TTS 引擎以获得更好的朗读体验",
                    summary = "Google Play",
                    keywords = listOf("tts", "朗读", "引擎"),
                    onClick = { dispatch(B3SettingAction.OpenUrl(GOOGLE_TTS_URL)) },
                ),
                B3ValueRow(
                    title = "清理缓存",
                    summary = "清除已下载书籍和字体缓存",
                    danger = true,
                    keywords = listOf("cache", "缓存"),
                    onClick = {
                        openTarget(
                            B3SheetTarget.Confirm(
                                title = "清理缓存",
                                message = "清除已下载书籍与字体缓存？此操作不可撤销。",
                                confirmLabel = "清理",
                                onConfirm = { dispatch(B3SettingAction.ClearCache) },
                            ),
                        )
                    },
                ),
                B3ValueRow(
                    title = "清除 WebView 数据",
                    summary = "清除内置浏览器所有数据",
                    danger = true,
                    keywords = listOf("webview", "浏览器"),
                    onClick = {
                        openTarget(
                            B3SheetTarget.Confirm(
                                title = "清除 WebView 数据",
                                message = "清除内置浏览器所有数据，应用将在 3 秒后重启？",
                                confirmLabel = "清除",
                                onConfirm = { dispatch(B3SettingAction.ClearWebViewData) },
                            ),
                        )
                    },
                ),
                B3ValueRow(
                    title = "压缩数据库",
                    summary = "减小数据库文件的大小",
                    danger = true,
                    keywords = listOf("database", "数据库", "压缩"),
                    onClick = {
                        openTarget(
                            B3SheetTarget.Confirm(
                                title = "压缩数据库",
                                message = "收缩数据库文件（VACUUM）？",
                                confirmLabel = "压缩",
                                onConfirm = { dispatch(B3SettingAction.ShrinkDatabase) },
                            ),
                        )
                    },
                ),
            ) + b3DiagPanelRows(openDiagPanel),
        ),
        // ── 关于与合规：反馈 / 检查更新 / 证书校验 / 三份合规文档；旧 OtherSection 链路上的同一批入口在现役壳可达（B-1 / B-2 / B-16）。
        B3SettingGroup(
            title = "关于与合规",
            rows = listOf(
                B3ValueRow(
                    title = "问题反馈",
                    summary = "描述问题并附诊断包分享，便于排查",
                    keywords = listOf("feedback", "反馈", "问题"),
                    onClick = { dispatch(B3SettingAction.OpenFeedback) },
                ),
                B3ValueRow(
                    title = "检查更新",
                    summary = "检查应用是否有新版本",
                    keywords = listOf("update", "更新", "版本"),
                    onClick = { dispatch(B3SettingAction.CheckUpdate) },
                ),
                B3SwitchRow(
                    key = PreferKey.trustAllCerts,
                    title = "信任所有证书",
                    summary = "开启后放宽 TLS 证书与主机名校验，兼容使用自签证书的旧书源；存在中间人攻击风险，仅在确有需要时开启。",
                    def = false,
                    keywords = listOf("tls", "证书", "https", "trust"),
                    // B-9：高风险开关，翻到开启先经确认层二次拦截。
                    confirmEnable = true,
                ),
                B3ValueRow(
                    title = "用户隐私与协议",
                    summary = "用户信息与权限使用约定",
                    keywords = listOf("privacy", "隐私", "协议"),
                    onClick = { dispatch(B3SettingAction.OpenMdAsset("privacyPolicy.md", R.string.privacy_policy)) },
                ),
                B3ValueRow(
                    title = "开源许可",
                    summary = "第三方开源协议与声明",
                    keywords = listOf("license", "开源", "许可"),
                    onClick = { dispatch(B3SettingAction.OpenMdAsset("LICENSE.md", R.string.license)) },
                ),
                B3ValueRow(
                    title = "免责声明",
                    summary = "应用使用风险与责任说明",
                    keywords = listOf("disclaimer", "免责", "声明"),
                    onClick = { dispatch(B3SettingAction.OpenMdAsset("disclaimer.md", R.string.disclaimer)) },
                ),
            ),
        ),
    )
}
