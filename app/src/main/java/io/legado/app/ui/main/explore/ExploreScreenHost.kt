package io.legado.app.ui.main.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.BackHandler
import io.legado.app.constant.AppLog
import io.legado.app.help.bubble.NotebookStore
import io.legado.app.ui.components.InkHalfSheet
import io.legado.app.ui.notebook.NotebookReviewActivity
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.book.read.ink.InkSpec
import io.legado.app.ui.map.replay.ReplayActivity
import io.legado.app.ui.rss.subscribe.RssSubscribeScreen
import io.legado.app.utils.startActivity
import io.legado.app.utils.startActivityForBook
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 发现页壳宿主：三态真实驱动，回调接回既有页面。
 *
 * 为什么放这里：[ShellPageSlot] 只负责把槽位挂进来；加载编排、线程切换、典籍打开兜底、
 * 专题半屏详情都在本壳收口，页面自绘屏 [InkExploreScreen] 不另持有数据层引用。
 *
 * 状态口径：
 *  - 首屏 Loading；装配成功且三组全空 → Empty；装配抛错 → Error（带原始消息与重试）；
 *  - 重试重新走 [ExploreDataSource.loadContent]，不缓存上一次坏状态；
 *  - 低档位判定复用 [InkSpec.isLowSpec]，不自造第二套低端启发式。
 *
 * 行级跳转收口：书籍 / 分组 / 检索 / 内容库回调由壳槽 [ShellPageSlot] 经 [ExploreNavigation]
 * 收口；本壳不内联这些入口的 Intent，只把回调透传给页面屏。
 */
@Composable
fun ExploreScreenHost(
    modifier: Modifier = Modifier,
    lowSpec: Boolean = InkSpec.isLowSpec(),
    reduceMotion: Boolean = false,
    onOpenBook: (String) -> Unit = {},
    onOpenGroup: () -> Unit = {},
    onSearch: () -> Unit = {},
    onOpenLibrary: (ContentLibraryEntry) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<ExploreLoadState>(ExploreLoadState.Loading) }
    /** 就地半屏详情当前展开的专题；无独立专题页时由本壳兜底，点击必有反应。 */
    var topicDetail by remember { mutableStateOf<AllusionTopic?>(null) }
    /** RSS 订阅主界面覆盖层在场标记；壳内二级页，不压返回栈、不拉起独立 Activity。 */
    var showRss by remember { mutableStateOf(false) }
    /** 生字本待复习数；null = 读取失败（卡片渲染待接线空态，不把查不到写成 0）。 */
    var notebookCount by remember { mutableStateOf<Int?>(null) }

    /** 内容库条目收口：RSS 订阅目标在宿主组合层弹起覆盖层；其余交 [ExploreNavigation]。 */
    fun handleLibraryEntry(entry: ContentLibraryEntry) {
        if (entry.target is ExploreTarget.RssSubscription) {
            showRss = true
        } else {
            onOpenLibrary(entry)
        }
    }

    fun reload() {
        state = ExploreLoadState.Loading
        scope.launch(Dispatchers.IO) {
            val result = runCatching { ExploreDataSource.loadContent() }
            withContext(Dispatchers.Main) {
                result.onSuccess { raw ->
                    // 内容库六条目（订阅 / 字典 / 地名 / 人物 / 典故 / 名物）由静态目录装配，挂进本屏状态，
                    // 页面屏渲染真列表并回 [onOpenLibrary] 收口跳转。
                    val content = raw.copy(libraryEntries = exploreLibraryEntries())
                    state = if (content.battles.isEmpty() &&
                        content.classics.isEmpty() &&
                        content.topics.isEmpty()
                    ) {
                        ExploreLoadState.Empty
                    } else {
                        content
                    }
                }.onFailure {
                    AppLog.put("发现页装配失败", it)
                    state = ExploreLoadState.Error(it.message ?: "数据加载失败")
                }
            }
        }
    }

    LaunchedEffect(Unit) { reload() }

    // 生字本待复习计数：IO 侧读本地表，失败回落 null（不显 0）；入口点击跳复习列表页。
    LaunchedEffect(Unit) {
        scope.launch(Dispatchers.IO) {
            val count = runCatching { NotebookStore.pendingCount(NotebookStore.list(context)) }
                .getOrNull()
            withContext(Dispatchers.Main) { notebookCount = count }
        }
    }

    Box(modifier) {
        InkExploreScreen(
            state = state,
            lowSpec = lowSpec,
            reduceMotion = reduceMotion,
            onRetry = ::reload,
            onOpenBook = onOpenBook,
            onOpenGroup = onOpenGroup,
            onSearchClick = onSearch,
            onOpenLibrary = { handleLibraryEntry(it) },
            notebookCount = notebookCount,
            onNotebookClick = {
                // 生字本 → 复习列表页；启动失败记日志并给可读提示，不留死卡。
                runCatching { context.startActivity<NotebookReviewActivity>() }
                    .onFailure {
                        AppLog.put("生字本复习页启动失败", it)
                        context.toastOnUi("复习页暂时打不开，稍后再试")
                    }
            },
            onBattleClick = {
                // 战役 → 推演页；ReplayActivity 固定挂种子战役回放链，启动失败弹可读提示。
                runCatching { context.startActivity<ReplayActivity>() }
                    .onFailure {
                        AppLog.put("推演页启动失败", it)
                        context.toastOnUi("推演页暂时打不开，稍后再试")
                    }
            },
            onClassicClick = { classic ->
                // 典籍 → 现有书打开链路；架上没有就先铺资产导入，失败给可读提示，不静默落空。
                scope.launch(Dispatchers.IO) {
                    val book = runCatching { ExploreDataSource.resolveClassicBook(classic) }
                        .onFailure { AppLog.put("典籍《${classic.title}》解析失败", it) }
                        .getOrNull()
                    if (book == null) {
                        withContext(Dispatchers.Main) {
                            context.toastOnUi("典籍《${classic.title}》暂时打不开，稍后再试")
                        }
                    } else {
                        withContext(Dispatchers.Main) { context.startActivityForBook(book) }
                    }
                }
            },
            onTopicClick = { topic -> topicDetail = topic },
            onTagClick = { tag ->
                // D21 六标签卡只做跳转入口（索引:223）：五张接既有 Activity；名物卡回内容库条目
                // （ArtifactDetailActivity 目录模式），由 [onOpenLibrary] 统一收口。
                when (tag) {
                    ExploreTag.Map -> runCatching {
                        context.startActivity(android.content.Intent(context, io.legado.app.ui.main.PlaceMapActivity::class.java))
                    }.onFailure { AppLog.put("发现页地图入口失败", it); context.toastOnUi("这个入口暂时打不开，稍后再试") }
                    ExploreTag.World -> runCatching {
                        context.startActivity(android.content.Intent(context, io.legado.app.ui.map.globe.host.GlobeActivity::class.java))
                    }.onFailure { AppLog.put("发现页地球仪入口失败", it); context.toastOnUi("这个入口暂时打不开，稍后再试") }
                    ExploreTag.Marx -> runCatching {
                        context.startActivity(android.content.Intent(context, io.legado.app.ui.tool.marx.MarxActivity::class.java))
                    }.onFailure { AppLog.put("发现页马克思入口失败", it); context.toastOnUi("这个入口暂时打不开，稍后再试") }
                    ExploreTag.Cpc -> runCatching {
                        context.startActivity(android.content.Intent(context, io.legado.app.ui.tool.cpc.CpcActivity::class.java))
                    }.onFailure { AppLog.put("发现页党史入口失败", it); context.toastOnUi("这个入口暂时打不开，稍后再试") }
                    ExploreTag.Battle -> runCatching {
                        context.startActivity(android.content.Intent(context, ReplayActivity::class.java))
                    }.onFailure { AppLog.put("发现页战役入口失败", it); context.toastOnUi("这个入口暂时打不开，稍后再试") }
                    ExploreTag.Artifact -> exploreLibraryEntries().firstOrNull { it.key == "artifact" }
                        ?.let { handleLibraryEntry(it) }
                }
            },
        )

        topicDetail?.let { detail ->
            TopicDetailSheet(topic = detail, onDismiss = { topicDetail = null })
        }

        // RSS 订阅主界面：壳内二级覆盖层；在场时返回键先收覆盖层，不把发现槽压进返回栈。
        if (showRss) {
            BackHandler { showRss = false }
            RssSubscribeScreen(onBack = { showRss = false })
        }
    }
}

/**
 * 专题半屏详情兜底：当前没有独立专题页，点击后就地弹出本屏，展示标题、条数与预览典故。
 * 遮罩点击 / 面板外区域收起；面板内不抢返回键，随宿主返回一并关闭。
 */
@Composable
private fun TopicDetailSheet(
    topic: AllusionTopic,
    onDismiss: () -> Unit,
) {
    // 详情收口统一半屏 [InkHalfSheet]：遮罩 / 金杠 / 60% 限高 / 弹簧关闭由组件单源承担，
    // 本屏不再自造 scrim + 面板壳；标题与条数 / 预览 / 兜底脚注原样落内容槽。
    InkHalfSheet(
        visible = true,
        onDismiss = onDismiss,
        title = topic.title.ifBlank { "未命名专题" },
        content = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.weight(1f))
                    BasicText(
                        text = if (topic.allusionCount > 0) "${topic.allusionCount} 则" else "待校",
                        style = androidx.compose.ui.text.TextStyle(
                            fontFamily = InkFonts.composeFamily,
                            fontSize = 11.sp,
                            color = InkExploreTokens.BrandCopper,
                        ),
                    )
                }
                val preview = topic.preview
                if (preview.isEmpty()) {
                    BasicText(
                        text = "条目正在汇编，更多内容将随数据包更新。",
                        style = androidx.compose.ui.text.TextStyle(
                            fontFamily = InkFonts.composeFamily,
                            fontSize = 12.sp,
                            color = InkExploreTokens.TextTertiary,
                        ),
                    )
                } else {
                    preview.forEach { word ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier
                                    .width(3.dp)
                                    .height(12.dp)
                                    .background(InkExploreTokens.TextAccent),
                            )
                            Spacer(Modifier.width(8.dp))
                            BasicText(
                                text = word,
                                style = androidx.compose.ui.text.TextStyle(
                                    fontFamily = InkFonts.composeFamily,
                                    fontSize = 13.sp,
                                    color = InkExploreTokens.TextSecondary,
                                ),
                            )
                        }
                    }
                }
                BasicText(
                    text = "该专题目录随数据包逐步扩充，点击遮罩或返回即可关闭。",
                    style = androidx.compose.ui.text.TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = 10.sp,
                        color = InkExploreTokens.TextTertiary,
                    ),
                )
            }
        },
    )
}
