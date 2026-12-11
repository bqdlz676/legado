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
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.card.CardTokens
import io.legado.app.ui2.emptystate.EmptyStateVariants
import io.legado.app.ui2.emptystate.EmptyVariant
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
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(InkExploreTokens.BgPage)
    ) {
        Crossfade(
            targetState = state,
            animationSpec = tween(
                durationMillis = InkExploreTokens.PageMs.toInt(),
                easing = InkExploreTokens.PageTurn
            ),
            label = "exploreStateCrossfade"
        ) { target ->
            when (target) {
                ExploreLoadState.Loading -> LoadingRoll(lowSpec)

                is ExploreLoadState.Content -> {
                    if (target.battles.isEmpty() &&
                        target.classics.isEmpty() &&
                        target.topics.isEmpty()
                    ) {
                        EmptyStateVariants(EmptyVariant.FirstRun, onAction = onRetry)
                    } else {
                        ContentRoll(
                            state = target,
                            lowSpec = lowSpec,
                            onBattleClick = onBattleClick,
                            onClassicClick = onClassicClick,
                            onTopicClick = onTopicClick,
                            onSearchClick = onSearchClick,
                            onTagClick = onTagClick,
                        )
                    }
                }

                ExploreLoadState.Empty -> EmptyStateVariants(
                    EmptyVariant.FirstRun,
                    onAction = onRetry,
                )

                is ExploreLoadState.Error -> EmptyStateVariants(
                    variant = EmptyVariant.Unavailable,
                    description = target.message.ifEmpty { "数据暂时取不到，可重试一次" },
                    onAction = onRetry,
                )

                ExploreLoadState.Offline -> EmptyStateVariants(
                    variant = EmptyVariant.Unavailable,
                    description = "已为你保留本地典藏，联网后更新专题与典故",
                    onAction = onRetry,
                )
            }
        }
    }
}

/** 手卷标签卡种类（D21 六卡）；用枚举而非字符串，避免调用方拼错变成死键。 */
enum class ExploreTag { Map, World, Marx, Cpc, Artifact, Battle }

/**
 * 内容手卷：横轴滚动，列内纵向。
 *
 * 每列宽度固定，右划可一直推到最后一列；列内不再放第二个纵向滚动手势（避免同向嵌套冲突），
 * 内容超出列高时由卡片自身裁剪，不吞掉横向滑动。
 */
@Composable
private fun ContentRoll(
    state: ExploreLoadState.Content,
    lowSpec: Boolean,
    onBattleClick: (BattleFeatured) -> Unit,
    onClassicClick: (ClassicBook) -> Unit,
    onTopicClick: (AllusionTopic) -> Unit,
    onSearchClick: (() -> Unit)?,
    onTagClick: (ExploreTag) -> Unit,
) {
    val roll = rememberScrollState()
    Row(
        modifier = Modifier
            .fillMaxSize()
            .horizontalScroll(roll)
            .padding(vertical = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(InkExploreTokens.CardGap),
    ) {
        TitleColumn(index = 0, lowSpec = lowSpec, onSearchClick = onSearchClick)
        RollColumn(index = 1, lowSpec = lowSpec, width = 286.dp) {
            BattleSection(battles = state.battles, onBattleClick = onBattleClick)
        }
        RollColumn(index = 2, lowSpec = lowSpec, width = 292.dp) {
            ClassicSection(classics = state.classics, onClassicClick = onClassicClick)
        }
        RollColumn(index = 3, lowSpec = lowSpec, width = 300.dp) {
            TopicSection(
                topics = state.topics,
                lowSpec = lowSpec,
                onTopicClick = onTopicClick,
            )
        }
        RollColumn(index = 4, lowSpec = lowSpec, width = 260.dp) {
            TagColumn(onTagClick = onTagClick)
        }
        Spacer(Modifier.width(InkExploreTokens.PagePadding))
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
    onSearchClick: (() -> Unit)?,
) {
    Column(
        modifier = Modifier
            .width(76.dp)
            .fillMaxHeight()
            .padding(start = InkExploreTokens.PagePadding)
            .staggerIn(index = index, enabled = !lowSpec),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .width(3.dp)
                .height(22.dp)
                .background(InkExploreTokens.TextAccent)
        )
        Spacer(Modifier.height(12.dp))
        BasicText(
            text = "发\n现",
            style = TextStyle(
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.SemiBold,
                fontSize = 22.sp,
                lineHeight = 28.sp,
                color = InkExploreTokens.TextPrimary,
            ),
        )
        Spacer(Modifier.height(10.dp))
        BasicText(
            text = todayStamp(),
            style = TextStyle(
                fontFamily = FontFamily.Serif,
                fontSize = 10.sp,
                color = InkExploreTokens.TextTertiary,
            ),
        )
        if (onSearchClick != null) {
            val interaction = rememberInkCardInteraction()
            Spacer(Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .inkClickable(interaction, onSearchClick)
                    .padding(4.dp)
            ) {
                BasicText(
                    text = "检\n索",
                    style = TextStyle(
                        fontFamily = FontFamily.Serif,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = InkExploreTokens.BrandCopper,
                    ),
                )
            }
        }
    }
}

/** 六张标签卡列：两列栅格，每张卡只做跳转入口（索引:223 口径）。 */
@Composable
private fun TagColumn(onTagClick: (ExploreTag) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .width(3.dp)
                    .height(16.dp)
                    .background(InkExploreTokens.ColorDivider)
            )
            Spacer(Modifier.width(10.dp))
            BasicText(
                text = "标签",
                style = TextStyle(
                    fontFamily = FontFamily.Serif,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = InkExploreTokens.TextPrimary,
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
            Row(horizontalArrangement = Arrangement.spacedBy(InkExploreTokens.CardGap)) {
                row.forEach { (tag, label) ->
                    TagCard(label = label, accent = tag == ExploreTag.Cpc) {
                        onTagClick(tag)
                    }
                }
            }
            Spacer(Modifier.height(InkExploreTokens.CardGap))
        }
    }
}

/** 单张标签卡：竖排二字；党史卡走朱砂描边（原文-10:60「党史（朱砂边框毛玻璃底）」）。 */
@Composable
private fun TagCard(label: String, accent: Boolean, onClick: () -> Unit) {
    val interaction = rememberInkCardInteraction()
    Box(
        modifier = Modifier
            .width(112.dp)
            .height(88.dp)
            .clip(RoundedCornerShape(CardTokens.cardRadius))
            .background(InkExploreTokens.BgSurface)
            .border(
                width = 1.dp,
                color = if (accent) InkExploreTokens.TextAccent else InkExploreTokens.ColorDivider,
                shape = RoundedCornerShape(CardTokens.cardRadius),
            )
            .inkClickable(interaction, onClick),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label.toCharArray().joinToString("\n"),
            style = TextStyle(
                fontFamily = FontFamily.Serif,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                color = InkExploreTokens.TextPrimary,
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
    val band = rememberBandOffset(enabled = !lowSpec)
    Box(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(InkExploreTokens.CardGap),
        ) {
            Column(
                modifier = Modifier
                    .width(76.dp)
                    .fillMaxHeight()
                    .padding(start = InkExploreTokens.PagePadding)
            ) {
                SkeletonBlock(width = 3.dp, height = 22.dp)
                Spacer(Modifier.height(12.dp))
                SkeletonBlock(width = 30.dp, height = 56.dp)
            }
            Column(modifier = Modifier.width(286.dp).fillMaxHeight()) {
                SectionHeaderSkeleton()
                Spacer(Modifier.height(12.dp))
                BattleSkeletonCard(modifier = Modifier.width(262.dp))
                Spacer(Modifier.height(InkExploreTokens.CardGap))
                BattleSkeletonCard(modifier = Modifier.width(262.dp))
            }
            Column(modifier = Modifier.width(292.dp).fillMaxHeight()) {
                SectionHeaderSkeleton()
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(2) {
                        ClassicSkeletonCard(modifier = Modifier.width(132.dp).height(112.dp))
                    }
                }
                Spacer(Modifier.height(InkExploreTokens.CardGap))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(2) {
                        ClassicSkeletonCard(modifier = Modifier.width(132.dp).height(112.dp))
                    }
                }
            }
            Column(modifier = Modifier.width(300.dp).fillMaxHeight()) {
                SectionHeaderSkeleton()
                Spacer(Modifier.height(12.dp))
                TopicSkeletonCard(modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(InkExploreTokens.CardGap))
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
                                    CardTokens.warmGold.copy(alpha = CardTokens.skeletonBandAlpha),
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
    LaunchedEffect(Unit) { shown = true }
    val alpha by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(durationMillis = 220, delayMillis = index * 60),
        label = "exploreStagger",
    )
    return this.alpha(alpha)
}

/** 日期戳：系统当天 `YYYY·MM·DD`；格式化失败不抛，落「日期待核」。 */
private fun todayStamp(): String = runCatching {
    SimpleDateFormat("yyyy·MM·dd", Locale.CHINA).format(Date())
}.getOrDefault("日期待核")
