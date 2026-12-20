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
