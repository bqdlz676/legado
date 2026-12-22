package io.legado.app.ui.config.b3

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.audio.InkSoundPool
import io.legado.app.audio.SfxAssetKeys
import io.legado.app.constant.PreferKey
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.card.CardTextFit
import io.legado.app.ui.card.CardTokens
import io.legado.app.ui.card.SettingRowCard
import io.legado.app.ui.codex.InkCodexScreen
import io.legado.app.ui.config.backuptool.BackupToolPanelHost
import io.legado.app.ui.config.backuptool.BackupToolRoute
import io.legado.app.ui.config.datamanage.b3DataManageGroup
import io.legado.app.ui.config.diag.DiagnosticPanelHost
import io.legado.app.ui.config.diag.DiagnosticPanelRoute
import io.legado.app.ui.config.readercore.ReaderCorePanelHost
import io.legado.app.ui.config.readercore.ReaderCorePanelRoute
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.FrostPanel
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.contract.ComponentSystemParams
import io.legado.app.ui.components.rememberSpringEnter
import io.legado.app.ui.components.springEnter
import io.legado.app.ui.components.contract.ComponentVisualState
import io.legado.app.ui.components.motion.InkMotion
import io.legado.app.ui.config.settings.ConfirmSheet
import io.legado.app.ui.config.settings.GroupHeader
import io.legado.app.ui.config.settings.InkSearchField
import io.legado.app.ui.config.settings.ListPickSheet
import io.legado.app.ui.config.settings.NumberPickerSheet
import io.legado.app.ui.config.settings.SheetExitHost
import io.legado.app.ui.config.settings.TextEditSheet
import io.legado.app.ui.config.settings.rememberSheetExitController
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.skin.compose.SkinPickerScreen

/**
 * B3 设置页纯屏幕：挂 B2 主壳第三槽（[io.legado.app.ui.main.shell.ShellTab.SETTINGS]）。
 *
 * 〔MVI 状态上提〕本函数只消费 [state] 并向下发 [B3SettingAction]；SharedPreferences / Room /
 * Context 句柄全部收口到宿主桥接层（[B3SettingHost]），本屏不直挂持久化来源，Paparazzi 离线可渲染。
 *
 * 〔口径〕
 *  - 分组 / 行模型见 [b3SettingGroups]；整组承托在组件库 [FrostPanel] 磨砂面板上，暖金 1dp 描边与
 *    圆角走组件 token 槽；行视觉一律走 [SettingRowCard] 实例卡，行内排版 / 分隔线不在面板层复制。
 *  - 页面底取 LocalSkin 绢帛纸底；可点行按压暖金泛色走 [InkMotion.pressFadeTween]
 *    微过渡，不压尺寸、不挂 Material ripple；进场走 [rememberSpringEnter] / [springEnter]
 *    spring 落定，不另造补间体系。
 *  - 设置内搜索复用顶层匹配纯函数 [configPreferenceMatches]；空 query 零过滤，整组无命中
 *    隐藏，无命中落 [InkEmptyState] 兜底，不留白页（R19）。
 *  - 危险动作先经 [ConfirmSheet] 二次确认，确认后才发对应动作（R18）。
 *  - [reduceMotion] 透传系统减少动画档；本页主体为静态列表，动效集中在实例卡与既有弹层，
 *    各自动效档回 MotionSpec 单源，页面不自造时长 / 刚度（B8）。
 *  - 三族面板（阅读核心 / 备份工具 / 诊断）与器谱覆盖层是屏幕本地槽位；导航动作在屏内拦截，
 *    不向下落宿主渲染面板本体。
 */
@Composable
fun B3SettingScreen(
    state: B3SettingUiState,
    onAction: (B3SettingAction) -> Unit,
    modifier: Modifier = Modifier,
    reduceMotion: Boolean = false,
    /**
     * 是否装配数据管理域贡献组（[b3DataManageGroup]）。该组内部自读 Context / Room / IO 桥，
     * 属数据管理批次自身解耦边界；离线快照帧置 false，只渲染纯 state 派生的设置分组。
     * 生产宿主保持默认 true，分组装配拓扑与旧屏一致。
     */
    renderDomainGroups: Boolean = true,
) {
    // O-14：搜索词为 String，走 rememberSaveable 跨配置变更存活；初始值取宿主 state。
    var query by rememberSaveable { mutableStateOf(state.query) }
    // 器谱二级页覆盖层：行点击置 true，返回回调置 false；不新增底部标签、不新增路由。
    var showCodex by remember { mutableStateOf(false) }

    // B-9：高风险开关确认层文案（组合层取值后交普通闭包，不在非组合 lambda 内调 stringResource）。
    val certConfirmTitle = stringResource(R.string.trust_all_certs)
    val certConfirmMessage = stringResource(R.string.trust_all_certs_confirm)
    val confirmOkLabel = stringResource(R.string.ok)
    val confirmEnableTitle = stringResource(R.string.confirm_enable_title)
    val confirmEnableMessage = stringResource(R.string.confirm_enable_message)
    val settingEmpty = stringResource(R.string.setting_empty)
    val settingSearchNoMatch = stringResource(R.string.setting_search_no_match)
    val settingLoadFailed = stringResource(R.string.setting_load_failed)
    val retryLabel = stringResource(R.string.empty_action_retry)

    // B29 收口（Q466 / F-1）：文本 / 数字 / 单选 / 确认四类弹层各持独立槽位与一份两段式离场控制器。
    // 阶段机链路委托 config 域 SheetExitController → NoteDialogExitGate → B30 SheetExitPhaseGate，
    // b3 包内不造第二份枚举 / 守卫 / 派生表达式；四槽位互不串阶段（与 OtherSection 同口径）。
    var textTarget by remember { mutableStateOf<B3SheetTarget.Text?>(null) }
    var numberTarget by remember { mutableStateOf<B3SheetTarget.Number?>(null) }
    var listTarget by remember { mutableStateOf<B3SheetTarget.ListPick?>(null) }
    var confirmTarget by remember { mutableStateOf<B3SheetTarget.Confirm?>(null) }
    val textExit = rememberSheetExitController()
    val numberExit = rememberSheetExitController()
    val listExit = rememberSheetExitController()
    val confirmExit = rememberSheetExitController()

    // 三族面板路由槽位：行点击上交宿主挂起对应面板；onBack 置 null 摘子树，不新增底部标签 / 路由。
    var readerCoreRoute by remember { mutableStateOf<ReaderCorePanelRoute?>(null) }
    var backupToolRoute by remember { mutableStateOf<BackupToolRoute?>(null) }
    var diagRoute by remember { mutableStateOf<DiagnosticPanelRoute?>(null) }
    var skinPickerOpen by remember { mutableStateOf(false) }

    val openTarget: (B3SheetTarget) -> Unit = { target ->
        // 先过 canOpen 闸：离场动画播放中不叠同类新弹层；放行后再登记槽位、open() 回在场段。
        val canOpen = when (target) {
            is B3SheetTarget.Text -> textExit.canOpen
            is B3SheetTarget.Number -> numberExit.canOpen
            is B3SheetTarget.ListPick -> listExit.canOpen
            is B3SheetTarget.Confirm -> confirmExit.canOpen
            // 音量滑杆 / 三类 inspector 预览在本壳无独立槽位：弹层归各自面板宿主与声音分区，
            // 这里不登记壳态，闸门按不可开收口，避免叠出无控制器的空 Sheet。
            is B3SheetTarget.SfxVolume,
            is B3SheetTarget.ContrastCheck,
            is B3SheetTarget.DimmaskPreview,
            is B3SheetTarget.FontsizeLadder -> false
        }
        // D27 半屏 Sheet 弹起：竹简展开轻擦声；闸不放行时不播，避免空响。池未绑定时静默 no-op。
        if (canOpen) InkSoundPool.play(SfxAssetKeys.SFX_SHEET_OPEN)
        when (target) {
            is B3SheetTarget.Text -> if (textExit.canOpen) {
                textTarget = target
                textExit.open()
            }
            is B3SheetTarget.Number -> if (numberExit.canOpen) {
                numberTarget = target
                numberExit.open()
            }
            is B3SheetTarget.ListPick -> if (listExit.canOpen) {
                listTarget = target
                listExit.open()
            }
            is B3SheetTarget.Confirm -> if (confirmExit.canOpen) {
                confirmTarget = target
                confirmExit.open()
            }
            // 同上：无壳态槽位，分支不落 Sheet；预览 / 滑杆由对应面板宿主自行挂弹层。
            is B3SheetTarget.SfxVolume,
            is B3SheetTarget.ContrastCheck,
            is B3SheetTarget.DimmaskPreview,
            is B3SheetTarget.FontsizeLadder -> Unit
        }
    }

    // 面板导航与器谱覆盖层属屏幕本地 UI 态；其余动作原样下发宿主桥。
    val screenDispatch: (B3SettingAction) -> Unit = { action ->
        when (action) {
            is B3SettingAction.OpenReaderCorePanel -> readerCoreRoute = action.route
            is B3SettingAction.OpenBackupToolPanel -> backupToolRoute = action.route
            is B3SettingAction.OpenDiagPanel -> diagRoute = action.route
            is B3SettingAction.OpenSkinPicker -> skinPickerOpen = true
            is B3SettingAction.RequestSwitchConfirm -> openTarget(
                B3SheetTarget.Confirm(
                    title = if (action.key == PreferKey.trustAllCerts) certConfirmTitle else confirmEnableTitle,
                    message = if (action.key == PreferKey.trustAllCerts) certConfirmMessage else confirmEnableMessage,
                    confirmLabel = confirmOkLabel,
                    onConfirm = { onAction(B3SettingAction.SwitchToggle(action.key, action.next)) },
                ),
            )
            else -> onAction(action)
        }
    }


    val openPanel: (ReaderCorePanelRoute) -> Unit = { readerCoreRoute = it }
    val openBackupTool: (BackupToolRoute) -> Unit = { backupToolRoute = it }
    val openDiagPanel: (DiagnosticPanelRoute) -> Unit = { diagRoute = it }

    val stateGroups = b3SettingGroups(
        state = state,
        dispatch = screenDispatch,
        openTarget = openTarget,
        openPanel = openPanel,
        openBackupTool = openBackupTool,
        openDiagPanel = openDiagPanel,
    )
    // 数据管理组属 datamanage 域自封装 Composable（内部自读 Context / Room / 桥状态），
    // 仍挂本屏列表；其自身偏好 / 数据库解耦归数据管理批次，不在本批 b3 收口范围。
    // 离线快照帧 renderDomainGroups=false 时不装配该组，避免触碰 Room / 目录桥。
    val domainGroups = if (renderDomainGroups) listOf(b3DataManageGroup(openTarget)) else emptyList()
    val groups = stateGroups + domainGroups
    val visibleGroups = filterB3Groups(groups, query)
    val searching = query.trim().isNotEmpty()

    // 页面入场 spring：复用仓内既有 rememberSpringEnter 先例（R79 / R83 同口径），不另造补间体系。
    val enter = rememberSpringEnter(visible = true)
    // 绢帛纸底：取当前皮肤色板 paperBase；缺省回落绢帛墨金默认档，未提供 skin 时不抛异常。
    val paperBase = LocalSkin.current.palette.paperBase

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(paperBase))
            .springEnter(enter),
    ) {
        Column(Modifier.fillMaxSize()) {
            when (state.visualState) {
                // 载入中：落共享空态组件的 Loading 档占位，不另造骨架屏 / 灰块体系（四档齐备，不留白页）。
                B3VisualState.LOADING -> InkEmptyState(
                    message = stringResource(R.string.loading),
                    state = ComponentVisualState.LOADING,
                    compact = true,
                )

                // 读取失败：兜底文案优先取宿主回填的 errorMessage；无文案回落固定提示，不崩、不半屏。
                // H-5：错误档走 ERROR 视觉并挂重试出口；重读动作待宿主补 reload 契约前，重试回发一次查询刷新。
                B3VisualState.ERROR -> InkEmptyState(
                    message = state.errorMessage ?: settingLoadFailed,
                    state = ComponentVisualState.ERROR,
                    compact = true,
                    actionLabel = retryLabel,
                    onAction = { onAction(B3SettingAction.QueryChange(state.query)) },
                )

                // 空档：宿主显式置空（无设置项）；搜索无命中的回落分支收口在 READY 档内。
                B3VisualState.EMPTY -> InkEmptyState(
                    message = if (searching) settingSearchNoMatch else settingEmpty,
                    state = ComponentVisualState.EMPTY,
                    compact = true,
                )

                B3VisualState.READY -> {
                    InkSearchField(
                        query = query,
                        onQueryChange = { next ->
                            query = next
                            onAction(B3SettingAction.QueryChange(next))
                        },
                    )

                    if (visibleGroups.isEmpty()) {
                        InkEmptyState(
                            message = if (searching) settingSearchNoMatch else settingEmpty,
                            state = ComponentVisualState.EMPTY,
                            compact = true,
                        )
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            visibleGroups.forEachIndexed { index, group ->
                                item(key = "panel-${group.title ?: "group-$index"}") {
                                    B3GroupPanel(group = group, state = state, onAction = onAction)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 返回键三级收口栈：BackHandler 后注册者先收，故注册顺序自下而上为 codex → 四槽弹层 → 三族面板，
        // 触发顺序即 面板 → 既有四槽弹层 → 既有 codex（面板最高优先，codex 最低优先）。
        BackHandler(enabled = showCodex) { showCodex = false }

        val sheetActive = textTarget != null || numberTarget != null || listTarget != null || confirmTarget != null
        BackHandler(enabled = sheetActive) {
            // 四槽同场时反向收束：确认 → 单选 → 数字 → 文本，最模态的确认框先退场。
            when {
                confirmTarget != null -> confirmExit.beginExit()
                listTarget != null -> listExit.beginExit()
                numberTarget != null -> numberExit.beginExit()
                textTarget != null -> textExit.beginExit()
            }
        }

        val panelActive = readerCoreRoute != null || backupToolRoute != null || diagRoute != null || skinPickerOpen
        BackHandler(enabled = panelActive) {
            when {
                readerCoreRoute != null -> readerCoreRoute = null
                backupToolRoute != null -> backupToolRoute = null
                diagRoute != null -> diagRoute = null
                skinPickerOpen -> skinPickerOpen = false
            }
        }

        // 器谱二级页覆盖层：既有开关保留，不因三族面板接线丢入口；onBack 置 false 摘子树。
        if (showCodex) {
            InkCodexScreen(onBack = { showCodex = false }, modifier = Modifier.fillMaxSize())
        }

        // 三族面板宿主叠渲染：路由非空即在场；onBack 置 null 摘子树。
        readerCoreRoute?.let { route ->
            ReaderCorePanelHost(route = route, onBack = { readerCoreRoute = null })
        }
        backupToolRoute?.let { route ->
            BackupToolPanelHost(route = route, onBack = { backupToolRoute = null })
        }
        diagRoute?.let { route ->
            DiagnosticPanelHost(route = route, onBack = { diagRoute = null })
        }
        if (skinPickerOpen) {
            SkinPickerScreen(
                currentSkinId = state.skinId,
                onPick = { skinPickerOpen = false },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    // 两段式离场收束宿主：dismiss 先走 beginExit() 进离场段（派生 visible=false、子树保留播离场动画），
    // SheetExitHost 按 ComponentPalette.DURATION_MASK 等效延时后 finishExit()，回调清槽位摘子树；
    // 不再 dismiss 即摘（旧 B3SheetHost 直清槽位路径已删，不留兼容层）。
    textTarget?.let { target ->
        SheetExitHost(textExit, onFinished = {
            // D27 半屏 Sheet 关闭：竹简卷回反向轻擦声；离场动画收束摘子树时播。
            InkSoundPool.play(SfxAssetKeys.SFX_SHEET_CLOSE)
            textTarget = null
        }) {
            TextEditSheet(
                visible = textExit.visible,
                title = target.title,
                initial = target.initial,
                hint = target.hint,
                password = target.password,
                onConfirm = { value -> target.onConfirm(value) },
                onDismiss = { textExit.beginExit() },
            )
        }
    }
    numberTarget?.let { target ->
        SheetExitHost(numberExit, onFinished = {
            InkSoundPool.play(SfxAssetKeys.SFX_SHEET_CLOSE)
            numberTarget = null
        }) {
            NumberPickerSheet(
                visible = numberExit.visible,
                title = target.title,
                min = target.min,
                max = target.max,
                current = clampB3Int(target.current, target.min, target.max),
                unit = target.unit,
                defaultLabel = target.defaultLabel,
                onDefault = target.onDefault,
                onConfirm = { value -> target.onConfirm(value) },
                onDismiss = { numberExit.beginExit() },
            )
        }
    }
    listTarget?.let { target ->
        SheetExitHost(listExit, onFinished = {
            InkSoundPool.play(SfxAssetKeys.SFX_SHEET_CLOSE)
            listTarget = null
        }) {
            ListPickSheet(
                visible = listExit.visible,
                title = target.title,
                entries = target.entries,
                values = target.values,
                current = target.current,
                onPick = { value -> target.onPick(value) },
                onDismiss = { listExit.beginExit() },
            )
        }
    }
    confirmTarget?.let { target ->
        SheetExitHost(confirmExit, onFinished = {
            InkSoundPool.play(SfxAssetKeys.SFX_SHEET_CLOSE)
            confirmTarget = null
        }) {
            ConfirmSheet(
                visible = confirmExit.visible,
                title = target.title,
                message = target.message,
                confirmLabel = target.confirmLabel,
                danger = true,
                onConfirm = { target.onConfirm() },
                onDismiss = { confirmExit.beginExit() },
            )
        }
    }
}

/** 行实例卡渲染：开关行读 [state] 当前态并下发翻转动作；取值 / 导航行挂点击；说明行只读。 */
@Composable
private fun B3RowCard(
    row: B3Row,
    state: B3SettingUiState,
    onAction: (B3SettingAction) -> Unit,
    showDivider: Boolean,
) {
    when (row) {
        is B3SwitchRow -> {
            val checked = state.switchChecked(row.key, row.def)
            SettingRowCard(
                title = row.title,
                value = row.summary,
                checked = checked,
                onCheckedChange = { next ->
                    // B-9：高风险开关翻到开启先交确认层；关闭与普通开关直接落盘。
                    val action = if (row.confirmEnable && next) {
                        B3SettingAction.RequestSwitchConfirm(row.key, next)
                    } else {
                        B3SettingAction.SwitchToggle(row.key, next)
                    }
                    onAction(action)
                    row.onChange?.invoke(next)
                },
                showDivider = showDivider,
            )
        }

        is B3ValueRow -> PressRow(onClick = row.onClick) {
            SettingRowCard(
                title = row.title,
                value = row.summary,
                statusDot = row.statusDot,
                // H-12：危险动作行标题走朱砂层级，与普通取值行拉开风险区分。
                danger = row.danger,
                showArrow = true,
                showDivider = showDivider,
            )
        }

        // 三族导航行：与取值行同卡貌，箭头 + 点击上交面板宿主；路由回调已在分组装配时闭合。
        is B3PanelRow -> PressRow(onClick = row.onClick) {
            SettingRowCard(
                title = row.title,
                value = row.summary,
                showArrow = true,
                showDivider = showDivider,
            )
        }

        is B3BackupToolRow -> PressRow(onClick = row.onClick) {
            SettingRowCard(
                title = row.title,
                value = row.summary,
                showArrow = true,
                showDivider = showDivider,
            )
        }

        is B3DiagPanelRow -> PressRow(onClick = row.onClick) {
            SettingRowCard(
                title = row.title,
                value = row.summary,
                showArrow = true,
                showDivider = showDivider,
            )
        }

        is B3InfoRow -> SettingRowCard(
            title = row.title,
            value = row.summary,
            showDivider = showDivider,
        )

        // 字体预览块：竖排《左传》样文；未下载档回落内置宋体并附首次下载提示（见 b3FontDownloadHint）。
        is B3FontPreviewRow -> B3FontPreview(row = row)
    }
}

/**
 * 阅读字体预览块：按当前档位即时渲染一段《左传》竖排样文。
 *
 * 口径（切片-03 §5）：点选即预览；Noto Serif SC 内置直取字体系统宋体族；霞鹜文楷 / 志安瘦金体
 * 未下载期间回落内置宋体，提示「首次选择时下载」，不联网、不自带字库。注音 / 批注小字不在本预览内，
 * 实际阅读时维持无衬线（InkFonts 注音槽独立解析，不随正文族切换）。
 */
@Composable
private fun B3FontPreview(row: B3FontPreviewRow) {
    val palette = LocalSkin.current.palette
    val hint = b3FontDownloadHint(row.presetValue)
    val columns = b3PreviewColumns()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ComponentTokens.spaceLg, vertical = ComponentTokens.spaceSm),
    ) {
        // 竖排：列序即自右向左的阅读次序；每列逐字自上而下堆叠，字形正立不旋转。
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.Top,
        ) {
            columns.forEach { column ->
                Column(
                    modifier = Modifier.padding(horizontal = ComponentTokens.spaceXs),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CardTextFit.units(column).forEach { unit ->
                        BasicText(
                            text = unit,
                            style = TextStyle(
                                color = CardTokens.ink,
                                fontSize = CardTokens.text14,
                                // 预览正文回字体系统宋体族槽；平台 Serif 兜底，未注入定制字体时不崩。
                                fontFamily = InkFonts.composeFamily,
                                textAlign = TextAlign.Center,
                                // 竖排行距口径同卡片标题：字号 ×1.25，全站竖排单一行距。
                                lineHeight = CardTokens.text14 * 1.25f,
                            ),
                        )
                    }
                }
            }
        }

        BasicText(
            text = B3_PREVIEW_SOURCE + (hint?.let { " · $it" } ?: ""),
            style = TextStyle(
                color = Color(palette.textTertiary),
                fontSize = CardTokens.text11,
                // 出处 / 提示小字维持无衬线，不随预览正文宋体族切换。
                fontFamily = InkFonts.composeSansFamily,
            ),
        )
    }
}

/**
 * 分组磨砂面板：整组（标题 + 各行）承托在组件库 [FrostPanel] 磨砂面之上。
 *
 * 描边取 [ComponentTokens.borderWidth] 暖金 1dp（`palette.gold1`），圆角走 [ComponentTokens.sheetRadius]
 * 组件槽；页内不内联 hex、不自造圆角 / 线宽值。行视觉仍收口 [SettingRowCard] 实例卡，
 * 面板只做分组磨砂承托，不复制行内排版 / 阴影 / 骨架屏代码。
 */
@Composable
private fun B3GroupPanel(
    group: B3SettingGroup,
    state: B3SettingUiState,
    onAction: (B3SettingAction) -> Unit,
) {
    val palette = LocalSkin.current.palette
    val shape = RoundedCornerShape(ComponentTokens.sheetRadius)
    FrostPanel(
        modifier = Modifier
            .fillMaxWidth()
            // 分组间距 16dp 槽：上下各半档；左右 16dp 页边距，与搜索条呼吸一致。
            .padding(horizontal = ComponentTokens.spaceLg, vertical = ComponentTokens.spaceLg / 2)
            .clip(shape)
            .border(ComponentTokens.borderWidth, Color(palette.gold1), shape),
        shape = shape,
    ) {
        Column(Modifier.fillMaxWidth()) {
            if (!group.title.isNullOrBlank()) {
                GroupHeader(text = group.title)
            }
            group.rows.forEachIndexed { index, row ->
                B3RowCard(
                    row = row,
                    state = state,
                    onAction = onAction,
                    showDivider = index < group.rows.lastIndex,
                )
            }
        }
    }
}

/**
 * 可点行按压层：整行点击上交 [onClick]，按压暖金泛色走 [InkMotion.pressFadeTween] 微过渡，
 * 不压尺寸、不挂 Material ripple；行本体视觉仍收口 [SettingRowCard]，不复制行内排版。
 *
 * 为什么点击挂在本层而不是 [SettingRowCard] 内部：实例卡未暴露 InteractionSource，按压态
 * 需在持有点击的一侧采集；本层承接导航行点击，读屏角色仍报按钮（[Role.Button]），命中区与
 * 原整行点击一致。开关行 / 说明行不经本层，开关回调仍由实例卡自绘开关触发。
 */
@Composable
private fun PressRow(onClick: () -> Unit, content: @Composable () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val overlayAlpha by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = InkMotion.pressFadeTween(),
        label = "b3-row-press",
    )

    Box(
        Modifier
            .fillMaxWidth()
            // 触达区最小高回组件系统参数 48dp 槽，不写裸 dp 字面量。
            .heightIn(min = ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp)
            .semantics { role = Role.Button }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
    ) {
        content()
        if (overlayAlpha > 0f) {
            Box(
                Modifier.matchParentSize()
                    .background(
                        ComponentTokens.brandGold.copy(
                            alpha = ComponentTokens.accentOverlay(pressed = true, hovered = false) * overlayAlpha,
                        ),
                    ),
            )
        }
    }
}
