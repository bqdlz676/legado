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
 * 骨架手卷：三列灰块骨架 + 暖金斜向光带 1.5s 扫过。
 *
 * 光带画在整屏一层，不逐卡重复画（逐卡画会出现多条错位光带互相打架）。
 * 低端机不挂光带，只留灰块，避免每帧一次全屏渐变。
 */
@Composable
internal fun LoadingRoll(lowSpec: Boolean) {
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
                                    Color(palette.gold1).copy(alpha = 0f),
                                    Color(palette.gold1).copy(alpha = CardTokens.skeletonBandAlpha),
                                    Color(palette.gold1).copy(alpha = 0f),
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

/**
 * 错开淡入：列序号 × 60ms 延迟 + 220ms 淡入（规格「数据到错开 60ms 淡入」）。
 *
 * 用 alpha 不用位移：手卷本身是横向推进，再叠位移会和滑动方向打架，观感发飘。
 */
@Composable
internal fun Modifier.staggerIn(index: Int, enabled: Boolean): Modifier {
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

