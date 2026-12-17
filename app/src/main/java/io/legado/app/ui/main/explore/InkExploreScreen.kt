package io.legado.app.ui.main.explore

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.card.CardTokens
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.motion.InkMotion
import io.legado.app.ui.components.rememberSpringEnter
import io.legado.app.ui.components.springEnter
import io.legado.app.ui2.emptystate.EmptyStateVariants
import io.legado.app.ui2.emptystate.EmptyVariant
import io.legado.app.ui2.skin.compose.LocalSkin
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 落文 · 发现页（D21 手卷）
 *
 * 形态口径来自 `docs/落文-模块契约索引.md:216`：「纯横向手卷（无限右划）：今日一瞥/战役沙盘/
 * 典籍/专题/最近更新 + 地图/世界/马克思/党史/名物/战役标签卡片；骨架屏灰块 + 暖金斜向光带
 * 1.5s 扫过，数据到错开 60ms 淡入」。故本屏**只有横轴**：整页纵向滚动已移除，每一「列」是一个
 * 区，列内卡片纵向排列，列与列之间靠右划推进。
 *
 * 为什么骨架与错开淡入写在本屏而不是卡片里：规格管的是整页节奏（1500ms 扫过 / 60ms 错开），
 * 卡片只管自己五态的静态外观；节奏放页面层，才不会每张卡各跑一套时间轴。
 *
 * @param state    整页加载态（加载 / 内容 / 空 / 错误 / 离线）
 * @param lowSpec  低端机兜底：光带与错开淡入整体停用（只砍动效，不砍内容）
 */
@Composable
fun InkExploreScreen(
    state: ExploreLoadState,
    modifier: Modifier = Modifier,
    lowSpec: Boolean = false,
    onBattleClick: (BattleFeatured) -> Unit = {},
    onClassicClick: (ClassicBook) -> Unit = {},
    onTopicClick: (AllusionTopic) -> Unit = {},
    onRetry: () -> Unit = {},
    onSearchClick: (() -> Unit)? = null,
    onTagClick: (ExploreTag) -> Unit = {},
    onOpenBook: (String) -> Unit = {},
    onOpenGroup: () -> Unit = {},
    onOpenLibrary: (ContentLibraryEntry) -> Unit = {},
    heroDrafts: List<io.legado.app.ui.main.discover.HeroCardDraft> = emptyList(),
    onHeroClick: (io.legado.app.ui.card.HeroKind) -> Unit = {},
    /** 生字本待复习数：null 表示数据源未接线（渲染空态卡），>=0 渲染真实计数，不伪造。 */
    notebookCount: Int? = null,
    /** 最近更新条目：空列表表示无源，页面渲染空态卡而不是隐藏整列。 */
    updates: List<UpdateItemSource> = emptyList(),
    /** 生字本入口点击：挂点未接线时传 null，卡片仍有按压态但不做事。 */
    onNotebookClick: (() -> Unit)? = null,
) {
    val palette = LocalSkin.current.palette
    // 页面入场弹簧：复用仓内既有 rememberSpringEnter 先例（与我的 / 搜索页同口径），
    // 透明度 + 微缩放 + 上浮位移全由弹簧进度派生，不另造动效体系。
    val enter = rememberSpringEnter(visible = true)
    // 手卷的滑动位置提到页面层持有：`ContentRoll` 只在 Content 分支里存在，状态切换
    // （Loading↔Content、Error→Content）时它会离开组合，`rememberLazyListState` 跟着丢，
    // 用户滑到第 6 列「最近更新」再点一次重试，就被送回第 1 列——这不是"重新加载"的证据，
    // 是"我刚才看到的东西没了"的错觉。放这一层，位置跨状态存活。
    val rollState = rememberLazyListState()
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(palette.paperBase))
            .springEnter(enter),
    ) {
        // 过渡按「相位」而不是按 state 实例做目标是关键：state 是 data class 风格的 Content，
        // 每次刷新成功都是一个新实例，若直接把 state 当 crossfade 目标，内容→内容的刷新也会播 350ms 淡入，
        // 而 fade 期间**新旧两棵子树同时存在**——两条 LazyRow 共用一个 rollState 会互相覆盖测量结果，
        // 表现是滑到一半自己弹回或跳到别的列。按相位切，同相位永不进 crossfade，任一时刻只有一条手卷。
        Crossfade(
            targetState = state.phase(),
            // 相位切换走 spring 物理：面板/进出档收口到 InkMotion.sheetSpring（0.72 阻尼 / 320 刚度，与原 panelSpring 同值），不用固定时长补间。
            animationSpec = InkMotion.sheetSpring(),
            label = "exploreStateCrossfade"
        ) { phase ->
            when (phase) {
                ExplorePhase.Loading -> LoadingRoll(lowSpec)

                ExplorePhase.Content -> {
                    // 过渡尾巴上旧相位已经过期：给一帧纸面，不给崩溃。
                    val content = state as? ExploreLoadState.Content
                    if (content == null) {
                        Box(Modifier.fillMaxSize().background(Color(palette.paperBase)))
                    } else if (content.battles.isEmpty() &&
                        content.classics.isEmpty() &&
                        content.topics.isEmpty()
                    ) {
                        EmptyStateVariants(EmptyVariant.FirstRun, onAction = onRetry)
                    } else {
                        ContentRoll(
                            state = content,
                            listState = rollState,
                            lowSpec = lowSpec,
                            onBattleClick = onBattleClick,
                            onClassicClick = onClassicClick,
                            onTopicClick = onTopicClick,
                            onSearchClick = onSearchClick,
                            onTagClick = onTagClick,
                            onOpenBook = onOpenBook,
                            onOpenGroup = onOpenGroup,
                            onOpenLibrary = onOpenLibrary,
                            heroDrafts = heroDrafts,
                            onHeroClick = onHeroClick,
                            notebookCount = notebookCount,
                            updates = updates,
                            onNotebookClick = onNotebookClick,
                        )
                    }
                }

                ExplorePhase.Empty -> EmptyStateVariants(
                    EmptyVariant.FirstRun,
                    onAction = onRetry,
                )

                ExplorePhase.Error -> EmptyStateVariants(
                    variant = EmptyVariant.Unavailable,
                    description = (state as? ExploreLoadState.Error)?.message?.ifEmpty { "数据暂时取不到，可重试一次" }
                        ?: "数据暂时取不到，可重试一次",
                    onAction = onRetry,
                )

                ExplorePhase.Offline -> EmptyStateVariants(
                    variant = EmptyVariant.Unavailable,
                    description = "已为你保留本地典藏，联网后更新专题与典故",
                    onAction = onRetry,
                )
            }
        }
    }
}

/**
 * 手卷相位：crossfade 的过渡单位。
 *
 * 为什么需要它：`ExploreLoadState.Content` 每刷新一次就是新实例，直接拿 state 当 crossfade 目标，
 * 一次成功刷新也会播 350ms 淡入；而 fade 期间新旧两棵子树并存，两条 `LazyRow` 共用一个
 * `LazyListState` 会互相覆盖测量结果。按相位切，同相位内换数据只重组、不淡入，也不会有第二条手卷。
 */
private enum class ExplorePhase { Loading, Content, Empty, Error, Offline }

private fun ExploreLoadState.phase(): ExplorePhase = when (this) {
    ExploreLoadState.Loading -> ExplorePhase.Loading
    is ExploreLoadState.Content -> ExplorePhase.Content
    ExploreLoadState.Empty -> ExplorePhase.Empty
    is ExploreLoadState.Error -> ExplorePhase.Error
    ExploreLoadState.Offline -> ExplorePhase.Offline
}

/** 手卷标签卡种类（D21 六卡）；用枚举而非字符串，避免调用方拼错变成死键。 */
enum class ExploreTag { Map, World, Marx, Cpc, Artifact, Battle }

/**
 * 内容手卷：横轴滚动，列内纵向。
 *
 * 每列宽度按字号缩放、上限 336dp，右划可一直推到最后一列；列内纵向可滚，但列内不再放
 * 第二个「横向」滚动容器——同向嵌套会互抢手势（战役列原来是横条，已改直排）。
 */
@Composable
private fun ContentRoll(
    state: ExploreLoadState.Content,
    listState: LazyListState,
    lowSpec: Boolean,
    onBattleClick: (BattleFeatured) -> Unit,
    onClassicClick: (ClassicBook) -> Unit,
    onTopicClick: (AllusionTopic) -> Unit,
    onSearchClick: (() -> Unit)?,
    onTagClick: (ExploreTag) -> Unit,
    onOpenBook: (String) -> Unit,
    onOpenGroup: () -> Unit,
    onOpenLibrary: (ContentLibraryEntry) -> Unit,
    heroDrafts: List<io.legado.app.ui.main.discover.HeroCardDraft>,
    onHeroClick: (io.legado.app.ui.card.HeroKind) -> Unit,
    notebookCount: Int?,
    updates: List<UpdateItemSource> = emptyList(),
    onNotebookClick: (() -> Unit)? = null,
) {
    val palette = LocalSkin.current.palette
    // 横向手卷用 LazyRow + 吸附：松手后停在列边界，不会半列卡在屏幕中间；
    // 吸附参数复用 Compose 官方 SnapFlingBehavior（与本包战役横条同一套），不另写弹簧常数。
    // listState 由调用方持有（跨 Loading/Content 保位），这里只派生吸附行为。
    val snap = rememberSnapFlingBehavior(lazyListState = listState)
    // 字号 200% 时列宽跟着长：竖排两字按 22sp 放大后需要 88dp 以上，死守 76dp 会把第二个字裁掉。
    // 上限 336dp 是「一屏至少容一列」的物理下限（360dp 屏减掉双侧气口与一档列距），
    // 再宽就会变成「一列都看不全」，比字被裁更糟。
    val typeScale = LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    fun Dp.fitted(): Dp = (this * typeScale).coerceAtMost(336.dp)
    Box(Modifier.fillMaxSize()) {
    LazyRow(
        modifier = Modifier
            .fillMaxSize()
            // 底色自己铺一层：拖到尽头时系统 overscroll 拉伸露出的是这一层纸色，
            // 不是窗口白底——否则「到头」会被误读成「内容没了」。
            .background(Color(palette.paperBase))
            .padding(vertical = 18.dp),
        state = listState,
        flingBehavior = snap,
        // 首尾各留一个 PagePadding：第一列不贴边、末列不顶格；
        // 同时吸附停位以内容区左缘为基准，首列能准确停到气口内侧。
        contentPadding = PaddingValues(horizontal = ComponentTokens.spaceXl),
        horizontalArrangement = Arrangement.spacedBy(CardTokens.cardGap),
    ) {
        // 每列必须带 key。马恩党史列是条件列（`heroDrafts` 空时不发），刷新后它一出现/一消失，
        // 后面所有列的位置就整体挪一格；LazyRow 默认按序号复用组合与 saved state，
        // 用户正停在「最近更新」列时，滚动位置和按压态会串到相邻列上——看起来就是"我滑到的那列自己跳了"。
        item(key = "col_title") { TitleColumn(index = 0, lowSpec = lowSpec, width = 76.dp.fitted(), onSearchClick = onSearchClick) }
        item(key = "col_glance") {
            RollColumn(index = 1, lowSpec = lowSpec, width = 188.dp.fitted()) {
                GlanceColumn(state = state)
            }
        }
        item(key = "col_battle") {
            RollColumn(index = 2, lowSpec = lowSpec, width = 286.dp.fitted()) {
                BattleSection(battles = state.battles, onBattleClick = onBattleClick)
            }
        }
        item(key = "col_classic") {
            RollColumn(index = 3, lowSpec = lowSpec, width = 292.dp.fitted()) {
                ClassicSection(classics = state.classics, onClassicClick = onClassicClick)
            }
        }
        item(key = "col_topic") {
            RollColumn(index = 4, lowSpec = lowSpec, width = 300.dp.fitted()) {
                TopicSection(
                    topics = state.topics,
                    lowSpec = lowSpec,
                    onTopicClick = onTopicClick,
                )
            }
        }
        item(key = "col_library") {
            RollColumn(index = 5, lowSpec = lowSpec, width = 260.dp.fitted()) {
                LibraryColumn(entries = state.libraryEntries, onOpenLibrary = onOpenLibrary)
            }
        }
        if (heroDrafts.isNotEmpty()) {
            item(key = "col_hero") {
                RollColumn(index = 6, lowSpec = lowSpec, width = 300.dp.fitted()) {
                    HeroColumn(heroDrafts = heroDrafts, onHeroClick = onHeroClick)
                }
            }
        }
        item(key = "col_updates") {
            RollColumn(index = 6, lowSpec = lowSpec, width = 220.dp.fitted()) {
                UpdatesColumn(updates = updates)
            }
        }
        item(key = "col_notebook") {
            RollColumn(index = 7, lowSpec = lowSpec, width = 180.dp.fitted()) {
                NotebookColumn(entryCount = notebookCount, onClick = onNotebookClick)
            }
        }
        item(key = "col_tags") {
            RollColumn(index = 8, lowSpec = lowSpec, width = 260.dp.fitted()) {
                TagColumn(onTagClick = onTagClick)
            }
        }
        // 末列气口由 LazyRow 的 contentPadding 统一给，不再叠一个 Spacer，
        // 免得末端留出 32dp 双倍空隙、吸附停位也算错。
    }
    // 右缘渐隐：还有列时给一道 28dp 纸色渐隐，读感是「右边还有」；
    // 滑到末列时 canScrollForward 变 false，渐隐自动消失，不会糊住最后一张卡。
    val canForward by remember { derivedStateOf { listState.canScrollForward } }
    if (canForward) {
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .width(28.dp)
                .fillMaxHeight()
                .background(
                    Brush.horizontalGradient(
                        listOf(Color.Transparent, Color(palette.paperBase))
                    )
                )
        )
    }
    }
}

/**
 * 单列外壳：固定宽度 + 错开淡入。
 *
 * 为什么错开 60ms：规格「数据到错开 60ms 淡入」——按列序号乘 60ms 作延迟，五列依次亮起，
 * 读感是「手卷展开」而不是「一屏突然出现」。低端机直接显示，不延迟。
 */
@Composable
private fun RollColumn(
    index: Int,
    lowSpec: Boolean,
    width: Dp,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(width)
            .fillMaxHeight()
            // 列内纵向可滚：卡片多到超出屏高时用户能看全，而不是被裁掉半张。
            // 与父级 LazyRow 是正交方向，Compose 按主导轴判定手势，横滑仍归手卷。
            .verticalScroll(rememberScrollState())
            .staggerIn(index = index, enabled = !lowSpec),
    ) {
        content()
    }
}

/** 左端标题列：「发现」竖排 + 日期 + 检索入口（原文-10:60 八字手卷口径里的定场列）。 */
@Composable
private fun TitleColumn(
    index: Int,
    lowSpec: Boolean,
    width: Dp = 76.dp,
    onSearchClick: (() -> Unit)?,
) {
    val palette = LocalSkin.current.palette
    // 日期戳跨天要自己翻：原来只在首次组合时取一次，用户挂着页面过零点，
    // 「今天」还停在昨天，比不显示更糟。每分钟对一次，只有跨天那一拍才真的变。
    var stamp by remember { mutableStateOf(todayStamp()) }
    LaunchedEffect(Unit) {
        while (true) {
            val now = System.currentTimeMillis()
            delay(60_000L - now % 60_000L)
            val next = todayStamp()
            if (next != stamp) stamp = next
        }
    }
    Column(
        modifier = Modifier
            .width(width)
            .fillMaxHeight()
            // 左气口由 LazyRow 的 contentPadding 给；这里再加一层会变成 32dp，
            // 竖排标题就被推到手卷的第一个可滚位之外，滑起来会「跳」一下。
            .staggerIn(index = index, enabled = !lowSpec),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .width(3.dp)
                .height(22.dp)
                .background(Color(palette.accent))
        )
        Spacer(Modifier.height(12.dp))
        // 竖排「发／现」是两个基本文本，读屏会念成「发 现」再补一句「斜杠」；合并成一个语义节点。
        Box(modifier = Modifier.semantics { contentDescription = "发现" }) {
        BasicText(
            text = "发\n现",
            style = TextStyle(
                fontFamily = InkFonts.composeTitleFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = CardTokens.text22,
                lineHeight = 28.sp,
                color = Color(palette.textPrimary),
            ),
        )
        }
        Spacer(Modifier.height(10.dp))
        // 读屏别念「12·10」这种点号格式，念成「12 月 10 日」；解析失败就退回原戳，不抛。
        Box(modifier = Modifier.semantics { contentDescription = spokenStamp(stamp) }) {
            BasicText(
                text = stamp,
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = CardTokens.text10,
                    color = Color(palette.textTertiary),
                ),
            )
        }
        if (onSearchClick != null) {
            val interaction = rememberInkCardInteraction()
            // 定场列的检索是纯文字入口，没有卡面可压暗；不给回执时用户点一下完全没反应，
            // 会以为这行「检索」只是标题。压暗同卡面一档（90ms / 0.88）。
            val dim = pressDimAlpha(interaction.pressed)
            Spacer(Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    // 热区 48×48：竖排两字只有 24dp 宽，直接点很难命中；撑到 48dp 是最小可点尺寸，
                    // 视觉不变（文字仍居中），只放大命中范围。
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .alpha(dim)
                    .semantics { contentDescription = "检索" }
                    // 先吃 padding 再挂点击：顺序反了热区就只剩 40dp，竖排字又小，很难命中。
                    .padding(4.dp)
                    .inkClickable(interaction, onSearchClick)
            ) {
                BasicText(
                    text = "检\n索",
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = CardTokens.text12,
                        lineHeight = 16.sp,
                        color = Color(palette.gold3),
                    ),
                )
            }
        }
    }
}

/**
 * 今日一瞥：只报真实计数（战役 / 典籍 / 专题三组），不写任何无法回源的「推荐语」。
 * 计数为 0 的组照样占一行，写「待汇编」，避免整列看起来像加载失败。
 */
@Composable
private fun GlanceColumn(state: ExploreLoadState.Content) {
    val palette = LocalSkin.current.palette
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .width(3.dp)
                    .height(16.dp)
                    .background(Color(palette.strokeHairline))
            )
            Spacer(Modifier.width(10.dp))
            BasicText(
                text = "今日一瞥",
                style = TextStyle(
                    fontFamily = InkFonts.composeTitleFamily,
                    fontSize = CardTokens.text14,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(palette.textPrimary),
                ),
            )
        }
        Spacer(Modifier.height(12.dp))
        GlanceRow(label = "战役", count = state.battles.size)
        GlanceRow(label = "典籍", count = state.classics.size)
        GlanceRow(label = "专题", count = state.topics.size)
        Spacer(Modifier.height(10.dp))
        BasicText(
            text = "策展随数据包更新",
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = CardTokens.text10,
                color = Color(palette.textTertiary),
            ),
        )
    }
}

@Composable
private fun GlanceRow(label: String, count: Int) {
    val palette = LocalSkin.current.palette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp)
            // 一行两个基本文本读屏会拆成「战役」「12」两句；合成「战役 12 条」更像人话。
            .semantics {
                contentDescription = if (count > 0) "$label $count 条" else "$label 待汇编"
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = CardTokens.text12,
                color = Color(palette.textSecondary),
            ),
        )
        Spacer(Modifier.weight(1f))
        BasicText(
            text = if (count > 0) "$count" else "待汇编",
            style = TextStyle(
                fontFamily = InkFonts.composeTitleFamily,
                fontSize = if (count > 0) CardTokens.text14 else CardTokens.text10,
                fontWeight = if (count > 0) FontWeight.SemiBold else FontWeight.Normal,
                color = if (count > 0) Color(palette.textPrimary) else Color(palette.textTertiary),
            ),
        )
    }
}

/**
 * 最近更新：本仓目前没有更新流数据源（无推送、无时间戳队列），按「空数据落空态卡」口径
 * 渲染一张可读空态，不留灰块死屏，也不编造三条假更新。
 */
@Composable
private fun UpdatesColumn(updates: List<UpdateItemSource> = emptyList()) {
    val palette = LocalSkin.current.palette
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .width(3.dp)
                    .height(16.dp)
                    .background(Color(palette.strokeHairline))
            )
            Spacer(Modifier.width(10.dp))
            BasicText(
                text = "最近更新",
                style = TextStyle(
                    fontFamily = InkFonts.composeTitleFamily,
                    fontSize = CardTokens.text14,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(palette.textPrimary),
                ),
            )
        }
        Spacer(Modifier.height(12.dp))
        // 有真源就逐条排，没有才落空态卡。空态卡里那句「更新流待接线」是给开发者看的，
        // 但也必须成立：用户看到的是「这里暂时没有更新」，不是「页面坏了」。
        if (updates.isEmpty()) {
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(CardTokens.cardRadius))
                .background(Color(palette.paperRaised))
                .padding(CardTokens.cardGap)
        ) {
            Column {
                Box(
                    Modifier
                        .width(14.dp)
                        .height(1.dp)
                        .background(Color(palette.gold1).copy(alpha = 0.5f))
                )
                Spacer(Modifier.height(8.dp))
                BasicText(
                    // 用户看到的不能是「待接线」这种工程话：他不需要知道是谁还没接线，
                    // 只需要知道「这里现在没有，以后会有」。原句留给账本，界面换人话。
                    text = "还没有更新",
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = CardTokens.text11,
                        color = Color(palette.textTertiary),
                    ),
                )
                Spacer(Modifier.height(6.dp))
                BasicText(
                    text = "读完一本书，这里会记一笔",
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = CardTokens.text10,
                        color = Color(palette.textTertiary),
                    ),
                )
            }
        }
        } else {
            updates.forEach { item ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 7.dp)
                ) {
                    BasicText(
                        text = item.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            fontFamily = InkFonts.composeFamily,
                            fontSize = CardTokens.text12,
                            color = Color(palette.textPrimary),
                        ),
                    )
                    Spacer(Modifier.height(3.dp))
                    BasicText(
                        text = "${item.bookName} · ${item.stamp}",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            fontFamily = InkFonts.composeFamily,
                            fontSize = CardTokens.text10,
                            color = Color(palette.textTertiary),
                        ),
                    )
                }
            }
        }
    }
}

/**
 * 生字本入口卡（原文-04:29「生字本 · N 字待复习」）。
 *
 * 数据源未接线时 [entryCount] 传 null：渲染「待接线」空态，**不写 0**——0 字与「查不到」是两件事，
 * 把查不到写成 0 会让用户以为生字本被清空了。接线后传真实计数，卡片直接出「N 字待复习」。
 * 字义/说文/用例与「已掌握」掌握位不在此伪造，归 D1 字典与生字本数据列。
 */
@Composable
private fun NotebookColumn(entryCount: Int?, onClick: (() -> Unit)? = null) {
    val palette = LocalSkin.current.palette
    val interaction = rememberInkCardInteraction()
    // 入口卡同样要有按压回执。真挂点未接时 Host 仍会给一句提示，所以这里不会出现「点了完全没动静」的死卡；
    // 但只有提示语、卡面零变化时，用户会先怀疑自己点偏，然后才看到提示——先给手感，再给文字。
    val dim = pressDimAlpha(interaction.pressed)
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .width(3.dp)
                    .height(16.dp)
                    .background(Color(palette.strokeHairline))
            )
            Spacer(Modifier.width(10.dp))
            BasicText(
                text = "生字本",
                style = TextStyle(
                    fontFamily = InkFonts.composeTitleFamily,
                    fontSize = CardTokens.text14,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(palette.textPrimary),
                ),
            )
        }
        Spacer(Modifier.height(12.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .alpha(dim)
                .clip(RoundedCornerShape(CardTokens.cardRadius))
                .background(Color(palette.paperRaised))
                .border(
                    width = 1.dp,
                    color = Color(palette.strokeHairline),
                    shape = RoundedCornerShape(CardTokens.cardRadius),
                )
                .semantics {
                    contentDescription = when {
                        entryCount == null -> "生字本，暂未开放"
                        entryCount <= 0 -> "生字本，暂无待复习字"
                        else -> "生字本，$entryCount 字待复习"
                    }
                }
                // 卡片本身就是入口：没有点击回调时也保留按压态（inkClickable 的 onClick 可空），
                // 否则整张卡按下去没有任何反应，用户会以为卡是图片。
                // 顺序要紧：可点必须在外层，padding 在内层——反过来热区就被内边距吃掉一圈。
                .inkClickable(interaction, onClick)
                .padding(CardTokens.cardGap)
        ) {
            Column {
                BasicText(
                    text = when {
                        // 「待接线」是工程话，界面上换成用户能懂的一句。
                        entryCount == null -> "生字本还在整理"
                        entryCount <= 0 -> "暂无待复习字"
                        else -> "$entryCount 字待复习"
                    },
                    style = TextStyle(
                        fontFamily = InkFonts.composeTitleFamily,
                        fontSize = CardTokens.text14,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(palette.textPrimary),
                    ),
                )
                Spacer(Modifier.height(6.dp))
                BasicText(
                    // 有字待复习时，第二行该说「点开做什么」；没字时才说这张卡以后会有哪些字段。
                    text = if ((entryCount ?: 0) > 0) "点开接着复习" else "字 · 拼音 · 出处",
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = CardTokens.text10,
                        color = Color(palette.textTertiary),
                    ),
                )
            }
        }
    }
}

/**
 * 马恩 / 党史长卡列（D18/D19 出口）：两 kind 共用 `TopicHeroCard`，尺寸由本列统一给定，
 * 保证「与马克思卡同尺寸」（切片-25 :33）；边框色差异由卡片自身按 kind 解析（暖金 / 朱砂）。
 * 数据缺源时列表为空，本列整体不渲染，不留空槽。
 */
@Composable
private fun HeroColumn(
    heroDrafts: List<io.legado.app.ui.main.discover.HeroCardDraft>,
    onHeroClick: (io.legado.app.ui.card.HeroKind) -> Unit,
) {
    val palette = LocalSkin.current.palette
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .width(3.dp)
                    .height(16.dp)
                    .background(Color(palette.strokeHairline))
            )
            Spacer(Modifier.width(10.dp))
            BasicText(
                text = "专题长卷",
                style = TextStyle(
                    fontFamily = InkFonts.composeTitleFamily,
                    fontSize = CardTokens.text14,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(palette.textPrimary),
                ),
            )
        }
        Spacer(Modifier.height(12.dp))
        heroDrafts.forEach { draft ->
            io.legado.app.ui.card.TopicHeroCard(
                kind = draft.kind,
                title = draft.title,
                subtitle = draft.subtitle,
                yearStart = draft.yearStart,
                yearEnd = draft.yearEnd,
                modifier = Modifier
                    .fillMaxWidth()
                    // 长卡高度随系统字号抬：字号调到 200% 时正文会多占两行，
                    // 高度死守 196dp 就会把「事件/著作」裁掉半行，看起来像数据缺失。
                    .height(196.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.5f))
                    .semantics { contentDescription = "${draft.title}，${draft.subtitle}" },
                onClick = { onHeroClick(draft.kind) },
            )
            Spacer(Modifier.height(CardTokens.cardGap))
        }
    }
}

/**
 * 库藏列：内容库五条目（字典 / 地名 / 人物 / 典故 / 名物）真列表渲染；
 * READY 条目点击回 [onOpenLibrary] 收口跳转，GAP 条目置灰展示现状落点，不拉起。
 */
@Composable
private fun LibraryColumn(
    entries: List<ContentLibraryEntry>,
    onOpenLibrary: (ContentLibraryEntry) -> Unit,
) {
    val palette = LocalSkin.current.palette
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .width(3.dp)
                    .height(16.dp)
                    .background(Color(palette.strokeHairline))
            )
            Spacer(Modifier.width(10.dp))
            BasicText(
                text = "库藏",
                style = TextStyle(
                    fontFamily = InkFonts.composeTitleFamily,
                    fontSize = CardTokens.text14,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(palette.textPrimary),
                ),
            )
        }
        Spacer(Modifier.height(12.dp))
        entries.forEach { entry ->
            val interaction = rememberInkCardInteraction()
            val enabled = entry.status == LibraryEntryStatus.READY && entry.target != null
            val dim = pressDimAlpha(interaction.pressed && enabled)
            Box(
                Modifier
                    .fillMaxWidth()
                    .alpha(dim)
                    .clip(RoundedCornerShape(CardTokens.cardRadius))
                    .background(Color(palette.paperRaised))
                    .border(
                        width = 1.dp,
                        color = Color(palette.strokeHairline),
                        shape = RoundedCornerShape(CardTokens.cardRadius),
                    )
                    .semantics { contentDescription = "${entry.title}，${entry.subtitle}" }
                    .inkClickable(interaction, if (enabled) { { onOpenLibrary(entry) } } else null)
                    .padding(CardTokens.cardGap)
            ) {
                Column {
                    BasicText(
                        text = entry.title,
                        style = TextStyle(
                            fontFamily = InkFonts.composeTitleFamily,
                            fontSize = CardTokens.text14,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(palette.textPrimary),
                        ),
                    )
                    Spacer(Modifier.height(4.dp))
                    BasicText(
                        text = if (entry.status == LibraryEntryStatus.READY) {
                            entry.subtitle
                        } else {
                            entry.gapNote.ifBlank { entry.subtitle }
                        },
                        style = TextStyle(
                            fontFamily = InkFonts.composeFamily,
                            fontSize = CardTokens.text10,
                            color = Color(palette.textTertiary),
                        ),
                    )
                }
            }
            Spacer(Modifier.height(CardTokens.cardGap))
        }
    }
}

/** 六张标签卡列：两列栅格，每张卡只做跳转入口（索引:223 口径）。 */
@Composable
private fun TagColumn(onTagClick: (ExploreTag) -> Unit) {
    val palette = LocalSkin.current.palette
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .width(3.dp)
                    .height(16.dp)
                    .background(Color(palette.strokeHairline))
            )
            Spacer(Modifier.width(10.dp))
            BasicText(
                text = "标签",
                style = TextStyle(
                    fontFamily = InkFonts.composeTitleFamily,
                    fontSize = CardTokens.text14,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(palette.textPrimary),
                ),
            )
        }
        Spacer(Modifier.height(12.dp))
        val rows = listOf(
            listOf(ExploreTag.Map to "地图", ExploreTag.World to "世界"),
            listOf(ExploreTag.Marx to "马克思", ExploreTag.Cpc to "党史"),
            listOf(ExploreTag.Artifact to "名物", ExploreTag.Battle to "战役"),
        )
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(CardTokens.cardGap)) {
                row.forEach { (tag, label) ->
                    TagCard(label = label, accent = tag == ExploreTag.Cpc) {
                        onTagClick(tag)
                    }
                }
            }
            Spacer(Modifier.height(CardTokens.cardGap))
        }
    }
}

/**
 * 卡面按压压暗：按下 90ms 到 0.88，抬起 250ms 回 1。
 *
 * 为什么必须有这个函数：标签卡和生字本卡此前只 `rememberInkCardInteraction()` 拿了 interaction，
 * 却从没消费 `pressed`——按下去屏幕上没有任何变化，用户会当这张卡是死图，反复戳两下再放弃。
 * 这是"观感问题"里最贵的一种：不是不好看，是让人以为坏了。
 * 为什么是 90ms 而不是本域 `MicroMs`(120)：平面卡家族（专题卡 TopicCard、马恩党史卡 TopicMarxCard）
 * 已经统一在 90ms，一屏里长卡 90ms、标签卡 120ms 会像两套 App 拼在一起；
 * `MicroMs` 留给有倾角/位移的层（tiltLayer），两者是不同档，不是漂移。
 */
@Composable
private fun pressDimAlpha(pressed: Boolean): Float {
    val dim by animateFloatAsState(
        targetValue = if (pressed) 0.88f else 1f,
        // 按压 / 抬起均走 spring 物理：按压偏软回弹档归 InkMotion.liftSpring（300 刚度欠阻尼浮起档，保留原有可见回弹，不压成近临界），
        // 抬起回稳归 InkMotion.sheetSpring（0.72/320 同值）；弹簧常数一律取 InkMotion 具名档，不在屏内自造。
        animationSpec = if (pressed) InkMotion.liftSpring() else InkMotion.sheetSpring(),
        label = "explorePressDim",
    )
    return dim
}

/** 单张标签卡：竖排二字；党史卡走朱砂描边（原文-10:60「党史（朱砂边框毛玻璃底）」）。 */
@Composable
private fun TagCard(label: String, accent: Boolean, onClick: () -> Unit) {
    val palette = LocalSkin.current.palette
    val interaction = rememberInkCardInteraction()
    val dim = pressDimAlpha(interaction.pressed)
    Box(
        modifier = Modifier
            .alpha(dim)
            // 标签卡尺寸随字号抬：14sp 竖排两字在 200% 字号下要 56dp+，死守 88dp 高会裁掉第二个字。
            // 宽高都用「基准 × fontScale(≤1.5)」，常态仍是 112×88。
            .width(112.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.5f))
            .heightIn(min = 88.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.5f))
            .clip(RoundedCornerShape(CardTokens.cardRadius))
            // 党史卡「毛玻璃底」（原文-10:60）落地口径：手卷底是纯色纸，true backdrop-blur 拿不到
            // 更花的东西可糊，糊了也和实色一模一样；真正的磨砂感来自「半透面 + 玻璃上缘反光」。
            // 所以这里不挂 CardFrost（它的 8dp 层模糊会作用于自身文字，竖排两字直接糊掉），
            // 改成让纸色从卡面透出来（alpha 0.72）+ 顶部一道 1dp 高光，其余五张仍是实色 —— 一屏只有
            // 这一张像玻璃，正是规格要的差别，也不会让相邻卡显得脏。
            .background(
                if (accent) Color(palette.paperRaised).copy(alpha = 0.72f)
                else Color(palette.paperRaised)
            )
            .border(
                width = 1.dp,
                color = if (accent) Color(palette.accent) else Color(palette.strokeHairline),
                shape = RoundedCornerShape(CardTokens.cardRadius),
            )
            .semantics { contentDescription = "${label}标签卡" }
            .inkClickable(interaction, onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (accent) {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Color(palette.paperBase).copy(alpha = 0.6f))
            )
        }
        BasicText(
            text = label.toCharArray().joinToString("\n"),
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = CardTokens.text14,
                lineHeight = 20.sp,
                color = Color(palette.textPrimary),
            ),
        )
    }
}

/**
 * 骨架手卷：三列灰块骨架 + 暖金斜向光带 1.5s 扫过。
 *
 * 光带画在整屏一层，不逐卡重复画（逐卡画会出现多条错位光带互相打架）。
 * 低端机不挂光带，只留灰块，避免每帧一次全屏渐变。
 */
@Composable
private fun LoadingRoll(lowSpec: Boolean) {
    val palette = LocalSkin.current.palette
    val band = rememberBandOffset(enabled = !lowSpec)
    // 骨架列宽跟着字号走，与真手卷同一套换算：否则 200% 字号下加载一结束，
    // 列会突然变宽，用户看到的是「刚才是压缩版」。
    val typeScale = LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    fun Dp.fitted(): Dp = (this * typeScale).coerceAtMost(336.dp)
    // 骨架整屏只报一句：否则读屏会把几十个灰块逐个念一遍，用户以为页面坏了。
    Box(
        Modifier
            .fillMaxSize()
            .semantics { contentDescription = "正在展开发现页" }
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(palette.paperBase))
                // 骨架不接手势：让用户滑骨架、滑到第 3 列时数据到了又跳回第 1 列，
                // 比「骨架不能滑」更像出错。骨架只负责占位，内容一到就换成可滑的真手卷。
                .horizontalScroll(rememberScrollState(), enabled = false)
                // 气口加在容器上，而不是第一列内部：否则首列内缩 16dp、后面每列都少 16dp，
                // 加载完成的瞬间各列会整体右移一格，看着像重排。
                .padding(start = ComponentTokens.spaceXl, top = 18.dp, bottom = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(CardTokens.cardGap),
        ) {
            Column(
                modifier = Modifier
                    .width(76.dp.fitted())
                    .fillMaxHeight()
            ) {
                SkeletonBlock(width = 3.dp, height = 22.dp)
                Spacer(Modifier.height(12.dp))
                SkeletonBlock(width = 30.dp, height = 56.dp)
            }
            // 今日一瞥也在骨架里留一列：真实内容第二列就是它（188dp），
            // 骨架若跳过它，加载完成瞬间后面每列都要左移 198dp，看起来像「页面重排了一下」。
            Column(
                modifier = Modifier
                    .width(188.dp.fitted())
                    .fillMaxHeight()
            ) {
                SectionHeaderSkeleton()
                Spacer(Modifier.height(12.dp))
                SkeletonBlock(width = 160.dp, height = 14.dp)
                Spacer(Modifier.height(10.dp))
                SkeletonBlock(width = 120.dp, height = 14.dp)
                Spacer(Modifier.height(10.dp))
                SkeletonBlock(width = 140.dp, height = 14.dp)
            }
            Column(modifier = Modifier.width(286.dp.fitted()).fillMaxHeight()) {
                SectionHeaderSkeleton()
                Spacer(Modifier.height(12.dp))
                BattleSkeletonCard(modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(CardTokens.cardGap))
                BattleSkeletonCard(modifier = Modifier.fillMaxWidth())
            }
            Column(modifier = Modifier.width(292.dp.fitted()).fillMaxHeight()) {
                SectionHeaderSkeleton()
                Spacer(Modifier.height(12.dp))
                // 真实典籍栅格一行三张，骨架也三张；两张会在加载结束瞬间多出一列，像重排。
                Row(horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceMd)) {
                    repeat(3) {
                        ClassicSkeletonCard(modifier = Modifier.weight(1f).height(112.dp))
                    }
                }
                Spacer(Modifier.height(CardTokens.cardGap))
                Row(horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceMd)) {
                    repeat(3) {
                        ClassicSkeletonCard(modifier = Modifier.weight(1f).height(112.dp))
                    }
                }
            }
            Column(modifier = Modifier.width(300.dp.fitted()).fillMaxHeight()) {
                SectionHeaderSkeleton()
                Spacer(Modifier.height(12.dp))
                TopicSkeletonCard(modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(CardTokens.cardGap))
                TopicSkeletonCard(modifier = Modifier.fillMaxWidth())
            }
        }
        if (!lowSpec) {
            Box(
                Modifier
                    .matchParentSize()
                    .drawBehind {
                        val span = size.width + 240f
                        val x = band * span - 120f
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color(palette.gold1).copy(alpha = CardTokens.skeletonBandAlpha),
                                    Color.Transparent,
                                ),
                                start = Offset(x - 120f, 0f),
                                end = Offset(x + 120f, size.height),
                            ),
                        )
                    }
            )
        }
    }
}

@Composable
private fun SectionHeaderSkeleton() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        SkeletonBlock(width = 3.dp, height = 16.dp)
        Spacer(Modifier.width(10.dp))
        SkeletonBlock(width = 72.dp, height = 15.dp)
    }
}

@Composable
private fun SkeletonBlock(width: Dp, height: Dp) {
    Box(
        Modifier
            .width(width)
            .height(height)
            .clip(RoundedCornerShape(2.dp))
            .background(CardTokens.skeletonShade)
    )
}

/** 光带进度 0f..1f：周期取基座 token 1500ms，线性循环；低端机返回固定值且不建动画。 */
@Composable
private fun rememberBandOffset(enabled: Boolean): Float {
    if (!enabled) return 0.5f
    val transition = rememberInfiniteTransition(label = "exploreBand")
    val value by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = CardTokens.skeletonBandPeriodMs,
                easing = LinearEasing,
            ),
        ),
        label = "exploreBandOffset",
    )
    return value
}

/**
 * 错开淡入：列序号 × 60ms 延迟 + 220ms 淡入（规格「数据到错开 60ms 淡入」）。
 *
 * 用 alpha 不用位移：手卷本身是横向推进，再叠位移会和滑动方向打架，观感发飘。
 */
@Composable
private fun Modifier.staggerIn(index: Int, enabled: Boolean): Modifier {
    if (!enabled) return this
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        // 延迟封顶 5 档（300ms）：原来按列序号直接乘，第 9 列要等 480ms 才亮，
        // 用户手快滑过去会看到「先空一下再出现」，像卡顿。延迟只作调度，补间走 spring。
        val stagger = minOf(index, 5) * 60L
        if (stagger > 0) delay(stagger)
        shown = true
    }
    val alpha by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        // 进场错峰浮入归 InkMotion.revealSpring（0.80 阻尼 / 360 刚度，减速入、稳落不晃），与全站列表进场档同口径。
        animationSpec = InkMotion.revealSpring(),
        label = "exploreStagger",
    )
    return this.alpha(alpha)
}

/** 日期戳：系统当天 `YYYY·MM·DD`；格式化失败不抛，落「日期待核」。 */
private fun todayStamp(): String = runCatching {
    SimpleDateFormat("yyyy·MM·dd", Locale.CHINA).format(Date())
}.getOrDefault("日期待核")

/**
 * 把 `2026·12·10` 念成「12 月 10 日」。读屏念点号会变成「一二点一零点」，
 * 用户听不懂；解析失败原样返回，不因为一句朗读把页面弄崩。
 */
private fun spokenStamp(stamp: String): String {
    val parts = stamp.split("·")
    if (parts.size != 3) return stamp
    val month = parts[1].toIntOrNull() ?: return stamp
    val day = parts[2].toIntOrNull() ?: return stamp
    return "$month 月 $day 日"
}
