package io.legado.app.ui.rss.subscribe

import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.script.rhino.runScriptWithContext
import io.legado.app.R
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.RssSource
import io.legado.app.help.source.SourceHelp
import io.legado.app.lib.dialogs.alert
import io.legado.app.receiver.NetworkChangedListener
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkBottomSheet
import io.legado.app.ui.components.InkCard
import io.legado.app.ui.components.InkCardVariant
import io.legado.app.ui.components.InkDivider
import io.legado.app.ui.components.InkDividerVariant
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.InkLoadingDots
import io.legado.app.ui.components.InkSwitch
import io.legado.app.ui.components.ToolAction
import io.legado.app.ui.components.ToolPageScaffold
import io.legado.app.ui.components.motion.InkMotion
import io.legado.app.ui.components.rememberSpringEnter
import io.legado.app.ui.components.springEnter
import io.legado.app.ui.login.SourceLoginActivity
import io.legado.app.ui.main.rss.RssAdapter
import io.legado.app.ui.rss.article.ReadRecordDialog
import io.legado.app.ui.rss.article.RssSortActivity
import io.legado.app.ui.rss.favorites.RssFavoritesActivity
import io.legado.app.ui.rss.ink.RssErrorState
import io.legado.app.ui.rss.ink.formatUpdateTime
import io.legado.app.ui.rss.ink.rssBodyFamily
import io.legado.app.ui.rss.ink.rssBodySize
import io.legado.app.ui.rss.ink.rssCaptionSize
import io.legado.app.ui.rss.ink.rssCardRadius
import io.legado.app.ui.rss.ink.rssCinnabar
import io.legado.app.ui.rss.ink.rssGap
import io.legado.app.ui.rss.ink.rssGold
import io.legado.app.ui.rss.ink.rssInk
import io.legado.app.ui.rss.ink.rssItemTitleSize
import io.legado.app.ui.rss.ink.rssPaper
import io.legado.app.ui.rss.ink.rssSecondary
import io.legado.app.ui.rss.ink.rssSerifFamily
import io.legado.app.ui.rss.ink.rssSurface
import io.legado.app.ui.rss.ink.rssTagRadius
import io.legado.app.ui.rss.ink.rssTertiary
import io.legado.app.ui.rss.read.ReadRssActivity
import io.legado.app.ui.rss.source.edit.RssSourceEditActivity
import io.legado.app.ui.rss.source.manage.RssSourceActivity
import io.legado.app.ui.rss.subscription.RuleSubActivity
import io.legado.app.utils.NetworkUtils
import io.legado.app.utils.openUrl
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startActivity
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 落文 · RSS 订阅主界面（Compose 回填，承接 R12 删除的旧 `RssFragment`）。
 *
 * 〔接线口径〕
 *  - 数据只走 [appDb.rssSourceDao] 既有查询：全量启用 [flowEnabled]、分组启用
 *    [flowEnabledByGroup]、关键字 [flowEnabled(searchKey)]、分组名册 [flowEnabledGroups]；
 *    不自造新表、不复制 DAO SQL；
 *  - 搜索联动：输入关键字走 [flowEnabled]；点分组条把 `group:<名>` 回写搜索框，
 *    再由 [flowEnabledByGroup] 过滤，等价旧 `searchView.setQuery("group:$name", true)`；
 *  - 条目动作：点击进 [RssSortActivity]（多 URL 源）或 [ReadRssActivity]（单 URL / 起始 HTML）；
 *    长按出动作半屏（置顶 / 编辑 / 登录 / 停用 / 删除）；拖拽手柄长摁拖动排序，松手按位置
 *    回写 `customOrder`；行内开关启停源；
 *  - 顶栏动作：历史记录 [ReadRecordDialog]、收藏 [RssFavoritesActivity]、源管理
 *    [RssSourceActivity]；首行规则订阅入口 [RuleSubActivity]；
 *  - 视觉只取 RSS kit 转发的阅读页冻结 token 与共享 Ink 组件，不引 Material 默认样式、
 *    不内联裸色值。
 *
 * 〔视觉口径（R81 对齐 RssSortShell / ReadRssShell 同体系）〕
 *  - 页面底绢帛纸底 [rssPaper]；条目卡绢帛磨砂面 [rssSurface] + 1dp 暖金描边
 *    （[ComponentTokens.brandGold] 派生 45% 透），圆角 [rssCardRadius]，不挂 Material elevation；
 *  - 条目信息：源名宋体单行省略；分组 / 注释（缺省回源 URL）云灰小字；最近更新时间
 *    [formatUpdateTime] 云灰小字；有更新的源在名前置 4dp 古铜小点 [ComponentTokens.brandCopper]，
 *    不整行变灰、不放大字号；
 *  - 分组标签：石青 [ComponentTokens.stoneBlue] 窄标签，选中态暖金 12% 淡底 + 暖金字；
 *  - 三态闭环：初始加载居中 [InkLoadingDots]；空列表 [InkEmptyState] 带「去添加订阅」入口；
 *    失败 [RssErrorState] 可点重试；
 *  - 手感：条目按压金辉泛色走 [InkMotion.pressFadeTween]（120ms 微过渡回落），不压尺寸、
 *    不挂 Material ripple；进场弹簧复用既有 [rememberSpringEnter]，不新造动效体系。
 *
 * 〔边界兜底〕分组 / 源流任一报错写 [AppLog] 并落错误态文案；空列表落 [InkEmptyState]；
 * 单 URL / 起始 HTML 的 JS 解析失败回落可读 toast，不崩、不留空白条目。
 */
@Composable
fun RssSubscribeScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var query by remember { mutableStateOf("") }
    val sources = remember { mutableStateListOf<RssSource>() }
    val groups = remember { mutableStateListOf<String>() }
    var loading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var retryKey by remember { mutableStateOf(0) }
    // 离线判定复用仓内既有 NetworkChangedListener + NetworkUtils.isAvailable 单源；
    // 不在组合期自造全局网络状态，回调只刷新 offline 供空态档位推导。
    var offline by remember { mutableStateOf(!NetworkUtils.isAvailable()) }

    DisposableEffect(context) {
        val listener = NetworkChangedListener(context)
        listener.onNetworkChanged = { offline = !NetworkUtils.isAvailable() }
        listener.register()
        onDispose { listener.unRegister() }
    }

    var actionTarget by remember { mutableStateOf<RssSource?>(null) }

    // 分组名册：仅启用源的分组，与旧碎片 initGroupData 同口径。
    LaunchedEffect(Unit) {
        appDb.rssSourceDao.flowEnabledGroups()
            .catch { AppLog.put("订阅界面获取分组数据失败\n${it.localizedMessage}", it) }
            .flowOn(Dispatchers.IO)
            .collect { list ->
                groups.clear()
                groups.addAll(list)
            }
    }

    // 源流：空词 → 全部启用；`group:` 前缀 → 启用分组流；其余 → 关键字过滤。
    LaunchedEffect(query, retryKey) {
        loading = true
        errorMessage = null
        val flow = when {
            query.isBlank() -> appDb.rssSourceDao.flowEnabled()
            query.startsWith("group:") ->
                appDb.rssSourceDao.flowEnabledByGroup(query.substringAfter("group:"))
            else -> appDb.rssSourceDao.flowEnabled(query)
        }
        flow.catch {
            AppLog.put("订阅界面更新数据出错", it)
            errorMessage = it.localizedMessage
        }.flowOn(Dispatchers.IO).conflate().collect { list ->
            sources.clear()
            sources.addAll(list)
            loading = false
        }
    }

    // ── 拖拽排序工作副本：数据源刷新后按稳定键归并，新条目追加末尾；拖拽中被摘掉则收口本次会话。 ──
    val workingList = remember { mutableStateListOf<RssSource>() }
    val rowBounds = remember { mutableStateMapOf<String, Rect>() }
    var draggingKey by remember { mutableStateOf<String?>(null) }
    var dragPointerY by remember { mutableStateOf(0f) }
    var preDragOrder by remember { mutableStateOf<List<RssSource>>(emptyList()) }
    val listState = rememberLazyListState()

    LaunchedEffect(sources, query) {
        val byUrl = sources.associateBy { it.sourceUrl }
        val kept = workingList.mapNotNull { byUrl[it.sourceUrl] }
        val fresh = sources.filterNot { byUrl.containsKey(it.sourceUrl) }
        workingList.clear()
        workingList.addAll(kept + fresh)
        if (draggingKey != null && draggingKey !in byUrl) draggingKey = null
    }

    // 拖到列表顶 / 底边缘按 16ms 步进自动滚动；会话结束随协程取消收口，无常驻轮询。
    val edgePx = with(LocalDensity.current) { 48.dp.toPx() }
    LaunchedEffect(draggingKey) {
        if (draggingKey == null) return@LaunchedEffect
        val viewportHeight = listState.layoutInfo.viewportSize.height.toFloat()
        while (true) {
            when {
                dragPointerY < edgePx -> listState.scrollBy(-edgePx)
                dragPointerY > viewportHeight - edgePx -> listState.scrollBy(edgePx)
            }
            delay(16)
        }
    }

    fun startDrag(source: RssSource) {
        preDragOrder = workingList.toList()
        draggingKey = source.sourceUrl
    }

    fun moveDragTo(rootPos: Offset) {
        val key = draggingKey ?: return
        dragPointerY = rootPos.y
        val target = keyAtPoint(rowBounds, rootPos) ?: return
        if (target == key) return
        moveItemByKey(workingList, key, target)
    }

    fun endDrag() {
        draggingKey = null
        // 拖拽落盘：按新位置重写 customOrder，口径对齐 RssSourceViewModel.move（DAO update 可变参）。
        val reordered = workingList.toList()
        scope.launch(Dispatchers.IO) {
            val array = reordered.mapIndexed { index, source ->
                source.copy(customOrder = index)
            }.toTypedArray()
            appDb.rssSourceDao.update(*array)
        }
    }

    fun cancelDrag() {
        workingList.clear()
        workingList.addAll(preDragOrder)
        draggingKey = null
    }

    // ── 条目动作（逐条对齐旧 RssFragment.CallBack / RssAdapter.showMenu） ──

    fun openSource(source: RssSource) {
        scope.launch {
            if (source.singleUrl) {
                val url = withContext(Dispatchers.IO) {
                    runCatching { resolveSingleUrl(source) }.getOrNull()
                }
                when {
                    url != null && url.startsWith("http", true) ->
                        ReadRssActivity.start(
                            context, true, source.sourceUrl, source.sourceName, url,
                        )
                    url != null -> context.openUrl(url)
                    else -> context.toastOnUi("源地址解析失败")
                }
            } else {
                val html = withContext(Dispatchers.IO) {
                    runCatching { resolveStartHtml(source) }.getOrNull()
                }
                if (html.isNullOrBlank()) {
                    RssSortActivity.start(context, null, source.sourceUrl)
                } else {
                    ReadRssActivity.start(
                        context, true, source.sourceUrl, source.sourceName, startHtml = html,
                    )
                }
            }
        }
    }

    fun topSource(source: RssSource) = scope.launch(Dispatchers.IO) {
        val minOrder = appDb.rssSourceDao.minOrder - 1
        appDb.rssSourceDao.update(source.copy(customOrder = minOrder))
    }

    fun editSource(source: RssSource) {
        context.startActivity<RssSourceEditActivity> {
            putExtra("sourceUrl", source.sourceUrl)
        }
    }

    fun loginSource(source: RssSource) {
        context.startActivity<SourceLoginActivity> {
            putExtra("type", "rssSource")
            putExtra("key", source.sourceUrl)
        }
    }

    fun disableSource(source: RssSource) = scope.launch(Dispatchers.IO) {
        appDb.rssSourceDao.enable(source.sourceUrl, false)
    }

    fun toggleEnable(source: RssSource, enabled: Boolean) = scope.launch(Dispatchers.IO) {
        appDb.rssSourceDao.enable(source.sourceUrl, enabled)
    }

    fun askDelete(source: RssSource) {
        context.alert(R.string.draw) {
            setMessage(context.getString(R.string.sure_del) + "\n" + source.sourceName)
            yesButton {
                scope.launch(Dispatchers.IO) {
                    SourceHelp.deleteRssSources(listOf(source))
                }
            }
            noButton()
        }
    }

    // R42 接线：旧 RssAdapter.CallBack 六动作在本屏的宿主实现；行点击 / 长按半屏均经此桥转发。
    val callBack = remember {
        RssSubscriptionCallBack(
            onOpen = { openSource(it) },
            onTop = { topSource(it) },
            onEdit = { editSource(it) },
            onLogin = { loginSource(it) },
            onDisable = { disableSource(it) },
            onDelete = { askDelete(it) },
        )
    }

    fun openHistory() {
        // 实例重载拉起：订阅页历史为全量记录，origin 传 null；与 RssSortActivity 既有调用同一助手。
        (context as? AppCompatActivity)?.showDialogFragment(ReadRecordDialog(null))
    }

    fun openFavorites() {
        context.startActivity<RssFavoritesActivity>()
    }

    fun openManage() {
        context.startActivity<RssSourceActivity>()
    }

    fun openRuleSub() {
        context.startActivity<RuleSubActivity>()
    }

    val spring = rememberSpringEnter(visible = true)

    ToolPageScaffold(
        title = stringResource(R.string.rss),
        onBack = onBack,
        modifier = modifier.springEnter(spring),
        actions = listOf(
            ToolAction(label = stringResource(R.string.history), onClick = ::openHistory),
            ToolAction(label = stringResource(R.string.favorite), onClick = ::openFavorites),
            ToolAction(label = stringResource(R.string.setting), onClick = ::openManage),
        ),
    ) {
        Column(Modifier.fillMaxSize().background(rssPaper)) {
            SubscribeSearchField(
                query = query,
                onQueryChange = { query = it },
            )
            GroupChips(
                groups = groups,
                currentQuery = query,
                onSelectGroup = { group -> query = "group:$group" },
                onClear = { query = "" },
            )
            RuleSubEntryCard(onClick = ::openRuleSub)
            InkDivider(variant = InkDividerVariant.CLOUD_LINE)

            // 离线但本地订阅源仍在：列表顶部出通栏轻提示条；条身不挂手势，行点击 / 长按入口照常可用。
            if (RssSubscribeEmptySlotDeriver.shouldShowOfflineBanner(
                    offline = offline,
                    listEmpty = workingList.isEmpty(),
                )
            ) {
                RssOfflineCacheBanner()
            }

            Box(Modifier.weight(1f)) {
                when {
                    workingList.isEmpty() && loading -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        InkLoadingDots(Modifier.padding(vertical = 4.dp))
                    }

                    workingList.isEmpty() -> when (
                        RssSubscribeEmptySlotDeriver.derive(
                            errorMessage = errorMessage,
                            offline = offline,
                            query = query,
                            listEmpty = workingList.isEmpty(),
                        )
                    ) {
                        RssSubscribeEmptySlot.ERROR -> RssErrorState(
                            message = errorMessage.orEmpty(),
                            onRetry = { retryKey++ },
                            modifier = Modifier.fillMaxWidth(),
                        )

                        RssSubscribeEmptySlot.OFFLINE -> InkEmptyState(
                            // 离线文案复用 InkEmptyState 既有 offline 档回落字面量，不新造 string key；
                            // 重试复用既有 retryKey 自增，触发源流重拉。
                            message = "",
                            offline = true,
                            actionLabel = stringResource(R.string.retry),
                            onAction = { retryKey++ },
                            modifier = Modifier.fillMaxWidth(),
                        )

                        RssSubscribeEmptySlot.QUERY_EMPTY -> InkEmptyState(
                            message = "未找到匹配订阅源",
                            actionLabel = stringResource(R.string.setting),
                            onAction = ::openManage,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        RssSubscribeEmptySlot.ALL_EMPTY -> InkEmptyState(
                            message = "暂无订阅源",
                            actionLabel = stringResource(R.string.setting),
                            onAction = ::openManage,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        RssSubscribeEmptySlot.CONTENT -> Unit
                    }

                    else -> LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = rssGap, vertical = rssGap),
                        verticalArrangement = Arrangement.spacedBy(rssGap),
                    ) {
                        items(workingList, key = { it.sourceUrl }) { source ->
                            SubscribeRow(
                                source = source,
                                dragging = draggingKey == source.sourceUrl,
                                onOpen = { callBack.openRss(source) },
                                onLongClick = { actionTarget = source },
                                onToggleEnable = { enabled -> toggleEnable(source, enabled) },
                                rowBounds = rowBounds,
                                onDragStart = { startDrag(source) },
                                onDragMove = ::moveDragTo,
                                onDragEnd = ::endDrag,
                                onDragCancel = ::cancelDrag,
                            )
                        }
                    }
                }
            }
        }
    }

    // 条目动作半屏：等价旧长按 popupActionMenu 五项；登录项仅在 loginUrl 非空时出现。
    actionTarget?.let { source ->
        InkBottomSheet(
            visible = true,
            onDismiss = { actionTarget = null },
            title = source.sourceName.ifBlank { source.sourceUrl },
        ) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                SheetAction(
                    label = stringResource(R.string.edit),
                    onClick = { actionTarget = null; callBack.edit(source) },
                )
                SheetAction(
                    label = stringResource(R.string.to_top),
                    onClick = { actionTarget = null; callBack.toTop(source) },
                )
                if (!source.loginUrl.isNullOrBlank()) {
                    SheetAction(
                        label = stringResource(R.string.login),
                        onClick = { actionTarget = null; callBack.login(source) },
                    )
                }
                SheetAction(
                    label = stringResource(R.string.disable_source),
                    onClick = { actionTarget = null; callBack.disable(source) },
                )
                SheetAction(
                    label = stringResource(R.string.delete),
                    danger = true,
                    onClick = { actionTarget = null; callBack.del(source) },
                )
            }
        }
    }
}

/** 搜索框：绢帛磨砂圆角，单行动词；输入即回流过滤，等价旧 SearchView.onQueryTextChange。 */
@Composable
private fun SubscribeSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
) {
    BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        textStyle = TextStyle(
            fontFamily = rssSerifFamily,
            fontSize = rssBodySize,
            color = rssInk,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = rssGap, vertical = 8.dp)
            .clip(RoundedCornerShape(rssCardRadius))
            .background(rssSurface)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        decorationBox = { inner ->
            if (query.isEmpty()) {
                BasicText(
                    text = stringResource(R.string.rss),
                    style = TextStyle(
                        fontFamily = rssSerifFamily,
                        fontSize = rssBodySize,
                        color = rssTertiary,
                    ),
                )
            }
            inner()
        },
    )
}

/** 分组横滑条：点分组把 `group:<名>` 回写搜索框；「全部」清空过滤。等价旧 menu_group 子菜单。 */
@Composable
private fun GroupChips(
    groups: List<String>,
    currentQuery: String,
    onSelectGroup: (String) -> Unit,
    onClear: () -> Unit,
) {
    if (groups.isEmpty()) return
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Spacer(Modifier.width(rssGap))
        Chip(
            label = stringResource(R.string.group),
            selected = currentQuery.isBlank(),
            onClick = onClear,
        )
        groups.forEach { group ->
            Chip(
                label = group,
                selected = currentQuery == "group:$group",
                onClick = { onSelectGroup(group) },
            )
        }
        Spacer(Modifier.width(rssGap))
    }
}

/** 分组窄标签：未选石青字 / 绢帛面；选中暖金 12% 淡底 + 暖金字；无 Material ripple。 */
@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(rssTagRadius))
            .background(if (selected) rssGold.copy(alpha = 0.12f) else rssSurface)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                fontFamily = rssBodyFamily,
                fontSize = rssCaptionSize,
                color = if (selected) rssGold else ComponentTokens.stoneBlue,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 规则订阅入口卡：旧碎片首行 header 条（点击拉起 RuleSubActivity）的 Compose 承接。 */
@Composable
private fun RuleSubEntryCard(onClick: () -> Unit) {
    InkCard(
        title = stringResource(R.string.rule_subscription),
        subtitle = "从规则源批量订阅 RSS / 书源 / 替换规则",
        variant = InkCardVariant.GLASS,
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = rssGap, vertical = 4.dp),
    )
}

/**
 * 离线轻提示条：本地已有缓存订阅源时叠在列表顶部，只提示不遮挡、不拦截条目手势。
 * 文案与 [InkEmptyState] offline 档回落字面量同源（「当前离线，展示缓存内容」），
 * 不新造 string key；条身不挂 clickable / combinedClickable，行点击与长按入口照常可用。
 */
private const val RssOfflineCacheGuide: String = "当前离线，展示缓存内容"

@Composable
private fun RssOfflineCacheBanner(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = rssGap, vertical = 4.dp)
            .clip(RoundedCornerShape(rssCardRadius))
            .background(rssSurface)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .size(4.dp)
                .clip(RoundedCornerShape(50))
                .background(ComponentTokens.brandCopper),
        )
        BasicText(
            text = RssOfflineCacheGuide,
            style = TextStyle(
                fontFamily = rssSerifFamily,
                fontSize = rssCaptionSize,
                color = rssTertiary,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 订阅源条目卡：绢帛磨砂面 + 暖金描边；名前置古铜小点标注「已有更新」。
 * 按压金辉泛色走既有 120ms 微过渡回落，不压尺寸、不挂 Material ripple；长按出动作半屏。
 */
@Composable
private fun SubscribeRow(
    source: RssSource,
    dragging: Boolean,
    onOpen: () -> Unit,
    onLongClick: () -> Unit,
    onToggleEnable: (Boolean) -> Unit,
    rowBounds: MutableMap<String, Rect>,
    onDragStart: () -> Unit,
    onDragMove: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
) {
    var rowCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    fun rootPositionOf(change: PointerInputChange): Offset =
        rowCoordinates?.localToRoot(change.position) ?: change.position

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    // 按压泛色：金辉 16% 覆盖，120ms 既有微过渡回落；不压尺寸（对齐文章卡片口径，避免多行文字抖动）。
    val overlayAlpha by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = InkMotion.pressFadeTween(),
        label = "rss-subscribe-press",
    )

    val cardShape = RoundedCornerShape(rssCardRadius)
    val meta = listOfNotNull(
        source.sourceGroup?.takeIf { it.isNotBlank() },
        source.sourceComment?.takeIf { it.isNotBlank() },
    ).joinToString(" · ").ifBlank { source.sourceUrl }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned {
                rowCoordinates = it
                rowBounds[source.sourceUrl] = it.boundsInRoot()
            }
            .clip(cardShape)
            .background(rssSurface)
            // 旧 goldStroke=品牌金 45% 描边；组件库无独立描金槽，按已验收 InkBottomSheet 口径由 brandGold 派生 45% 透
            .border(ComponentTokens.borderWidth, ComponentTokens.brandGold.copy(alpha = 0.45f), cardShape)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onOpen,
                onLongClick = onLongClick,
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        if (overlayAlpha > 0f) {
            Box(
                Modifier.matchParentSize()
                    // 旧 goldGlow=暖金按压辉光；组件库对应槽 colorGlow，保留「槽位自带 alpha × 按压透明度」旧叠加结构，不改泛色语义
                    .background(ComponentTokens.colorGlow.copy(alpha = ComponentTokens.colorGlow.alpha * overlayAlpha)),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(2.dp).height(34.dp).background(rssGold))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (source.lastUpdateTime > 0L) {
                        Box(
                            Modifier
                                .size(4.dp)
                                .clip(RoundedCornerShape(50))
                                .background(ComponentTokens.brandCopper),
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    BasicText(
                        text = source.sourceName.ifBlank { source.sourceUrl },
                        style = TextStyle(
                            fontFamily = rssSerifFamily,
                            fontSize = rssItemTitleSize,
                            color = rssInk,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (meta.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    BasicText(
                        text = meta,
                        style = TextStyle(
                            fontFamily = rssBodyFamily,
                            fontSize = rssCaptionSize,
                            color = rssTertiary,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(4.dp))
                BasicText(
                    text = formatUpdateTime(source.lastUpdateTime),
                    style = TextStyle(
                        fontFamily = rssBodyFamily,
                        fontSize = rssCaptionSize,
                        color = rssTertiary,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            InkSwitch(checked = source.enabled, onToggle = onToggleEnable)
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .pointerInput(source.sourceUrl) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { onDragStart() },
                            onDragEnd = onDragEnd,
                            onDragCancel = onDragCancel,
                            onDrag = { change, _ -> onDragMove(rootPositionOf(change)) },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = "≡",
                    style = TextStyle(
                        fontFamily = rssBodyFamily,
                        fontSize = rssBodySize,
                        color = if (dragging) rssGold else rssSecondary,
                    ),
                )
            }
        }
    }
}

/** 半屏动作行：描边圆角，危险动作着朱砂。 */
@Composable
private fun SheetAction(
    label: String,
    onClick: () -> Unit,
    danger: Boolean = false,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(rssCardRadius))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                fontFamily = rssSerifFamily,
                fontSize = rssBodySize,
                color = if (danger) rssCinnabar else rssInk,
            ),
        )
    }
}

// ── 纯函数：拖拽命中 / 移位，零 Android 框架依赖，可单测 ──

private fun keyAtPoint(bounds: Map<String, Rect>, point: Offset): String? {
    bounds.entries.firstOrNull { (_, rect) ->
        point.x >= rect.left && point.x < rect.right &&
            point.y >= rect.top && point.y < rect.bottom
    }?.key?.let { return it }
    if (bounds.isEmpty()) return null
    return if (point.y < bounds.minOf { it.value.top }) {
        bounds.minByOrNull { it.value.top }!!.key
    } else {
        bounds.maxByOrNull { it.value.bottom }!!.key
    }
}

private fun moveItemByKey(list: MutableList<RssSource>, fromKey: String, toKey: String) {
    val from = list.indexOfFirst { it.sourceUrl == fromKey }
    val to = list.indexOfFirst { it.sourceUrl == toKey }
    if (from < 0 || to < 0 || from == to) return
    val item = list.removeAt(from)
    list.add(to, item)
}

// ── JS 解析：口径逐条移植旧 RssViewModel（单 URL 源 / 起始 HTML） ──

private suspend fun resolveSingleUrl(source: RssSource): String? {
    var sortUrl = source.sortUrl
    if (!sortUrl.isNullOrBlank()) {
        if (sortUrl.startsWith("<js>", false) || sortUrl.startsWith("@js:", false)) {
            val jsStr = if (sortUrl.startsWith("@")) {
                sortUrl.substring(4)
            } else {
                sortUrl.substring(4, sortUrl.lastIndexOf("<"))
            }
            val result = runScriptWithContext { source.evalJS(jsStr)?.toString() }
            if (!result.isNullOrBlank()) sortUrl = result
        }
        if (sortUrl.contains("::")) return sortUrl.split("::")[1]
        return sortUrl
    }
    return source.sourceUrl
}

private suspend fun resolveStartHtml(source: RssSource): String? {
    val startHtml = source.startHtml ?: return null
    return when {
        startHtml.startsWith("@js:") ->
            runScriptWithContext { source.evalJS(startHtml.substring(4)).toString() }
        startHtml.startsWith("<js>") ->
            runScriptWithContext { source.evalJS(startHtml.substring(4, startHtml.lastIndexOf("<"))).toString() }
        else -> startHtml
    }
}

/**
 * 旧 `RssAdapter.CallBack` 在 Compose 订阅屏的宿主桥（R42 接线）。
 *
 * 六个条目动作逐条转发到本屏既有真实实现；契约与旧 `RssFragment` 一一对应，
 * 不新增 DAO 方法、不复制状态真值。适配器本体由测试钉住保留，回调在宿主侧承接：
 * 打开源 / 置顶 / 编辑 / 登录 / 停用 / 删除，落点见交付回执 `docs/研究/接线/接线-R42.md`。
 */
private class RssSubscriptionCallBack(
    private val onOpen: (RssSource) -> Unit,
    private val onTop: (RssSource) -> Unit,
    private val onEdit: (RssSource) -> Unit,
    private val onLogin: (RssSource) -> Unit,
    private val onDisable: (RssSource) -> Unit,
    private val onDelete: (RssSource) -> Unit,
) : RssAdapter.CallBack {
    override fun openRss(rssSource: RssSource) = onOpen(rssSource)
    override fun edit(rssSource: RssSource) = onEdit(rssSource)
    override fun toTop(rssSource: RssSource) = onTop(rssSource)
    override fun login(rssSource: RssSource) = onLogin(rssSource)
    override fun disable(rssSource: RssSource) = onDisable(rssSource)
    override fun del(rssSource: RssSource) = onDelete(rssSource)
}
